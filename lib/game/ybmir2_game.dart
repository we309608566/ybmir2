import 'dart:ui' as ui;

import 'package:flame/game.dart';
import 'package:flame/components.dart';
import 'package:flutter/painting.dart';

import 'renderers/game_painter.dart';
import 'texture_cache.dart';
import 'world_data.dart';

/// Flame 只负责游戏循环；世界实体由纯数据驱动，统一交给 CustomPainter。
class Ybmir2Game extends Game {
  Ybmir2Game({
    required this.world,
    required this.textures,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.animationFrameDuration = 0.12,
    this.maxDrawCommands = 4096,
  });

  final WorldData world;
  final TextureCache textures;
  final int tileWidth;
  final int tileHeight;
  final double animationFrameDuration;
  final int maxDrawCommands;

  double cameraX = 0;
  double cameraY = 0;
  double _viewportWidth = 0;
  double _viewportHeight = 0;
  ui.Size _viewportSize = ui.Size.zero;
  bool _loaded = false;

  late final GamePainter _painter = GamePainter(
    world: world,
    textures: textures,
    cameraX: cameraX,
    cameraY: cameraY,
    tileWidth: tileWidth,
    tileHeight: tileHeight,
    maxDrawCommands: maxDrawCommands,
  );

  /// 地图和 WIL/WIX 文件在外部完成解析后注入，避免在 Game 内猜测资源路径。
  /// onLoad 负责预热当前地图视锥内用到的三层 Tile 纹理。
  @override
  Future<void> onLoad() async {
    final map = world.map;
    final minX = (cameraX - 16).floor().clamp(0, map.width - 1).toInt();
    final maxX = (cameraX + 16).ceil().clamp(0, map.width - 1).toInt();
    final minY = (cameraY - 12).floor().clamp(0, map.height - 1).toInt();
    final maxY = (cameraY + 12).ceil().clamp(0, map.height - 1).toInt();

    // 初始化阶段允许集合分配；异步解码由 WilParser 的后台 Isolate 执行。
    final required = <int>{};
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final tile = map.getTile(x, y);
        final back = tile.backImageIndex;
        final mid = tile.midImageIndex;
        final front = tile.frontImageIndex;
        if (back != null) required.add(back);
        if (mid != null) required.add(mid);
        if (front != null) required.add(front);
      }
    }
    for (final index in required) {
      await textures.preload(index);
    }
    _loaded = true;
  }

  /// 更新只修改既有实体字段，不在高频循环创建对象或集合。
  @override
  void update(double dt) {
    if (!_loaded) return;
    final entities = world.entities;
    for (var i = 0; i < entities.length; i++) {
      final entity = entities[i];
      entity.updateMovement(dt);
      entity.advanceAnimation(dt, animationFrameDuration, 8);
    }
  }

  /// Flame 的 Game.render 直接复用 painter；视口尺寸由 onGameResize 缓存。
  @override
  void render(ui.Canvas canvas) {
    if (!_loaded || _viewportWidth <= 0 || _viewportHeight <= 0) return;
    _painter.paint(canvas, _viewportSize);
  }

  @override
  void onGameResize(Vector2 size) {
    super.onGameResize(size);
    _viewportWidth = size.x;
    _viewportHeight = size.y;
    _viewportSize = ui.Size(size.x, size.y);
  }

  /// 相机跟随目标。由输入/控制层调用，不在 render 中创建对象。
  void setCamera(double x, double y) {
    cameraX = x;
    cameraY = y;
    if (_loaded) _painter.updateCamera(x, y);
  }

  @override
  void onRemove() {
    super.onRemove();
    // TextureCache 的生命周期由资源管理器持有，不在 Game 移除时擅自释放。
  }
}
