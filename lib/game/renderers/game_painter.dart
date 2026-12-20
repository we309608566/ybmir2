import 'dart:math' as math;
import 'dart:typed_data';

import 'package:flutter/material.dart';

import '../texture_cache.dart';
import '../world_data.dart';

/// 数据驱动的单画布渲染器。
///
/// paint() 不创建 Rect、Offset、List、Path、Vector2 或绘制命令对象。
/// Flutter 的 Rect 是不可变值对象，无法安全地原地改写；这里使用
/// Canvas.translate + Canvas.drawImage(Offset.zero)，达到相同锚点定位且
/// 不需要每帧构造 dst Rect。
class GamePainter extends CustomPainter {
  GamePainter({
    required this.world,
    required this.textures,
    required this.cameraX,
    required this.cameraY,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.maxDrawCommands = 8192,
  })  : sortIndices = List<int>.filled(maxDrawCommands, 0, growable: false),
        _sortKeys = Int32List(maxDrawCommands),
        _imageIndices = Int32List(maxDrawCommands),
        _worldXs = Float64List(maxDrawCommands),
        _worldYs = Float64List(maxDrawCommands),
        _pxOffsets = Int16List(maxDrawCommands),
        _pyOffsets = Int16List(maxDrawCommands),
        _entityIndices = Int32List(maxDrawCommands);

  final WorldData world;
  final TextureCache textures;
  double cameraX;
  double cameraY;
  final int tileWidth;
  final int tileHeight;
  final int maxDrawCommands;

  /// 预分配的排序索引。排序时只移动整数索引，不移动实体或图像对象。
  final List<int> sortIndices;

  /// 以下 SoA 命令缓冲区在构造时一次分配，paint() 只覆盖已有槽位。
  final Int32List _sortKeys;
  final Int32List _imageIndices;
  final Float64List _worldXs;
  final Float64List _worldYs;
  final Int16List _pxOffsets;
  final Int16List _pyOffsets;
  final Int32List _entityIndices;
  int _commandCount = 0;

  final Path _slashPath = Path();

  static final Paint _imagePaint = Paint()
    ..filterQuality = FilterQuality.low
    ..isAntiAlias = false;

  static final Paint _slashPaint = Paint()
    ..color = const Color(0x99FFFFFF)
    ..style = PaintingStyle.fill
    ..isAntiAlias = false;

  void updateCamera(double x, double y) {
    cameraX = x;
    cameraY = y;
  }

  @override
  void paint(Canvas canvas, Size size) {
    final map = world.map;
    final halfW = size.width * 0.5;
    final halfH = size.height * 0.5;

    final left = cameraX - halfW / tileWidth - 2;
    final right = cameraX + halfW / tileWidth + 2;
    final top = cameraY - halfH / tileHeight - 3;
    final bottom = cameraY + halfH / tileHeight + 3;

    final minX = math.max(0, left.floor()).toInt();
    final maxX = math.min(map.width - 1, right.ceil()).toInt();
    final minY = math.max(0, top.floor()).toInt();
    final maxY = math.min(map.height - 1, bottom.ceil()).toInt();

    canvas.save();
    canvas.translate(
      halfW - cameraX * tileWidth,
      halfH - cameraY * tileHeight,
    );

    // Back 与 Mid 是地表层，先画，人物可以自然遮挡它们。
    _drawMapLayer(canvas, minX, maxX, minY, maxY, 0);
    _drawMapLayer(canvas, minX, maxX, minY, maxY, 1);

    // 收集可见 Front Tile。命令缓冲区与排序索引均已预分配。
    _commandCount = 0;
    for (var x = minX; x <= maxX; x++) {
      final columnStart = x * map.height;
      for (var y = minY; y <= maxY; y++) {
        final tileIndex = columnStart + y;
        final imageIndex = map.frontImageAt(tileIndex);
        if (imageIndex < 0) continue;

        final info = textures.infoAt(imageIndex);
        if (info == null || textures.imageAt(imageIndex) == null) continue;

        _appendCommand(
          sortKey: y * 1024 + 512,
          imageIndex: imageIndex,
          worldX: x * tileWidth,
          worldY: y * tileHeight,
          px: info.px,
          py: info.py,
          entityIndex: -1,
        );
      }
    }

    // 收集视口内实体索引；不创建实体副本，也不对实体列表排序。
    final entities = world.entities;
    for (var entityIndex = 0; entityIndex < entities.length; entityIndex++) {
      final entity = entities[entityIndex];
      if (entity.x < left - 2 ||
          entity.x > right + 2 ||
          entity.y < top - 4 ||
          entity.y > bottom + 4) {
        continue;
      }

      final imageIndex = entity.spriteIndex;
      final info = textures.infoAt(imageIndex);
      if (info == null || textures.imageAt(imageIndex) == null) continue;

      _appendCommand(
        sortKey: (entity.y * 1024).round() + entity.z,
        imageIndex: imageIndex,
        worldX: entity.x * tileWidth,
        worldY: entity.y * tileHeight,
        px: info.px,
        py: info.py,
        entityIndex: entityIndex,
      );
    }

    _sortIndicesInPlace();

    // 按排序后的命令索引绘制。px/py 是 WIL HotX/HotY 锚点偏移。
    for (var order = 0; order < _commandCount; order++) {
      final commandIndex = sortIndices[order];
      final image = textures.imageAt(_imageIndices[commandIndex]);
      if (image == null) continue;

      final dx = _worldXs[commandIndex] - _pxOffsets[commandIndex];
      final dy = _worldYs[commandIndex] - _pyOffsets[commandIndex];

      canvas.save();
      canvas.translate(dx, dy);
      canvas.drawImage(image, Offset.zero, _imagePaint);
      canvas.restore();

      final entityIndex = _entityIndices[commandIndex];
      if (entityIndex >= 0) {
        final entity = entities[entityIndex];
        if (entity.isPlayer &&
            entity.action == GameAction.attack &&
            (entity.animationFrame == 2 || entity.animationFrame == 3)) {
          _drawAssassinationSlash(canvas, dx, dy, entity.direction);
        }
      }
    }

    canvas.restore();
  }

  /// layer: 0=Back，1=Mid。直接按列优先 SoA 数组读取。
  void _drawMapLayer(
    Canvas canvas,
    int minX,
    int maxX,
    int minY,
    int maxY,
    int layer,
  ) {
    final map = world.map;
    for (var x = minX; x <= maxX; x++) {
      final columnStart = x * map.height;
      for (var y = minY; y <= maxY; y++) {
        final tileIndex = columnStart + y;
        final imageIndex =
            layer == 0 ? map.backImageAt(tileIndex) : map.midImageAt(tileIndex);
        if (imageIndex < 0) continue;

        final image = textures.imageAt(imageIndex);
        final info = textures.infoAt(imageIndex);
        if (image == null || info == null) continue;

        final dx = x * tileWidth - info.px;
        final dy = y * tileHeight - info.py;
        canvas.save();
        canvas.translate(dx.toDouble(), dy.toDouble());
        canvas.drawImage(image, Offset.zero, _imagePaint);
        canvas.restore();
      }
    }
  }

  void _appendCommand({
    required int sortKey,
    required int imageIndex,
    required double worldX,
    required double worldY,
    required int px,
    required int py,
    required int entityIndex,
  }) {
    if (_commandCount >= maxDrawCommands) return;

    final commandIndex = _commandCount;
    sortIndices[commandIndex] = commandIndex;
    _sortKeys[commandIndex] = sortKey;
    _imageIndices[commandIndex] = imageIndex;
    _worldXs[commandIndex] = worldX;
    _worldYs[commandIndex] = worldY;
    _pxOffsets[commandIndex] = px;
    _pyOffsets[commandIndex] = py;
    _entityIndices[commandIndex] = entityIndex;
    _commandCount++;
  }

  /// 对预分配索引数组原地插入排序；不分配 Comparator/临时 List。
  void _sortIndicesInPlace() {
    for (var i = 1; i < _commandCount; i++) {
      final currentIndex = sortIndices[i];
      final currentKey = _sortKeys[currentIndex];
      var j = i - 1;
      while (j >= 0 && _sortKeys[sortIndices[j]] > currentKey) {
        sortIndices[j + 1] = sortIndices[j];
        j--;
      }
      sortIndices[j + 1] = currentIndex;
    }
  }

  void _drawAssassinationSlash(
    Canvas canvas,
    double spriteLeft,
    double spriteTop,
    int direction,
  ) {
    final centerX = spriteLeft + 24;
    final centerY = spriteTop + 22;
    var dx = 0.0;
    var dy = -1.0;
    switch (direction & 7) {
      case 0:
        dx = 0;
        dy = -1;
        break;
      case 1:
        dx = 1;
        dy = -1;
        break;
      case 2:
        dx = 1;
        dy = 0;
        break;
      case 3:
        dx = 1;
        dy = 1;
        break;
      case 4:
        dx = 0;
        dy = 1;
        break;
      case 5:
        dx = -1;
        dy = 1;
        break;
      case 6:
        dx = -1;
        dy = 0;
        break;
      case 7:
        dx = -1;
        dy = -1;
        break;
    }

    final sideX = -dy * 7;
    final sideY = dx * 7;
    final startX = centerX + dx * 18;
    final startY = centerY + dy * 18;
    final endX = centerX + dx * 62;
    final endY = centerY + dy * 62;

    _slashPath
      ..reset()
      ..moveTo(startX + sideX, startY + sideY)
      ..lineTo(endX + sideX, endY + sideY)
      ..lineTo(endX - sideX, endY - sideY)
      ..lineTo(startX - sideX, startY - sideY)
      ..close();
    canvas.drawPath(_slashPath, _slashPaint);
  }

  @override
  bool shouldRepaint(covariant GamePainter oldDelegate) {
    return !identical(world, oldDelegate.world) ||
        !identical(textures, oldDelegate.textures) ||
        world.revision != oldDelegate.world.revision ||
        cameraX != oldDelegate.cameraX ||
        cameraY != oldDelegate.cameraY;
  }
}
