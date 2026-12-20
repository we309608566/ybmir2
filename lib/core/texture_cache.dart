import 'dart:collection';
import 'dart:ui' as ui;

/// 全局纹理缓存。ui.Image 的唯一所有者是本类；调用方不得自行 dispose。
class TextureCache {
  TextureCache._({int capacity = 400}) : _capacity = capacity;

  static final TextureCache instance = TextureCache._();

  final LinkedHashMap<String, ui.Image> _images = LinkedHashMap();
  final Map<String, Future<ui.Image?>> _pending = {};
  final Set<String> _pinned = <String>{};
  int _capacity;
  int _bytes = 0;

  int get capacity => _capacity;

  set capacity(int value) {
    _capacity = value.clamp(1, 10000).toInt();
    _evictIfNeeded();
  }

  /// 命中时更新 LRU 顺序；未命中时同 key 的并发请求共享同一个解码任务。
  ui.Image? get(String key) {
    final image = _images.remove(key);
    if (image == null) return null;
    _images[key] = image;
    return image;
  }

  Future<ui.Image?> getOrLoad(
    String key,
    Future<ui.Image?> Function() loader,
  ) {
    final cached = get(key);
    if (cached != null) return Future.value(cached);
    final existing = _pending[key];
    if (existing != null) return existing;

    late final Future<ui.Image?> task;
    task = Future<ui.Image?>.sync(loader).then((image) {
      if (image == null) return null;
      // 解码期间若缓存已被其他请求填入，释放重复解码出来的图像。
      final already = _images[key];
      if (already != null) {
        image.dispose();
        _touch(key);
        return already;
      }
      _images[key] = image;
      _bytes += _estimateBytes(image);
      _evictIfNeeded();
      return _images[key];
    }).whenComplete(() {
      _pending.remove(key);
    });
    _pending[key] = task;
    return task;
  }

  void _touch(String key) {
    final image = _images.remove(key);
    if (image != null) _images[key] = image;
  }

  /// 固定长期被 Sprite 等组件直接引用的纹理，避免 LRU 淘汰后留下已释放引用。
  void pin(String key) => _pinned.add(key);

  void unpin(String key) => _pinned.remove(key);

  int _estimateBytes(ui.Image image) => image.width * image.height * 4;

  void _evictIfNeeded() {
    while (_images.length > _capacity) {
      final oldestKey = _images.keys.firstWhere(
        (key) => !_pinned.contains(key),
        orElse: () => '',
      );
      // 所有超限项都被固定时暂不淘汰；正常游戏仅固定玩家纹理。
      if (oldestKey.isEmpty) break;
      final image = _images.remove(oldestKey)!;
      _bytes -= _estimateBytes(image);
      // ui.Image 持有原生/引擎侧像素资源；仅从 Map 删除不会释放 GPU/Skia 内存，
      // 必须调用 dispose() 归还底层资源，否则长时间移动会持续累积并最终卡死。
      image.dispose();
    }
  }

  Map<String, int> stats() => <String, int>{
        'cacheCount': _images.length,
        'cacheBytes': _bytes,
        'capacity': _capacity,
        'pendingCount': _pending.length,
      };

  /// 应用退出或明确切换整套素材时调用；普通场景切换不应随意清空共享缓存。
  void clear() {
    for (final image in _images.values) {
      // 清空时同样必须 dispose，避免只清 Dart 引用而泄漏底层图像资源。
      image.dispose();
    }
    _images.clear();
    _pinned.clear();
    _bytes = 0;
  }
}
