import 'dart:collection';
import 'dart:io';

import '../../common/game_const.dart';
import 'anniversary_wil_library.dart';
import 'wil_format_detector.dart';

enum ResourceKind { data, map, wav, server }

/// Resource paths remain case-preserving. Login libraries use Delphi names.
class ResourceManager {
  final LinkedHashMap<String, Object> _cache = LinkedHashMap();
  final Map<String, AnniversaryWilLibrary> _wilLibraries = {};
  final Map<String, AnniversaryWilLibrary> _loginLibraries = {};
  final List<String> diagnostics = [];
  int maxEntries = 128;

  static const Map<String, String> loginLibraryFiles = {
    'Prguse': 'Prguse.wil',
    // Delphi Share.pas (CUSTOMLIBFILE=0) binds g_WMainImages to Data/Prguse.wil.
    // Keep a separate logical handle/cache; this is not a fallback lookup.
    'WMainImages': 'Prguse.wil',
    'WChrSelImages': 'ChrSel.wil',
  };

  Map<String, AnniversaryWilLibrary> get wilLibraries =>
      Map.unmodifiable(_wilLibraries);
  Map<String, AnniversaryWilLibrary> get loginLibraries =>
      Map.unmodifiable(_loginLibraries);

  String pathFor(ResourceKind kind, String relativePath) {
    final normalized = relativePath.replaceAll(String.fromCharCode(92), '/');
    if (normalized.startsWith('/') || normalized.split('/').contains('..')) {
      throw ArgumentError.value(relativePath, 'relativePath',
          'Path traversal is not allowed');
    }
    final base = switch (kind) {
      ResourceKind.data => GameConst.dataPath,
      ResourceKind.map => GameConst.mapPath,
      ResourceKind.wav => GameConst.wavPath,
      ResourceKind.server => GameConst.serverPath,
    };
    return '$base/$normalized';
  }

  Future<bool> exists(ResourceKind kind, String relativePath) async =>
      File(pathFor(kind, relativePath)).exists();

  /// Opens three logical handles in order. The Delphi source maps Prguse and
  /// WMainImages to the same physical Prguse.wil pair; WChrSelImages maps to
  /// ChrSel.wil. A missing/unknown/unsupported library aborts the whole load.
  Future<void> preloadLoginResources() async {
    _loginLibraries.clear();
    diagnostics.clear();
    for (final entry in loginLibraryFiles.entries) {
      final name = entry.key;
      final wilFile = File(pathFor(ResourceKind.data, entry.value));
      final wixName = entry.value.substring(0, entry.value.length - 4) + '.WIX';
      final wixFile = File(pathFor(ResourceKind.data, wixName));

      if (!await wilFile.exists()) {
        diagnostics.add('LOGIN_LIBRARY_FAILED name=$name branch=unknown reason=WIL_MISSING path=${wilFile.path}');
        _loginLibraries.clear();
        throw FileSystemException('登录资源库 WIL 文件缺失', wilFile.path);
      }
      if (!await wixFile.exists()) {
        diagnostics.add('LOGIN_LIBRARY_FAILED name=$name branch=unknown reason=WIX_MISSING path=${wixFile.path}');
        _loginLibraries.clear();
        throw FileSystemException('登录资源库 WIX 文件缺失', wixFile.path);
      }

      final branch = await WilFormatDetector.detect(
        wilFile: wilFile,
        wixFile: wixFile,
      );
      diagnostics.add('LOGIN_LIBRARY_DETECTED name=$name branch=${branch.name}');
      if (branch != WilFormatBranch.anniversary10) {
        diagnostics.add('LOGIN_LIBRARY_FAILED name=$name branch=${branch.name} reason=DECODER_UNAVAILABLE');
        _loginLibraries.clear();
        throw UnsupportedError(
          '登录资源库 $name 识别为 ${branch.name}，当前仅启用严格 anniversary10 解码',
        );
      }

      try {
        final library = await AnniversaryWilLibrary.open(
          wilFile: wilFile,
          wixFile: wixFile,
        );
        _loginLibraries[name] = library;
        diagnostics.add(
          'LOGIN_LIBRARY_READY name=$name branch=anniversary10 '
          'frameCount=${library.imageCount} path=${wilFile.path}',
        );
      } on Object catch (error) {
        diagnostics.add('LOGIN_LIBRARY_FAILED name=$name branch=anniversary10 error=$error');
        _loginLibraries.clear();
        rethrow;
      }
    }
    diagnostics.add('LOGIN_LIBRARIES_READY count=${_loginLibraries.length}');
  }

  /// Missing library or out-of-range frame returns null with a diagnostic.
  /// No lookup is attempted against another library name.
  Future<AnniversaryWilFrame?> getFrame(String libraryName, int frameIndex) async {
    final library = _loginLibraries[libraryName];
    if (library == null) {
      diagnostics.add('LOGIN_FRAME_MISSING library=$libraryName index=$frameIndex reason=LIBRARY_NOT_LOADED');
      return null;
    }
    if (frameIndex < 0 || frameIndex >= library.imageCount) {
      diagnostics.add('LOGIN_FRAME_MISSING library=$libraryName index=$frameIndex reason=INDEX_OUT_OF_RANGE frameCount=${library.imageCount}');
      return null;
    }
    final frame = await library.decodeFrame(frameIndex);
    if (frame == null) {
      diagnostics.add('LOGIN_FRAME_EMPTY library=$libraryName index=$frameIndex');
    } else {
      diagnostics.add('LOGIN_FRAME_DECODED library=$libraryName index=$frameIndex size=${frame.width}x${frame.height} origin=${frame.hotX},${frame.hotY}');
    }
    return frame;
  }

  /// Opens other recognized ten-anniversary pairs for diagnostics. Paths and
  /// case are preserved; this method is not used as the login preload gate.
  Future<int> initializeDataLibraries() async {
    _wilLibraries.clear();
    final dataDirectory = Directory(GameConst.dataPath);
    if (!await dataDirectory.exists()) {
      diagnostics.add('DATA_DIRECTORY_MISSING path=${dataDirectory.path}');
      return 0;
    }
    final filesByPath = <String, File>{};
    await for (final entity in dataDirectory.list(recursive: true, followLinks: false)) {
      if (entity is File) {
        filesByPath[_relativeTo(dataDirectory.path, entity.path)] = entity;
      }
    }
    final wilFiles = filesByPath.entries
        .where((entry) => entry.key.toLowerCase().endsWith('.wil'))
        .toList(growable: false)
      ..sort((a, b) => a.key.compareTo(b.key));
    for (final entry in wilFiles) {
      final wixPath = entry.key.substring(0, entry.key.length - 4) + '.WIX';
      final wixFile = filesByPath[wixPath];
      if (wixFile == null) {
        diagnostics.add('WIX_PAIR_MISSING wil=${entry.key} expected=$wixPath');
        continue;
      }
      final branch = await WilFormatDetector.detect(wilFile: entry.value, wixFile: wixFile);
      diagnostics.add('WIL_FORMAT_DETECTED path=${entry.key} branch=${branch.name}');
      if (branch != WilFormatBranch.anniversary10) continue;
      final library = await AnniversaryWilLibrary.open(wilFile: entry.value, wixFile: wixFile);
      _wilLibraries[entry.key] = library;
      diagnostics.add('WIL_LIBRARY_OPENED ${library.diagnostic}');
    }
    diagnostics.add('WIL_LIBRARY_COUNT count=${_wilLibraries.length}');
    return _wilLibraries.length;
  }

  Future<AnniversaryWilFrame?> decodeWilFrame(String relativeWilPath, int frameIndex) async {
    final key = relativeWilPath.replaceAll(String.fromCharCode(92), '/');
    final library = _wilLibraries[key];
    if (library == null) {
      diagnostics.add('WIL_LIBRARY_NOT_OPEN path=$key index=$frameIndex');
      return null;
    }
    if (frameIndex < 0 || frameIndex >= library.imageCount) {
      diagnostics.add('WIL_FRAME_OUT_OF_RANGE path=$key index=$frameIndex frameCount=${library.imageCount}');
      return null;
    }
    return library.decodeFrame(frameIndex);
  }

  String _relativeTo(String root, String path) {
    final prefix = root.endsWith('/') ? root : '$root/';
    return path.startsWith(prefix) ? path.substring(prefix.length) : path;
  }

  T? getCached<T extends Object>(String key) {
    final value = _cache.remove(key);
    if (value == null) return null;
    _cache[key] = value;
    return value is T ? value : null;
  }

  void putCached(String key, Object value) {
    _cache.remove(key);
    _cache[key] = value;
    while (_cache.length > maxEntries) {
      _cache.remove(_cache.keys.first);
    }
  }

  void clear() {
    _cache.clear();
    _wilLibraries.clear();
    _loginLibraries.clear();
    diagnostics.clear();
  }
}
