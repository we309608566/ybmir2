import 'dart:io';
import 'package:path/path.dart' as p;
import 'lru_cache.dart';
import 'wil_frame.dart';
import 'wil_parser.dart';
class ResourceManager {
  ResourceManager(this.root);
  static ResourceManager? instance;
  final String root;
  final LruCache<String, WilFrame> _cache = LruCache(256);
  Future<WilFrame?> loadFrame(String relativePath) async {
    final cached = _cache.get(relativePath);
    if (cached != null) return cached;
    final file = File(p.join(root, 'data', relativePath));
    if (!await file.exists()) return null;
    final frames = await WilParser.parseWil(file.path);
    if (frames.isEmpty) return null;
    _cache.put(relativePath, frames.first);
    return frames.first;
  }
  WilFrame? getFrame(String key) => _cache.get(key);
  void tick() {}
  void dispose() { _cache.clear(); }
}
