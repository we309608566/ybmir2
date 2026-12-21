import 'dart:collection';
import 'dart:io';
import '../../common/game_const.dart';

enum ResourceKind { data, map, wav }

class ResourceManager {
  final LinkedHashMap<String, Object> _cache = LinkedHashMap();
  int maxEntries = 128;

  String pathFor(ResourceKind kind, String relativePath) {
    final normalized = relativePath.replaceAll('\\\\', '/');
    if (normalized.startsWith('/') || normalized.split('/').contains('..')) {
      throw ArgumentError.value(relativePath, 'relativePath', 'Path traversal is not allowed');
    }
    final base = switch (kind) {
      ResourceKind.data => GameConst.dataPath,
      ResourceKind.map => GameConst.mapPath,
      ResourceKind.wav => GameConst.wavPath,
    };
    return '$base/$normalized';
  }

  Future<bool> exists(ResourceKind kind, String relativePath) async =>
      File(pathFor(kind, relativePath)).exists();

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

  void clear() => _cache.clear();
}
