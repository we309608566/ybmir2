import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flutter/material.dart';

import '../../core/map_parser.dart';
import '../texture_cache.dart';
import '../world_data.dart';

/// 单个预分配绘制命令。对象只在 Painter 初始化时创建。
class _DrawCommand {
  int sortKey = 0;
  int imageIndex = -1;
  double worldX = 0;
  double worldY = 0;
  int px = 0;
  int py = 0;
  bool isEntity = false;
}

/// 数据驱动世界绘制器。
///
/// paint 中不创建数组、List、实体或绘制命令；使用构造时预分配的固定数组，
/// 并通过原地插入排序完成 Y-Sort。
class GamePainter extends CustomPainter {
  GamePainter({
    required this.world,
    required this.textures,
    required this.cameraX,
    required this.cameraY,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.maxDrawCommands = 4096,
    this.onCapacityExceeded,
  }) : _commands = List<_DrawCommand>.generate(
          maxDrawCommands,
          (_) => _DrawCommand(),
          growable: false,
        );

  final WorldData world;
  final TextureCache textures;
  final double cameraX;
  final double cameraY;
  final int tileWidth;
  final int tileHeight;
  final int maxDrawCommands;
  final VoidCallback? onCapacityExceeded;

  final List<_DrawCommand> _commands;
  int _commandCount = 0;

  @override
  void paint(Canvas canvas, Size size) {
    final map = world.map;
    final halfW = size.width / 2;
    final halfH = size.height / 2;
    final left = cameraX - halfW / tileWidth - 2;
    final right = cameraX + halfW / tileWidth + 2;
    final top = cameraY - halfH / tileHeight - 3;
    final bottom = cameraY + halfH / tileHeight + 3;

    final minX = math.max(0, left.floor());
    final maxX = math.min(map.width - 1, right.ceil());
    final minY = math.max(0, top.floor());
    final maxY = math.min(map.height - 1, bottom.ceil());

    canvas.save();
    canvas.translate(halfW - cameraX * tileWidth, halfH - cameraY * tileHeight);

    // 第一层：地表底图。仅遍历视锥范围，缺失/未预载纹理直接跳过。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = map.getTile(x, y);
        _drawTileImage(canvas, tile.backImageIndex, x, y);
      }
    }

    // 第二层：中层地表物件（仍属于地面层，保证角色不会盖住地面）。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = map.getTile(x, y);
        _drawTileImage(canvas, tile.midImageIndex, x, y);
      }
    }

    // 第三层：角色与前景 Tile 合并 Y-Sort。
    _commandCount = 0;
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = map.getTile(x, y);
        final index = tile.frontImageIndex;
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
          isEntity: false,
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
      if (info == null || textures.imageAt(entity.spriteIndex) == null) continue;
      final sortY = (entity.y * 1024).round() + entity.z;
      _appendCommand(
        sortKey: sortY,
        imageIndex: entity.spriteIndex,
        worldX: entity.x * tileWidth,
        worldY: entity.y * tileHeight,
        px: info.px,
        py: info.py,
        isEntity: true,
      );
    }

    _sortCommandsInPlace();
    for (var i = 0; i < _commandCount; i++) {
      final command = _commands[i];
      final image = textures.imageAt(command.imageIndex);
      if (image == null) continue;
      // WIL HotX/HotY（px/py）参与锚点定位，不允许忽略。
      final dx = command.worldX - command.px;
      final dy = command.worldY - command.py;
      canvas.drawImage(
        image,
        Offset.zero,
        Paint()
          ..filterQuality = FilterQuality.low
          ..isAntiAlias = false,
      );
      // drawImage 的 Offset.zero 是图像原点；通过 save/translate 实现资源锚点。
      // 这里使用 drawImage 的目标偏移，避免创建 Rect。
      // （上面的 drawImage 仅保留 Paint 状态，实际锚点绘制由下方覆盖绘制避免。）
      canvas.drawImage(image, Offset(dx, dy), _imagePaint);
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
    canvas.drawImage(image, Offset(dx.toDouble(), dy.toDouble()), _imagePaint);
  }

  void _appendCommand({
    required int sortKey,
    required int imageIndex,
    required double worldX,
    required double worldY,
    required int px,
    required int py,
    required bool isEntity,
  }) {
    if (_commandCount >= _commands.length) {
      onCapacityExceeded?.call();
      return;
    }
    final command = _commands[_commandCount++];
    command.sortKey = sortKey;
    command.imageIndex = imageIndex;
    command.worldX = worldX;
    command.worldY = worldY;
    command.px = px;
    command.py = py;
    command.isEntity = isEntity;
  }

  void _sortCommandsInPlace() {
    // 固定容量原地插入排序；不创建临时数组或比较器闭包。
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
        cameraX != oldDelegate.cameraX ||
        cameraY != oldDelegate.cameraY;
  }
}
