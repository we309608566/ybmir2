import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flame/components.dart';
import 'package:flutter/foundation.dart';

import '../../core/map_parser.dart';
import '../../core/wil_parser.dart';

/// 使用真实 .map + WIL/WIX 素材的地图层。
/// 坐标/资源规则依据 mirgo internal/mapformat/map.go 与 cmd/mapviewer/renderer.go。
class MapComponent extends Component {
  MapComponent({required this.clientAssets});

  final String clientAssets;
  static const double tileWidth = 48;
  static const double tileHeight = 32;

  MapParseResult? map;
  WilParser? tiles;
  WilParser? smTiles;
  WilParser? hum;
  final Map<int, WilParser?> _objects = {};
  final Map<int, Future<WilParser?>> _objectLoads = {};
  final Map<String, ui.Image> _decoded = {};
  final Set<String> _pending = {};
  bool _centerLogged = false;
  int _renderLogFrame = 0;

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    final mapPath = '$clientAssets/Map/0.map';
    final dataDir = await Directory('$clientAssets/Data').exists()
        ? '$clientAssets/Data'
        : clientAssets;

    map = await MapParser.parse(mapPath,
        onLog: (message) => debugPrint(message));
    tiles = await WilParser.load('$dataDir/Tiles.wil');
    smTiles = await WilParser.load('$dataDir/SmTiles.wil');
    hum = await WilParser.load('$dataDir/Hum.wil');

    debugPrint('[WIL] Tiles.wil images=${tiles!.imageCount}');
    debugPrint('[WIL] SmTiles.wil images=${smTiles!.imageCount}');
    debugPrint('[WIL] Hum.wil images=${hum!.imageCount}');
    debugPrint('[MAP] ${map!.header.wWidth}x${map!.header.wHeight}; '
        'tile=48x32; fileIndex=x*Height+y');
  }

  Future<WilParser?> _objectsFor(int area) async {
    if (_objects.containsKey(area)) return _objects[area];
    final pending = _objectLoads[area];
    if (pending != null) return pending;
    final filename = area == 0 ? 'Objects.wil' : 'Objects${area + 1}.wil';
    final dataDir = await Directory('$clientAssets/Data').exists()
        ? '$clientAssets/Data'
        : clientAssets;
    final future = () async {
      try {
        final parser = await WilParser.load('$dataDir/$filename');
        _objects[area] = parser;
        return parser;
      } catch (error) {
        debugPrint('[WIL][WARN] $filename unavailable: $error');
        _objects[area] = null;
        return null;
      }
    }();
    _objectLoads[area] = future;
    return future;
  }

  String _key(WilParser parser, int index) => '${parser.path}#$index';

  void _request(WilParser? parser, int index) {
    if (parser == null || index < 0 || index >= parser.imageCount) return;
    final key = _key(parser, index);
    if (_decoded.containsKey(key) || !_pending.add(key)) return;
    parser.image(index).then((image) {
      if (image != null) _decoded[key] = image;
    }).catchError((Object error) {
      debugPrint('[WIL][ERROR] $key: $error');
    }).whenComplete(() => _pending.remove(key));
  }

  ui.Image? _get(WilParser? parser, int index) {
    if (parser == null || index < 0) return null;
    return _decoded[_key(parser, index)];
  }

  @override
  void render(ui.Canvas canvas) {
    final m = map;
    final tileFile = tiles;
    if (m == null || tileFile == null) return;

    // Canvas 局部裁剪矩形即当前相机可见世界区域；只遍历视口及前景物体高度余量。
    final clip = canvas.getLocalClipBounds();
    final startX = (clip.left / tileWidth).floor().clamp(0, m.header.wWidth - 1).toInt();
    final endX = (clip.right / tileWidth).ceil().clamp(0, m.header.wWidth - 1).toInt();
    final startY = (clip.top / tileHeight).floor().clamp(0, m.header.wHeight - 1).toInt();
    final endY = (clip.bottom / tileHeight).ceil().clamp(0, m.header.wHeight - 1).toInt();
    if (endX < startX || endY < startY) return;

    // MirGo MapRenderer：背景层从偶数格起步，按 2x2 地表块绘制。
    for (var x = startX - (startX % 2); x <= endX; x += 2) {
      for (var y = startY - (startY % 2); y <= endY; y += 2) {
        final tile = m.tileAt(x, y);
        final id = (tile.wBkImg & 0x7fff) - 1; // mirgo ParseCells: index is 1-based.
        if (id < 0) continue;
        _request(tileFile, id);
        final image = _get(tileFile, id);
        if (image != null) {
          canvas.drawImageRect(
            image,
            ui.Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
            ui.Rect.fromLTWH(x * tileWidth, y * tileHeight,
                image.width.toDouble(), image.height.toDouble()),
            ui.Paint()..filterQuality = ui.FilterQuality.none,
          );
        }
      }
    }

    // 中间层来自 SmTiles.wil，按每个地图格绘制。
    for (var x = startX; x <= endX; x++) {
      for (var y = startY; y <= endY; y++) {
        final tile = m.tileAt(x, y);
        final id = (tile.wMidImg & 0x7fff) - 1;
        if (id < 0) continue;
        _request(smTiles, id);
        final image = _get(smTiles, id);
        if (image != null) {
          canvas.drawImageRect(
            image,
            ui.Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
            ui.Rect.fromLTWH(x * tileWidth, y * tileHeight,
                image.width.toDouble(), image.height.toDouble()),
            ui.Paint()..filterQuality = ui.FilterQuality.none,
          );
        }
      }
    }

    // 前景来自 Objects{Area+1}.wil；前景图像底部对齐格子底边。
    for (var x = startX; x <= endX; x++) {
      for (var y = startY - 20; y <= endY; y++) { // MirGo frontCullMargin=20，避免高建筑被提前剔除。
        if (y < 0 || y >= m.header.wHeight) continue;
        final tile = m.tileAt(x, y);
        var id = (tile.wFrImg & 0x7fff) - 1;
        if (id < 0) continue;
        final area = tile.btArea;
        final loaderFuture = _objectsFor(area);
        unawaited(loaderFuture.then((loader) {
          if (loader != null) _request(loader, id);
        }));
        final loader = _objects[area];
        if (loader == null) continue;
        final frames = tile.animationFrameCount;
        if (frames > 0) id += (_renderLogFrame ~/ (1 + tile.btAniTick)) % frames;
        if (tile.doorOpen && tile.doorId != 0) id += tile.btDoorOffset & 0x7f;
        _request(loader, id);
        final image = _get(loader, id);
        if (image == null) continue;
        final isBlend = tile.alphaBlend;
        final hotspot = loader.hotspot(id);
        final destX = isBlend ? x * tileWidth + hotspot.dx - 2 : x * tileWidth;
        final destY = isBlend
            ? y * tileHeight + hotspot.dy - 68
            : y * tileHeight + tileHeight - image.height;
        final paint = ui.Paint()
          ..filterQuality = ui.FilterQuality.none
          ..blendMode = isBlend ? ui.BlendMode.plus : ui.BlendMode.srcOver;
        canvas.drawImageRect(
          image,
          ui.Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
          ui.Rect.fromLTWH(destX, destY,
              image.width.toDouble(), image.height.toDouble()),
          paint,
        );
      }
    }

    if (!_centerLogged) {
      _centerLogged = true;
      final cx = ((startX + endX) ~/ 2).clamp(0, m.header.wWidth - 1).toInt();
      final cy = ((startY + endY) ~/ 2).clamp(0, m.header.wHeight - 1).toInt();
      final tile = m.tileAt(cx, cy);
      final id = (tile.wBkImg & 0x7fff) - 1;
      _request(tileFile, id);
      unawaited(tileFile.image(id).then((image) {
        debugPrint('[MAP] center=($cx,$cy) idx=${cx * m.header.wHeight + cy} '
            'Back=0x${tile.wBkImg.toRadixString(16).padLeft(4, '0').toUpperCase()} '
            'source=Tiles.wil[$id] size=${image?.width ?? 0}x${image?.height ?? 0}');
      }));
    }
    _renderLogFrame++;
  }

  @override
  void onRemove() {
    _decoded.clear();
    tiles?.clearCache();
    smTiles?.clearCache();
    hum?.clearCache();
    for (final parser in _objects.values) {
      parser?.clearCache();
    }
    super.onRemove();
  }
}
