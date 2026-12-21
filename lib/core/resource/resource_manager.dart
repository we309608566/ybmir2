import 'dart:collection';
import 'dart:io';

import '../../common/game_const.dart';
import 'anniversary_wil_library.dart';

enum ResourceKind { data, map, wav, server }

/// Resolves resources only inside their designated original resource folders.
///
/// WIL/WIX pairs in /mir2/data are opened from the device filesystem. Frame
/// decoding remains lazy so a large library is not decoded into memory at boot.
class ResourceManager {
  final LinkedHashMap<String, Object> _cache = LinkedHashMap();
  final Map<String, AnniversaryWilLibrary> _wilLibraries = {};
  final List<String> diagnostics = [];
  int maxEntries = 128;

  Map<String, AnniversaryWilLibrary> get wilLibraries =>
      Map.unmodifiable(_wilLibraries);

  String pathFor(ResourceKind kind, String relativePath) {
    final normalized = relativePath.replaceAll('\\\\', '/');
    if (normalized.startsWith('/') || normalized.split('/').contains('..')) {
      throw ArgumentError.value(
        relativePath,
        'relativePath',
        'Path traversal is not allowed',
      );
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

  /// Opens every matching ten-anniversary #ILIB/#INDX pair in data/.
  /// Unknown or incomplete pairs are reported, never guessed or decoded.
  Future<int> initializeDataLibraries() async {
    _wilLibraries.clear();
    diagnostics.clear();
    final dataDirectory = Directory(GameConst.dataPath);
    if (!await dataDirectory.exists()) {
      diagnostics.add('DATA_DIRECTORY_MISSING path=${dataDirectory.path}');
      return 0;
    }

    final filesByPath = <String, File>{};
    await for (final entity
        in dataDirectory.list(recursive: true, followLinks: false)) {
      if (entity is File) {
        final relative = _relativeTo(dataDirectory.path, entity.path);
        filesByPath[relative.toLowerCase()] = entity;
      }
    }

    final wilFiles = filesByPath.entries
        .where((entry) => entry.key.endsWith('.wil'))
        .toList(growable: false)
      ..sort((a, b) => a.key.compareTo(b.key));

    for (final entry in wilFiles) {
      final wilPath = entry.key;
      final wixPath = wilPath.substring(0, wilPath.length - 4) + '.wix';
      final wixFile = filesByPath[wixPath];
      if (wixFile == null) {
        diagnostics.add('WIX_PAIR_MISSING wil=$wilPath expected=$wixPath');
        continue;
      }
      final wilFile = entry.value;
      try {
        final raf = await wilFile.open();
        late final String magic;
        try {
          final header = await raf.read(5);
          magic = String.fromCharCodes(header);
        } finally {
          await raf.close();
        }
        if (magic != '#ILIB') {
          diagnostics.add('WIL_FORMAT_UNSUPPORTED path=$wilPath magic=$magic');
          continue;
        }
        final library = await AnniversaryWilLibrary.open(
          wilFile: wilFile,
          wixFile: wixFile,
        );
        _wilLibraries[wilPath] = library;
        diagnostics.add('WIL_LIBRARY_OPENED ${library.diagnostic}');
      } on Object catch (error) {
        diagnostics.add('WIL_LIBRARY_FAILED path=$wilPath error=$error');
      }
    }
    // Verified ten-anniversary Prguse control frames: decode from the user's
    // local files at startup; do not invent indices for other libraries.
    for (final entry in _wilLibraries.entries) {
      final basename = entry.key.split('/').last;
      if (basename != 'prguse.wil') continue;
      for (final index in const [66, 67, 68, 69, 70, 72]) {
        try {
          final frame = await entry.value.decodeFrame(index);
          if (frame == null) {
            diagnostics.add('WIL_FRAME_EMPTY file=${entry.key} index=$index');
            continue;
          }
          putCached('${entry.key}#$index', frame);
          diagnostics.add(
            'WIL_FRAME_DECODED file=${entry.key} index=$index '
            'size=${frame.width}x${frame.height} hot=${frame.hotX},${frame.hotY}',
          );
        } on Object catch (error) {
          diagnostics.add(
            'WIL_FRAME_FAILED file=${entry.key} index=$index error=$error',
          );
        }
      }
    }
    diagnostics.add('WIL_LIBRARY_COUNT count=${_wilLibraries.length}');
    return _wilLibraries.length;
  }

  Future<AnniversaryWilFrame?> decodeWilFrame(
    String relativeWilPath,
    int frameIndex,
  ) async {
    final key = relativeWilPath.replaceAll('\\\\', '/').toLowerCase();
    final library = _wilLibraries[key];
    if (library == null) {
      throw StateError('WIL library is not opened: $relativeWilPath');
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
    diagnostics.clear();
  }
}
