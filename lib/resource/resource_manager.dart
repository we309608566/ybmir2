import 'dart:collection';
import 'dart:io';
import 'dart:isolate';
import 'dart:typed_data';

import '../manager/game_logger.dart';
import '../manager/permission_manager.dart';
import '../manager/global_game_config.dart';
import 'wil_file.dart';
import 'wil_frame.dart';

typedef ResourcePreloadProgressCallback = void Function(double progress, String currentResource);

/// WIL/WIX loader. All disk reads and pixel decoding run in worker isolates.
class ResourceManager {
  ResourceManager({Duration lruTimeout = const Duration(minutes: 2)}) : _lruTimeout = lruTimeout;
  static final ResourceManager instance = ResourceManager();

  final Duration _lruTimeout;
  final Map<String, WilFile> _wilFiles = <String, WilFile>{};
  final Map<String, Future<WilFile?>> _loadingFiles = <String, Future<WilFile?>>{};

  /// Never LRU-evicted: Hum, Weapon, St* and explicitly promoted frames.
  final Map<String, WilFrame> residentPool = <String, WilFrame>{};

  /// Oldest entry is first; hits move to the newest end.
  final LinkedHashMap<String, WilFrame> tempLRU = LinkedHashMap<String, WilFrame>();
  final Map<WilFrame, String> _keyByFrame = Map<WilFrame, String>.identity();
  final Map<WilFrame, WilFile> _ownerByFrame = Map<WilFrame, WilFile>.identity();
  final Map<String, bool> _tempEffectCategory = <String, bool>{};
  final Map<String, Future<WilFrame?>> _decodingFrames = <String, Future<WilFrame?>>{};
  final Map<String, List<int>> _beachPreloadFrames = <String, List<int>>{};

  ResourcePreloadProgressCallback? onPreloadProgress;
  int _tempCommonCount = 0;
  int _tempEffectCount = 0;

  /// Live counts, not initialization-time estimates.
  int get currentCount => tempLRU.length;
  int get commonFrameCount => _tempCommonCount;
  int get effectFrameCount => _tempEffectCount;
  int get residentCount => residentPool.length;

  /// Removes only unreferenced temporary frames; active and resident frames survive.
  int evictUnreferencedTemporaryFrames() {
    final keys = tempLRU.keys.toList(growable: false);
    var removed = 0;
    for (final key in keys) {
      final frame = tempLRU[key];
      if (frame == null || frame.refCount != 0) continue;
      _removeTemporaryFrame(key, frame);
      removed++;
    }
    return removed;
  }

  void setPreloadProgressCallback(ResourcePreloadProgressCallback? callback) {
    onPreloadProgress = callback;
  }

  /// Register verified indices. Unknown game-specific frame numbers are not guessed.
  void registerBeachPreloadFrames(String wilPath, Iterable<int> frameIndices) {
    final key = wilPath.replaceAll(r'\', '/').split('/').last.toLowerCase();
    final unique = <int>{};
    for (final index in frameIndices) {
      if (index >= 0) unique.add(index);
    }
    _beachPreloadFrames[key] = unique.toList(growable: false);
  }

  /// Reads WIL and matching WIX metadata in a worker isolate.
  Future<WilFile?> loadWilFile(String wilPath) async {
    late final String path;
    try {
      final isHum = _fileName(wilPath).toLowerCase() == 'hum.wil';
      // Hum character sprites and their WIX index must be paired under data/ only.
      final searchDirectories = isHum ? const <String>['data'] : const <String>['data', 'map', 'server'];
      final found = await PermissionManager.instance.findResourceFile(wilPath, searchDirectories: searchDirectories);
      if (found == null) return null;
      path = found;
    } catch (error, stackTrace) {
      GameLogger.instance.error('WIL path resolution failed: $wilPath', error, stackTrace);
      return null;
    }
    final cached = _wilFiles[path];
    if (cached != null) return cached;
    final pending = _loadingFiles[path];
    if (pending != null) return pending;

    final future = _loadWilFileWorker(path);
    _loadingFiles[path] = future;
    try {
      final loaded = await future;
      if (loaded != null) _wilFiles[path] = loaded;
      return loaded;
    } finally {
      _loadingFiles.remove(path);
    }
  }

  Future<WilFile?> _loadWilFileWorker(String path) async {
    try {
      final data = await Isolate.run<Map<String, Object?>>(() => _readWilMetadata(path));
      if (data['ok'] != true) {
        GameLogger.instance.error('WIL metadata rejected: $path; reason=${data['error'] ?? 'unknown format'}; diagnostics=${data['diagnostic'] ?? 'unavailable'}');
        return null;
      }
      final offsets = (data['offsets'] as List<Object?>).cast<int>().toList(growable: false);
      final wil = WilFile(
        wilPath: data['wilPath'] as String,
        wixPath: data['wixPath'] as String?,
        totalFrameCount: data['frameCount'] as int,
        frameOffsetTable: offsets,
        fileLength: data['fileLength'] as int,
        colorCount: data['colorCount'] as int,
        palette: data['palette'] as Uint8List,
        version: data['version'] as int,
        paletteOffset: data['paletteOffset'] as int,
        isResident: _isPermanentResource(path),
      );
      GameLogger.instance.info('WIL loaded: ${wil.wilPath}, frames=${wil.totalFrameCount}, version=${wil.version}, colorCount=${wil.colorCount}; diagnostics=${data['diagnostic'] ?? 'unavailable'}');
      return wil;
    } catch (error, stackTrace) {
      GameLogger.instance.error('WIL load failed: $path', error, stackTrace);
      return null;
    }
  }

  /// Acquires a globally shared frame. One successful call requires one release.
  Future<WilFrame?> getWilFrame(WilFile wil, int frameIndex) async {
    evictExpiredFrames();
    if (frameIndex < 0 || frameIndex >= wil.totalFrameCount) return null;
    if (wil.frameOffsetTable[frameIndex] <= 0) return null;
    final key = _frameKey(wil.wilPath, frameIndex);
    final cached = residentPool[key] ?? tempLRU[key] ?? wil.frameCache[frameIndex];
    if (cached != null) {
      _acquire(cached, key);
      return cached;
    }

    var pending = _decodingFrames[key];
    if (pending == null) {
      pending = _decodeAndCache(wil, frameIndex, key);
      _decodingFrames[key] = pending;
    }
    try {
      final frame = await pending;
      if (frame == null) return null;
      _acquire(frame, key);
      return frame;
    } finally {
      if (identical(_decodingFrames[key], pending)) _decodingFrames.remove(key);
    }
  }

  Future<WilFrame?> _decodeAndCache(WilFile wil, int index, String key) async {
    try {
      final sourcePath = wil.wilPath;
      final sourceLength = wil.fileLength;
      final sourceOffset = wil.frameOffsetTable[index];
      final sourceColorCount = wil.colorCount;
      final sourceVersion = wil.version;
      final sourcePalette = wil.palette;
      final decoded = await Isolate.run<Map<String, Object?>>(() => _decodeWilFrame(
        sourcePath, sourceLength, sourceOffset, sourceColorCount,
        sourceVersion, sourcePalette, index,
      ));
      if (decoded['ok'] != true) {
        GameLogger.instance.error('WIL frame decode failed: ${wil.wilPath}#$index (${decoded['error'] ?? 'invalid frame'})');
        return null;
      }
      final frame = WilFrame(
        index: index,
        width: decoded['width'] as int,
        height: decoded['height'] as int,
        rgbaData: decoded['rgba'] as Uint8List,
        hotX: decoded['hotX'] as int? ?? 0,
        hotY: decoded['hotY'] as int? ?? 0,
        refCount: 0,
      );
      wil.frameCache[index] = frame;
      _keyByFrame[frame] = key;
      _ownerByFrame[frame] = wil;
      if (wil.isResident || _isPermanentResource(wil.wilPath)) {
        wil.isResident = true;
        residentPool[key] = frame;
      } else {
        _insertTemporary(key, frame, wil.wilPath);
      }
      return frame;
    } catch (error, stackTrace) {
      GameLogger.instance.error('WIL frame isolate failed: ${wil.wilPath}#$index', error, stackTrace);
      return null;
    }
  }

  void _acquire(WilFrame frame, String key) {
    frame.refCount++;
    frame.lastAccessTime = DateTime.now();
    if (tempLRU.containsKey(key)) {
      tempLRU.remove(key);
      tempLRU[key] = frame;
    }
  }

  /// Decrements one reference. Resident frames at zero remain resident.
  void releaseWilFrame(WilFrame frame) {
    if (frame.refCount <= 0) {
      GameLogger.instance.error('WilFrame release underflow: index=${frame.index}');
      return;
    }
    frame.refCount--;
    frame.lastAccessTime = DateTime.now();
    final key = _keyByFrame[frame];
    if (key == null || residentPool.containsKey(key)) return;
    if (tempLRU.containsKey(key)) {
      tempLRU.remove(key);
      tempLRU[key] = frame;
    }
    evictExpiredFrames();
    _trimTemporaryPools();
  }

  /// Timeout eviction is checked on resource operations, never in game tick.
  void evictExpiredFrames({DateTime? now}) {
    final cutoff = (now ?? DateTime.now()).subtract(_lruTimeout);
    final keys = tempLRU.keys.toList(growable: false);
    for (final key in keys) {
      final frame = tempLRU[key];
      if (frame == null) continue;
      if (frame.lastAccessTime.isAfter(cutoff)) break;
      if (frame.refCount == 0) _removeTemporaryFrame(key, frame);
    }
  }

  void _insertTemporary(String key, WilFrame frame, String path) {
    final isEffect = _isEffectResource(path);
    tempLRU.remove(key);
    tempLRU[key] = frame;
    _tempEffectCategory[key] = isEffect;
    if (isEffect) {
      _tempEffectCount++;
    } else {
      _tempCommonCount++;
    }
  }

  void _trimTemporaryPools() {
    final config = GlobalGameConfig.instance;
    _trimCategory(isEffect: false, maxCount: config.lruMaxCommonFrame);
    _trimCategory(isEffect: true, maxCount: config.lruMaxEffectFrame);
  }

  void _trimCategory({required bool isEffect, required int maxCount}) {
    var count = isEffect ? _tempEffectCount : _tempCommonCount;
    while (count > maxCount) {
      String? keyToRemove;
      WilFrame? frameToRemove;
      for (final entry in tempLRU.entries) {
        if (_tempEffectCategory[entry.key] != isEffect) continue;
        if (entry.value.refCount == 0) {
          keyToRemove = entry.key;
          frameToRemove = entry.value;
          break;
        }
      }
      if (keyToRemove == null || frameToRemove == null) break;
      _removeTemporaryFrame(keyToRemove, frameToRemove);
      count = isEffect ? _tempEffectCount : _tempCommonCount;
    }
  }

  void _removeTemporaryFrame(String key, WilFrame frame) {
    if (frame.refCount != 0 || tempLRU.remove(key) == null) return;
    final wasEffect = _tempEffectCategory.remove(key) ?? false;
    if (wasEffect) {
      _tempEffectCount--;
    } else {
      _tempCommonCount--;
    }
    final owner = _ownerByFrame.remove(frame);
    owner?.frameCache[frame.index] = null;
    _keyByFrame.remove(frame);
  }

  /// Manual release for resident resources; active references are never invalidated.
  void releaseResidentPool() {
    for (final key in residentPool.keys.toList(growable: false)) {
      final frame = residentPool[key];
      if (frame == null || frame.refCount != 0) continue;
      residentPool.remove(key);
      final owner = _ownerByFrame.remove(frame);
      owner?.frameCache[frame.index] = null;
      _keyByFrame.remove(frame);
    }
  }

  /// Loads Hum/Objects indices and registered, source-verified beach frames.
  /// Register exact frame indices with [registerBeachPreloadFrames] first.
  Future<void> preloadBeachResources() async {
    final plan = <String, List<int>>{
      'Hum.wil': _beachPreloadFrames['hum.wil'] ?? const <int>[],
      'Objects.wil': _beachPreloadFrames['objects.wil'] ?? const <int>[],
    };
    for (final entry in _beachPreloadFrames.entries) {
      plan[entry.key] = entry.value;
    }
    var total = plan.length;
    for (final frames in plan.values) {
      total += frames.length;
    }
    if (total == 0) total = 1;
    var done = 0;
    onPreloadProgress?.call(0, '准备资源子目录预热');
    for (final entry in plan.entries) {
      final wil = await loadWilFile(entry.key);
      done++;
      onPreloadProgress?.call(done / total, '索引：${entry.key}');
      if (wil == null) {
        GameLogger.instance.warn(
          'Preload resource missing or unsupported: ${entry.key}; searched data/, map/, server/',
        );
        continue;
      }
      wil.isResident = true;
      if (entry.value.isEmpty) {
        GameLogger.instance.warn(
          'Preload frame list pending source verification: ${wil.wilPath}',
        );
      }
      for (final index in entry.value) {
        final frame = await getWilFrame(wil, index);
        if (frame != null) releaseWilFrame(frame);
        done++;
        onPreloadProgress?.call(done / total, '预热：${entry.key}#$index');
      }
    }
    onPreloadProgress?.call(1, '资源子目录索引预热完成');
  }

  static String _frameKey(String path, int index) => '$path#$index';
  static String _fileName(String path) => path.split(RegExp(r'[/\\]')).last;

  static bool _isPermanentResource(String path) {
    final name = _fileName(path).toLowerCase();
    return name == 'hum.wil' || name == 'weapon.wil' || RegExp(r'^st\d+\.wil$').hasMatch(name);
  }

  static bool _isEffectResource(String path) {
    final name = _fileName(path).toLowerCase();
    return name.contains('effect') || name.contains('magic') ||
        name.contains('dragon') || name.contains('assassin');
  }
}

/// Parses the Delphi WIL/WIX layout on a worker isolate. Unknown signatures
/// are diagnosed and rejected; no guessed layout is attempted.
Map<String, Object?> _readWilMetadata(String requestedPath) {
  RandomAccessFile? wil;
  RandomAccessFile? wix;
  String diagnostic = 'requested=$requestedPath';
  Map<String, Object?> fail(String reason) => <String, Object?>{'ok': false, 'error': reason, 'diagnostic': diagnostic};
  String hex(Uint8List bytes) => bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join(' ');
  try {
    final wilPath = _resolveFileCaseInsensitive(requestedPath, '.wil');
    final source = File(wilPath);
    if (!source.existsSync()) return fail('WIL_FILE_NOT_FOUND');
    wil = source.openSync(mode: FileMode.read);
    final fileLength = wil.lengthSync();
    final prefix = _readAt(wil, 0, fileLength < 16 ? fileLength : 16);
    final marker = String.fromCharCodes(prefix);
    diagnostic = 'wil=$wilPath; wilLength=$fileLength; headerBytes="${hex(prefix)}"; marker="$marker"';
    if (fileLength < 5) return fail('WIL_HEADER_TRUNCATED');

    // The ten-year/MirGo ILIB header is a fixed 40-byte title followed by
    // verFlag, imageCount, colorCount and paletteSize (four little-endian Int32).
    // Its version-flag interpretation is intentionally separate from the
    // original Delphi ShortString TWMImageHeader path below.
    final isILibHeader = prefix.length >= 5 &&
        String.fromCharCodes(prefix.sublist(0, 5)) == '#ILIB';
    final int count;
    final int colorCount;
    final int version;
    final int paletteOffset;
    if (isILibHeader) {
      if (fileLength < 56) return fail('WIL_ILIB_HEADER_TRUNCATED');
      final fixedHeader = _readAt(wil, 40, 16);
      final header = ByteData.sublistView(fixedHeader);
      final versionFlag = header.getInt32(0, Endian.little);
      count = header.getInt32(4, Endian.little);
      colorCount = header.getInt32(8, Endian.little);
      final paletteSize = header.getInt32(12, Endian.little);
      // Matches the explicit #ILIB branch in MirGo internal/wil/wil.go.
      version = versionFlag == 0 ? 0 : 1;
      paletteOffset = 56;
      diagnostic += '; wilFormat=#ILIB; titleBytes=40; imageCount=$count; colorCount=$colorCount; paletteSize=$paletteSize; verFlag=$versionFlag; endian=little; paletteOffset=$paletteOffset';
    } else {
      if (fileLength < 53) return fail('WIL_HEADER_TRUNCATED');
      if (prefix.length >= 4 && String.fromCharCodes(prefix.sublist(0, 4)) == 'WILI') {
        return fail('WIL_HEADER_UNRECOGNIZED: WILI signature is not a verified layout; variant specification required');
      }

      // Original Delphi TWMImageHeader = ShortString[40] + four Int32 fields.
      // Delphi Windows x86 stores these integer fields in little-endian order.
      final titleLength = prefix[0];
      if (titleLength > 40) return fail('WIL_HEADER_UNRECOGNIZED: invalid Delphi ShortString length=$titleLength');
      final fixedHeader = _readAt(wil, 41, 16);
      final header = ByteData.sublistView(fixedHeader);
      count = header.getInt32(0, Endian.little);
      colorCount = header.getInt32(4, Endian.little);
      final paletteSize = header.getInt32(8, Endian.little);
      final versionFlag = header.getInt32(12, Endian.little);
      final hasVersionField = versionFlag != 0;
      version = hasVersionField ? 0 : 1;
      paletteOffset = hasVersionField ? 57 : 53;
      diagnostic += '; wilFormat=DelphiShortString; titleLength=$titleLength; imageCount=$count; colorCount=$colorCount; paletteSize=$paletteSize; verFlag=$versionFlag; endian=little; paletteOffset=$paletteOffset';
    }
    if (count <= 0 || count > 100000) return fail('WIL_HEADER_UNRECOGNIZED: invalid image count=$count');
    // MirGo uses 8-bit indexed pixels for colorCount <= 256 and RGB565
    // for colorCount > 256; do not reject the latter at metadata stage.
    if (colorCount <= 0) return fail('WIL_HEADER_UNRECOGNIZED: invalid color count=$colorCount');
    if (paletteOffset + 1024 > fileLength) return fail('WIL_PALETTE_OUT_OF_BOUNDS: paletteOffset=$paletteOffset paletteLength=1024 fileLength=$fileLength');

    final rawPalette = _readAt(wil, paletteOffset, 1024);
    final palette = Uint8List(1024);
    for (var i = 0; i < 256; i++) {
      final p = i * 4;
      palette[p] = rawPalette[p + 2];
      palette[p + 1] = rawPalette[p + 1];
      palette[p + 2] = rawPalette[p];
      palette[p + 3] = i == 0 ? 0 : 255;
    }

    final wixPath = _resolveFileCaseInsensitive(_replaceExtension(wilPath, '.wix'), '.wix');
    if (!File(wixPath).existsSync()) {
      diagnostic += '; expectedWix=$wixPath; wixExists=false';
      return fail('WIX_FILE_MISSING');
    }
    wix = File(wixPath).openSync(mode: FileMode.read);
    final wixLength = wix.lengthSync();
    if (wixLength < 5) {
      diagnostic += '; wix=$wixPath; wixLength=$wixLength';
      return fail('WIX_HEADER_TRUNCATED');
    }
    // The #INDX variant has a fixed 44-byte ASCII title, followed by a
    // little-endian Int32 count and 4-byte absolute frame positions.
    // Keep the legacy Delphi ShortString layout as a separate, explicit path.
    final wixPrefix = _readAt(wix, 0, wixLength < 44 ? wixLength : 44);
    final wixMarker = wixPrefix.length >= 5
        ? String.fromCharCodes(wixPrefix.sublist(0, 5))
        : '';
    final bool isIndxHeader = wixMarker == '#INDX';
    final int offsetsStart;
    final int indexCount;
    if (isIndxHeader) {
      if (wixLength < 48) {
        diagnostic += '; wix=$wixPath; wixLength=$wixLength; wixHeaderBytes="${hex(wixPrefix)}"; wixFormat=#INDX';
        return fail('WIX_HEADER_TRUNCATED: #INDX requires 44-byte title and 4-byte count');
      }
      final countBytes = _readAt(wix, 44, 4);
      indexCount = ByteData.sublistView(countBytes).getInt32(0, Endian.little);
      offsetsStart = 48;
      diagnostic += '; wixFormat=#INDX; wixTitleBytes=44; wixHeaderBytes="${hex(wixPrefix)}"';
    } else {
      if (wixLength < 45) {
        diagnostic += '; wix=$wixPath; wixLength=$wixLength; wixHeaderBytes="${hex(wixPrefix)}"';
        return fail('WIX_HEADER_TRUNCATED');
      }
      final wixTitleLength = wixPrefix[0];
      if (wixTitleLength > 40) {
        diagnostic += '; wix=$wixPath; wixLength=$wixLength; wixHeaderBytes="${hex(wixPrefix)}"';
        return fail('WIX_HEADER_UNRECOGNIZED');
      }
      final countBytes = _readAt(wix, 41, 4);
      indexCount = ByteData.sublistView(countBytes).getInt32(0, Endian.little);
      offsetsStart = hasVersionField ? 49 : 45;
      diagnostic += '; wixFormat=DelphiShortString; wixTitleLength=$wixTitleLength';
    }
    if (indexCount < 0 || indexCount > 100000) {
      diagnostic += '; wixIndexCount=$indexCount; wixOffsetsStart=$offsetsStart';
      return fail('INDEX_CORRUPT: invalid WIX index count=$indexCount');
    }
    final firstOffset = indexCount > 0 && offsetsStart + 4 <= wixLength
        ? ByteData.sublistView(_readAt(wix, offsetsStart, 4)).getInt32(0, Endian.little) : null;
    diagnostic += '; wix=$wixPath; wixLength=$wixLength; wixIndexCount=$indexCount; firstFrameOffset=$firstOffset; wixOffsetsStart=$offsetsStart';
    if (indexCount != count) return fail('WIX_WIL_COUNT_MISMATCH: wixIndexCount=$indexCount wilImageCount=$count');
    if (count > (wixLength - offsetsStart) ~/ 4) {
      return fail('INDEX_CORRUPT: WIX index table exceeds file; offsetsStart=$offsetsStart indexCount=$count wixLength=$wixLength');
    }

    final offsetBytes = _readAt(wix, offsetsStart, count * 4);
    final offsetData = ByteData.sublistView(offsetBytes);
    final offsets = List<int>.generate(count, (i) => offsetData.getInt32(i * 4, Endian.little), growable: false);
    final minimumFrameHeader = version == 0 ? 12 : 8;
    for (var i = 0; i < offsets.length; i++) {
      final offset = offsets[i];
      if (offset == 0) continue;
      if (offset < paletteOffset + 1024 || offset < 0 || offset + minimumFrameHeader > fileLength) {
        diagnostic += '; invalidIndex=$i; invalidOffset=$offset; minAllowed=${paletteOffset + 1024}; frameHeaderBytes=$minimumFrameHeader; fileLength=$fileLength';
        return fail('WIX_INDEX_OUT_OF_BOUNDS: index=$i offset=$offset');
      }
    }
    diagnostic += '; validOffsets=${offsets.length}; firstFrameOffset=$firstOffset';
    return <String, Object?>{'ok': true, 'wilPath': wilPath, 'wixPath': wixPath, 'frameCount': count,
      'colorCount': colorCount, 'version': version, 'paletteOffset': paletteOffset,
      'fileLength': fileLength, 'palette': palette, 'offsets': offsets, 'diagnostic': diagnostic};
  } catch (error) {
    return fail('WIL_INDEX_PARSE_EXCEPTION: $error');
  } finally {
    try { wil?.closeSync(); } catch (_) {}
    try { wix?.closeSync(); } catch (_) {}
  }
}

/// Reads and converts one frame in a worker isolate; output is RGBA8888.
Map<String, Object?> _decodeWilFrame(
  String path, int expectedLength, int offset, int colorCount,
  int version, Uint8List palette, int index,
) {
  RandomAccessFile? file;
  try {
    file = File(path).openSync(mode: FileMode.read);
    final length = file.lengthSync();
    if (length != expectedLength || offset <= 0) return <String, Object?>{'ok': false, 'error': 'file changed or bad offset'};
    final headerLength = version == 0 ? 12 : 8;
    final header = _readAt(file, offset, headerLength);
    final info = ByteData.sublistView(header);
    final width = info.getInt16(0, Endian.little);
    final height = info.getInt16(2, Endian.little);
    final hotX = info.getInt16(4, Endian.little);
    final hotY = info.getInt16(6, Endian.little);
    if (width <= 0 || height <= 0 || width > 4096 || height > 4096) {
      return <String, Object?>{'ok': false, 'error': 'invalid dimensions ${width}x$height'};
    }
    final bpp = colorCount > 256 ? 16 : 8;
    final rowBytes = (((width * bpp) + 31) ~/ 32) * 4;
    final payloadLength = rowBytes * height;
    final payloadOffset = offset + headerLength;
    if (payloadOffset + payloadLength > length) return <String, Object?>{'ok': false, 'error': 'pixel payload truncated'};
    final raw = _readAt(file, payloadOffset, payloadLength);
    final rgba = Uint8List(width * height * 4);
    for (var sourceY = 0; sourceY < height; sourceY++) {
      final targetY = height - 1 - sourceY;
      final row = sourceY * rowBytes;
      for (var x = 0; x < width; x++) {
        final dst = (targetY * width + x) * 4;
        if (bpp == 8) {
          final paletteOffset = raw[row + x] * 4;
          rgba[dst] = palette[paletteOffset];
          rgba[dst + 1] = palette[paletteOffset + 1];
          rgba[dst + 2] = palette[paletteOffset + 2];
          rgba[dst + 3] = palette[paletteOffset + 3];
        } else {
          final src = row + x * 2;
          final value = raw[src] | (raw[src + 1] << 8);
          if (value != 0) {
            rgba[dst] = ((value >> 11) & 0x1f) << 3;
            rgba[dst + 1] = ((value >> 5) & 0x3f) << 2;
            rgba[dst + 2] = (value & 0x1f) << 3;
            rgba[dst + 3] = 255;
          }
        }
      }
    }
    return <String, Object?>{'ok': true, 'index': index, 'width': width, 'height': height, 'hotX': hotX, 'hotY': hotY, 'rgba': rgba};
  } catch (error) {
    return <String, Object?>{'ok': false, 'error': error.toString()};
  } finally {
    try { file?.closeSync(); } catch (_) {}
  }
}

Uint8List _readAt(RandomAccessFile file, int offset, int length) {
  if (offset < 0 || length < 0 || offset + length > file.lengthSync()) {
    throw FormatException('read outside file: offset=$offset length=$length');
  }
  file.setPositionSync(offset);
  final bytes = file.readSync(length);
  if (bytes.length != length) throw FormatException('short read: expected=$length actual=${bytes.length}');
  return Uint8List.fromList(bytes);
}

String _replaceExtension(String path, String extension) {
  final slash = path.lastIndexOf(Platform.pathSeparator);
  final dot = path.lastIndexOf('.');
  return dot <= slash ? '$path$extension' : path.substring(0, dot) + extension;
}

String _resolveFileCaseInsensitive(String path, String extension) {
  if (File(path).existsSync()) return path;
  final directory = Directory(File(path).parent.path);
  if (!directory.existsSync()) return path;
  final base = _baseName(path).toLowerCase();
  try {
    for (final entity in directory.listSync(followLinks: false)) {
      if (entity is! File) continue;
      final name = entity.uri.pathSegments.last;
      if (_extension(name).toLowerCase() == extension.toLowerCase() &&
          _baseName(name).toLowerCase() == base) return entity.path;
    }
  } catch (_) {}
  return path;
}

String _baseName(String path) {
  final name = path.split(RegExp(r'[/\\]')).last;
  final dot = name.lastIndexOf('.');
  return dot < 0 ? name : name.substring(0, dot);
}

String _extension(String path) {
  final name = path.split(RegExp(r'[/\\]')).last;
  final dot = name.lastIndexOf('.');
  return dot < 0 ? '' : name.substring(dot);
}
