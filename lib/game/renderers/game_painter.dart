import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../texture_cache.dart';
import '../world_data.dart';

/// 固定数组中的可复用绘制命令；只在 GamePainter 初始化时创建。
class _DrawCommand {
  int sortKey = 0;
  int imageIndex = -1;
  double worldX = 0;
  double worldY = 0;
  int px = 0;
  int py = 0;
}

/// 数据驱动的多层世界绘制器。
///
/// 地表/中层先绘制；实体和前景 Tile 合并进入固定容量数组，原地 Y-Sort。
/// paint() 不创建数组、List、实体或命令对象，也不触发纹理解码。
class GamePainter extends CustomPainter {
  GamePainter({
    required this.world,
    required this.textures,
    required this.cameraX,
    required this.cameraY,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.maxDrawCommands = 4096,
  }) : _commands = List<_DrawCommand>.generate(
          maxDrawCommands,
          (_) => _DrawCommand(),
          growable: false,
        );

  final WorldData world;
  final TextureCache textures;
  double cameraX;
  double cameraY;

  final int tileWidth;
  final int tileHeight;
  final int maxDrawCommands;

  final List<_DrawCommand> _commands;
  int _commandCount = 0;

  void updateCamera(double x, double y) {
    cameraX = x;
    cameraY = y;
  }

  @override
  void paint(Canvas canvas, Size size) {
    final map = world.map;

    // 相机使用格坐标，视口尺寸使用像素；只遍历屏幕可见格及边缘缓冲格。
    final halfW = size.width / 2;
    final halfH = size.height / 2;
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

    // 第一层：地表底图，只绘制视锥内的 back layer。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = map.getTile(x, y);
        _drawTileImage(canvas, tile.backImageIndex, x, y);
      }
    }

    // 第二层：中层地物。按地图层级绘制在角色下方。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = map.getTile(x, y);
        _drawTileImage(canvas, tile.midImageIndex, x, y);
      }
    }

    // 第三层：可见前景 Tile 与实体进入同一固定缓冲区。
    _commandCount = 0;
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final index = map.getTile(x, y).frontImageIndex;
        if (index == null) continue;
        final info = textures.infoAt(index);
        if (info == null || textures.imageAt(index) == null) continue;
        _appendCommand(
          sortKey: y * 1024 + 512,
          imageIndex: index,
          worldX: x * tileWidth.toDouble(),
          worldY: y * tileHeight.toDouble(),
          px: info.px,
          py: info.py,
        );
      }
    }

    final entities = world.entities;
    for (var i = 0; i < entities.length; i++) {
      final entity = entities[i];
      if (entity.x < left - 2 ||
          entity.x > right + 2 ||
          entity.y < top - 4 ||
          entity.y > bottom + 4) {
        continue;
      }

      final info = textures.infoAt(entity.spriteIndex);
      if (info == null || textures.imageAt(entity.spriteIndex) == null) {
        continue;
      }

      _appendCommand(
        sortKey: (entity.y * 1024).round() + entity.z,
        imageIndex: entity.spriteIndex,
        worldX: entity.x * tileWidth,
        worldY: entity.y * tileHeight,
        px: info.px,
        py: info.py,
      );
    }

    _sortCommandsInPlace();

    for (var i = 0; i < _commandCount; i++) {
      final command = _commands[i];
      final image = textures.imageAt(command.imageIndex);
      if (image == null) continue;

      // WIL HotX/HotY 即 px/py；实体脚底锚点和前景 Tile 都必须应用。
      final dx = command.worldX - command.px;
      final dy = command.worldY - command.py;
      canvas.save();
      canvas.translate(dx, dy);
      canvas.drawImage(image, Offset.zero, _imagePaint);
      canvas.restore();
    }

    canvas.restore();
  }

  static final Paint _imagePaint = Paint()
    ..filterQuality = FilterQuality.low
    ..isAntiAlias = false;

  void _drawTileImage(Canvas canvas, int? index, int x, int y) {
    if (index == null) return;
    final image = textures.imageAt(index);
    if (image == null) return;
    final info = textures.infoAt(index);
    if (info == null) return;

    final dx = x * tileWidth - info.px;
    final dy = y * tileHeight - info.py;
    canvas.save();
    canvas.translate(dx.toDouble(), dy.toDouble());
    canvas.drawImage(image, Offset.zero, _imagePaint);
    canvas.restore();
  }

  void _appendCommand({
    required int sortKey,
    required int imageIndex,
    required double worldX,
    required double worldY,
    required int px,
    required int py,
  }) {
    // 容量溢出时安全跳过新增命令，不扩容、不分配新数组。
    if (_commandCount >= _commands.length) return;
    final command = _commands[_commandCount++];
    command.sortKey = sortKey;
    command.imageIndex = imageIndex;
    command.worldX = worldX;
    command.worldY = worldY;
    command.px = px;
    command.py = py;
  }

  void _sortCommandsInPlace() {
    // 原地插入排序，避免 List.sort 的比较器闭包及临时集合。
    for (var i = 1; i < _commandCount; i++) {
      final current = _commands[i];
      final key = current.sortKey;
      var j = i - 1;
      while (j >= 0 && _commands[j].sortKey > key) {
        _commands[j + 1] = _commands[j];
        j--;
      }
      _commands[j + 1] = current;
    }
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
