import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flame/components.dart';
import 'package:flutter/foundation.dart';

import '../../core/map_parser.dart';
import '../../core/texture_cache.dart';
import '../../core/wil_parser.dart';

/// 使用真实 .map + WIL/WIX 素材；地图结构保持 Delphi 52/12 字节及列优先索引。
class MapComponent extends Component {
  MapComponent({required this.clientAssets});

  final String clientAssets;
  static const double tileWidth = 48;
  static const double tileHeight = 32;
  static const ui.Color _placeholderColor = ui.Color(0x553C2525);
  static final ui.Paint _placeholderPaint = ui.Paint()..color = _placeholderColor;
  static final ui.Paint _normalPaint = ui.Paint()
    ..filterQuality = ui.FilterQuality.none;
  static final ui.Paint _blendPaint = ui.Paint()
    ..filterQuality = ui.FilterQuality.none
    ..blendMode = ui.BlendMode.plus;

  /// 诊断页订阅该值，游戏运行时实时把 PERF 行写入原有日志区。
  static final ValueNotifier<String> perfLine =
      ValueNotifier<String>('[PERF] 等待地图渲染…');

  MapParseResult? map;
  WilParser? tiles;
  WilParser? smTiles;
  WilParser? hum;
  final Map<int, WilParser?> _objects = {};
  final Map<int, Future<WilParser?>> _objectLoads = {};
  final Set<int> _objectLoadRequested = <int>{};
  final Set<String> _requested = {};
  int _frameCount = 0;
  int _visibleTiles = 0;
  double _fpsElapsed = 0;
  int _fpsFrames = 0;
  double _fps = 0;
  bool _centerLogged = false;
  int _animationClock = 0;
  late String _dataDir;

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    final mapPath = '$clientAssets/Map/0.map';
    _dataDir = await _dataDirectory();
    map = await MapParser.parse(mapPath,
        onLog: (message) => debugPrint(message));
    tiles = await WilParser.load('$_dataDir/Tiles.wil');
    smTiles = await WilParser.load('$_dataDir/SmTiles.wil');
    hum = await WilParser.load('$_dataDir/Hum.wil');
    debugPrint('[WIL] Tiles.wil images=${tiles!.imageCount}');
    debugPrint('[WIL] SmTiles.wil images=${smTiles!.imageCount}');
    debugPrint('[WIL] Hum.wil images=${hum!.imageCount}');
    debugPrint('[MAP] ${map!.header.wWidth}x${map!.header.wHeight}; '
        'tile=48x32; fileIndex=x*Height+y');
  }

  Future<String> _dataDirectory() async {
    // 避免每次渲染访问文件系统；目录只在组件加载阶段确定。
    final data = Directory('$clientAssets/Data');
    return await data.exists() ? data.path : clientAssets;
  }

  Future<WilParser?> _objectsFor(int area) {
    if (_objects.containsKey(area)) return Future.value(_objects[area]);
    return _objectLoads.putIfAbsent(area, () async {
      final filename = area == 0 ? 'Objects.wil' : 'Objects${area + 1}.wil';
      final path = '$_dataDir/$filename';
      try {
        final parser = await WilParser.load(path);
        _objects[area] = parser;
        return parser;
      } catch (error) {
        debugPrint('[WIL][WARN] $filename unavailable: $error');
        _objects[area] = null;
        return null;
      }
    });
  }

  /// 加载指定 Objects{area+1}.wil 的零基图像索引，供独立 Y-Sort 场景物件复用。
  Future<ui.Image?> loadObjectImage(int area, int index) async {
    final parser = await _objectsFor(area);
    if (parser == null || index < 0 || index >= parser.imageCount) return null;
    final key = _key(parser, index);
    return TextureCache.instance.getOrLoad(
      key,
      () => parser.decodeImage(index),
    );
  }

  /// 加载 SmTiles.wil 的零基图像索引，作为测试物件候选素材回退。
  Future<ui.Image?> loadSmTileImage(int index) async {
    final parser = smTiles;
    if (parser == null || index < 0 || index >= parser.imageCount) return null;
    final key = _key(parser, index);
    return TextureCache.instance.getOrLoad(
      key,
      () => parser.decodeImage(index),
    );
  }

  String _key(WilParser parser, int index) => '${parser.path.split('/').last}#$index';

  void _request(WilParser? parser, int index) {
    if (parser == null || index < 0 || index >= parser.imageCount) return;
    final key = _key(parser, index);
    if (TextureCache.instance.get(key) != null || !_requested.add(key)) return;
    unawaited(TextureCache.instance
        .getOrLoad(key, () => parser.decodeImage(index))
        .then((_) {})
        .catchError((Object error) {
      debugPrint('[WIL][ERROR] $key: $error');
    }).whenComplete(() => _requested.remove(key)));
  }

  ui.Image? _image(WilParser? parser, int index) {
    if (parser == null || index < 0) return null;
    return TextureCache.instance.get(_key(parser, index));
  }

  void _draw(ui.Canvas canvas, WilParser? parser, int index,
      double x, double y, {bool blend = false, bool bottomAlign = false}) {
    if (parser == null || index < 0) return;
    _request(parser, index);
    final image = _image(parser, index);
    if (image == null) {
      // 缓存未命中时只画轻量占位，不在 render 中等待或同步解码。
      canvas.drawRect(
        ui.Rect.fromLTWH(x, y, tileWidth, tileHeight),
        _placeholderPaint,
      );
      return;
    }
    final destY = bottomAlign ? y + tileHeight - image.height : y;
    final dest = ui.Rect.fromLTWH(
        x, destY, image.width.toDouble(), image.height.toDouble());
    canvas.drawImageRect(
      image,
      ui.Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
      dest,
      blend ? _blendPaint : _normalPaint,
    );
  }

  @override
  void update(double dt) {
    super.update(dt);
    _fpsElapsed += dt;
    _fpsFrames++;
    if (_fpsElapsed >= 1) {
      _fps = _fpsFrames / _fpsElapsed;
      _fpsFrames = 0;
      _fpsElapsed = 0;
    }
  }

  @override
  void render(ui.Canvas canvas) {
    final m = map;
    final tileFile = tiles;
    if (m == null || tileFile == null) return;

    // Flame 已将 Canvas 变换到组件世界坐标；局部 clip bounds 就是相机视口。
    final clip = canvas.getLocalClipBounds();
    final minX = (clip.left / tileWidth).floor().clamp(0, m.header.wWidth - 1).toInt();
    final maxX = (clip.right / tileWidth).ceil().clamp(0, m.header.wWidth - 1).toInt();
    final minY = (clip.top / tileHeight).floor().clamp(0, m.header.wHeight - 1).toInt();
    final maxY = (clip.bottom / tileHeight).ceil().clamp(0, m.header.wHeight - 1).toInt();
    if (maxX < minX || maxY < minY) return;

    final visible = (maxX - minX + 1) * (maxY - minY + 1);
    _visibleTiles = visible;
    _animationClock++;

    // 背景层 2x2；从可视区域向外对齐偶数格，不扫描整张地图。
    for (var x = minX - (minX % 2); x <= maxX; x += 2) {
      for (var y = minY - (minY % 2); y <= maxY; y += 2) {
        final tile = m.tileAt(x, y);
        final id = (tile.wBkImg & 0x7fff) - 1;
        if (id >= 0) {
          _draw(canvas, tileFile, id, x * tileWidth, y * tileHeight);
        }
      }
    }

    // 中间层只遍历可见格。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = m.tileAt(x, y);
        final id = (tile.wMidImg & 0x7fff) - 1;
        if (id >= 0) {
          _draw(canvas, smTiles, id, x * tileWidth, y * tileHeight);
        }
      }
    }

    // 前景图可能高于一个格子；只额外扩展纵向 20 格，不扫描整图。
    final frontMinY = (minY - 20).clamp(0, m.header.wHeight - 1).toInt();
    for (var x = minX; x <= maxX; x++) {
      for (var y = frontMinY; y <= maxY; y++) {
        final tile = m.tileAt(x, y);
        final baseId = (tile.wFrImg & 0x7fff) - 1;
        if (baseId < 0) continue;
        final area = tile.btArea;
        final loader = _objects[area];
        if (loader == null) {
          if (_objectLoadRequested.add(area)) {
            unawaited(_objectsFor(area).then((loaded) {
              if (loaded != null) _request(loaded, baseId);
            }));
          }
          continue;
        }
        var id = baseId;
        final frames = tile.animationFrameCount;
        if (frames > 0) id += (_animationClock ~/ (1 + tile.btAniTick)) % frames;
        if (tile.doorOpen && tile.doorId != 0) {
          id += tile.btDoorOffset & 0x7f;
        }
        _request(loader, id);
        final image = _image(loader, id);
        if (image == null) {
          canvas.drawRect(
            ui.Rect.fromLTWH(x * tileWidth, y * tileHeight, tileWidth, tileHeight),
            _placeholderPaint,
          );
          continue;
        }
        final blend = tile.alphaBlend;
        final hotspot = loader.hotspot(id);
        final destX = blend ? x * tileWidth + hotspot.dx - 2 : x * tileWidth;
        final destY = blend
            ? y * tileHeight + hotspot.dy - 68
            : y * tileHeight + tileHeight - image.height;
        canvas.drawImageRect(
          image,
          ui.Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
          ui.Rect.fromLTWH(destX, destY,
              image.width.toDouble(), image.height.toDouble()),
          blend ? _blendPaint : _normalPaint,
        );
      }
    }

    if (!_centerLogged) {
      _centerLogged = true;
      final cx = ((minX + maxX) ~/ 2).clamp(0, m.header.wWidth - 1).toInt();
      final cy = ((minY + maxY) ~/ 2).clamp(0, m.header.wHeight - 1).toInt();
      final tile = m.tileAt(cx, cy);
      final id = (tile.wBkImg & 0x7fff) - 1;
      _request(tileFile, id);
      unawaited(TextureCache.instance
          .getOrLoad('Tiles.wil#$id', () => tileFile.decodeImage(id))
          .then((image) {
        debugPrint('[MAP] center=($cx,$cy) idx=${cx * m.header.wHeight + cy} '
            'Back=0x${tile.wBkImg.toRadixString(16).padLeft(4, '0').toUpperCase()} '
            'source=Tiles.wil[$id] size=${image?.width ?? 0}x${image?.height ?? 0}');
      }));
    }

    if (++_frameCount % 30 == 0) {
      final stats = TextureCache.instance.stats();
      final line = '[PERF] visibleTiles=$_visibleTiles | '
          'cacheCount=${stats['cacheCount']} | '
          'cacheBytes≈${stats['cacheBytes']} | fps=${_fps.toStringAsFixed(1)}';
      debugPrint(line);
      perfLine.value = line;
    }
  }

  @override
  void onRemove() {
    // 不在地图组件卸载时清空共享纹理池：玩家精灵可能仍引用同一 ui.Image；
    // 缓存统一由 LRU 管理并在淘汰时 dispose，避免悬空引用。
    tiles?.clearCache();
    smTiles?.clearCache();
    hum?.clearCache();
    for (final parser in _objects.values) {
      parser?.clearCache();
    }
    super.onRemove();
  }
}