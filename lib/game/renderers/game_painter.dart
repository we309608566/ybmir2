import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../texture_cache.dart';
import '../world_data.dart';

/// 固定数组中的可复用绘制命令；仅在 GamePainter 初始化时创建。
class _DrawCommand {
  int sortKey = 0;
  int imageIndex = -1;
  double worldX = 0;
  double worldY = 0;
  int px = 0;
  int py = 0;
  EntityData? entity;
}

/// 数据驱动多层画布。
///
/// 关键性能约束：
/// 1. 固定容量命令数组在构造时一次性分配，paint() 只覆盖槽位，不扩容。
/// 2. Y-Sort 在原数组上插入排序，不创建临时 List、Comparator 或排序结果。
/// 3. 地表/中层先画；实体和前景 Tile 按 y*1024+z 混排，保持树木遮挡关系。
/// 4. 所有图像都从 TextureCache 同步读取，paint() 不解码、不创建 Future。
/// 5. WIL px/py 是图像锚点偏移，必须从世界锚点坐标中扣除。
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

  // 刺杀剑气 Path 与 Paint 在构造/静态初始化阶段创建，paint() 内反复复用。
  final Path _slashPath = Path();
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
    final halfW = size.width / 2;
    final halfH = size.height / 2;

    // 相机坐标为地图格；根据屏幕像素尺寸换算视锥，只遍历可见 Tile。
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

    // 第一层：地表 Back。不可见区域不读取、不绘制。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        _drawTileImage(canvas, map.getTile(x, y).backImageIndex, x, y);
      }
    }

    // 第二层：中层 Mid，先于人物绘制，保证人物可以走到物件前后。
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        _drawTileImage(canvas, map.getTile(x, y).midImageIndex, x, y);
      }
    }

    // 第三层：将可见前景 Tile 写入固定命令数组。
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
          entity: null,
        );
      }
    }

    // 实体脚底坐标转换为世界像素；实体与前景 Tile 使用同一排序键体系。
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
        entity: entity,
      );
    }

    // y*1024+z 原地排序：相同深度用 z 决定前后关系。
    _sortCommandsInPlace();

    for (var i = 0; i < _commandCount; i++) {
      final command = _commands[i];
      final image = textures.imageAt(command.imageIndex);
      if (image == null) continue;

      // WIL px/py 锚点：图片左上角 = 脚底世界坐标 - 原始资源偏移。
      final dx = command.worldX - command.px;
      final dy = command.worldY - command.py;
      canvas.save();
      canvas.translate(dx, dy);
      canvas.drawImage(image, Offset.zero, _imagePaint);
      canvas.restore();

      final entity = command.entity;
      if (entity != null &&
          entity.isPlayer &&
          entity.action == GameAction.attack &&
          (entity.animationFrame == 2 || entity.animationFrame == 3)) {
        _drawAssassinationSlash(
          canvas,
          dx,
          dy,
          entity.direction,
        );
      }
    }

    canvas.restore();
  }

  static final Paint _imagePaint = Paint()
    ..filterQuality = FilterQuality.low
    ..isAntiAlias = false;

  void _drawTileImage(Canvas canvas, int? index, int x, int y) {
    if (index == null) return;
    final image = textures.imageAt(index);
    final info = textures.infoAt(index);
    if (image == null || info == null) return;

    // 地图 Tile 锚点使用格坐标*48/32，同样扣除 WIL px/py。
    final dx = x * tileWidth - info.px;
    final dy = y * tileHeight - info.py;
    canvas.save();
    canvas.translate(dx.toDouble(), dy.toDouble());
    canvas.drawImage(image, Offset.zero, _imagePaint);
    canvas.restore();
  }

  void _drawAssassinationSlash(
    Canvas canvas,
    double spriteLeft,
    double spriteTop,
    int direction,
  ) {
    // 复用 Path，按八方向在角色前方构造细长剑气，不创建矩形/路径对象。
    final centerX = spriteLeft + 24;
    final centerY = spriteTop + 22;
    var dx = 0.0;
    var dy = -1.0;
    switch (direction & 7) {
      case 0: dx = 0; dy = -1; break;
      case 1: dx = 1; dy = -1; break;
      case 2: dx = 1; dy = 0; break;
      case 3: dx = 1; dy = 1; break;
      case 4: dx = 0; dy = 1; break;
      case 5: dx = -1; dy = 1; break;
      case 6: dx = -1; dy = 0; break;
      case 7: dx = -1; dy = -1; break;
    }

    // 方向向量的垂线作为剑气宽度方向。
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

  void _appendCommand({
    required int sortKey,
    required int imageIndex,
    required double worldX,
    required double worldY,
    required int px,
    required int py,
    required EntityData? entity,
  }) {
    // 固定容量满时丢弃新命令，绝不扩容或创建替代数组。
    if (_commandCount >= _commands.length) return;
    final command = _commands[_commandCount++];
    command.sortKey = sortKey;
    command.imageIndex = imageIndex;
    command.worldX = worldX;
    command.worldY = worldY;
    command.px = px;
    command.py = py;
    command.entity = entity;
  }

  void _sortCommandsInPlace() {
    // 原地插入排序；不使用 List.sort，避免排序闭包与临时集合。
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
