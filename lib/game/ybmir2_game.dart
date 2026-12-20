import 'dart:io';

import 'package:flame/components.dart';
import 'package:flame/game.dart';
import 'package:flutter/painting.dart';

import '../core/map_parser.dart';
import '../core/wil_parser.dart';
import 'renderers/game_painter.dart';
import 'texture_cache.dart';
import 'world_data.dart';

/// Flame 只承担 Game 生命周期与输入接入；不创建实体 Component。
class YbMir2Game extends Game {
  YbMir2Game({
    required this.mapPath,
    required this.wilPath,
    required this.wixPath,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.animationFrameDuration = 0.12,
    this.animationFrameCount = 8,
    this.maxDrawCommands = 4096,
  });

  final String mapPath;
  final String wilPath;
  final String wixPath;
  final int tileWidth;
  final int tileHeight;
  final double animationFrameDuration;
  final int animationFrameCount;
  final int maxDrawCommands;

  WorldData? world;
  TextureCache? textures;
  GamePainter? _painter;

  double cameraX = 0;
  double cameraY = 0;
  double _viewportWidth = 0;
  double _viewportHeight = 0;
  Size _viewportSize = Size.zero;
  bool _loaded = false;

  @override
  Future<void> onLoad() async {
    // 地图和 WIL/WIX 文件读取、解析只在加载阶段执行。
    final map = await MapParser.fromFile(mapPath);
    final wil = await WilParser.fromFiles(
      wilFile: File(wilPath),
      wixFile: File(wixPath),
    );
    final textureCache = TextureCache(wil);
    final worldData = WorldData(map: map);

    world = worldData;
    textures = textureCache;

    // 预热初始视口及边缘缓冲区所需纹理；解码由 WilParser 后台 Isolate 完成。
    await preloadVisibleTextures();

    _painter = GamePainter(
      world: worldData,
      textures: textureCache,
      cameraX: cameraX,
      cameraY: cameraY,
      tileWidth: tileWidth,
      tileHeight: tileHeight,
      maxDrawCommands: maxDrawCommands,
    );
    _loaded = true;
  }

  /// 在加载阶段或相机切换到新区域后显式调用，不得从 paint/update 调用。
  Future<void> preloadVisibleTextures() async {
    final currentWorld = world;
    final cache = textures;
    if (currentWorld == null || cache == null) return;

    final map = currentWorld.map;
    final halfTilesX = _viewportWidth > 0
        ? (_viewportWidth / (2 * tileWidth)).ceil() + 2
        : 16;
    final halfTilesY = _viewportHeight > 0
        ? (_viewportHeight / (2 * tileHeight)).ceil() + 3
        : 12;

    final minX = (cameraX - halfTilesX)
        .floor()
        .clamp(0, map.width - 1)
        .toInt();
    final maxX = (cameraX + halfTilesX)
        .ceil()
        .clamp(0, map.width - 1)
        .toInt();
    final minY = (cameraY - halfTilesY)
        .floor()
        .clamp(0, map.height - 1)
        .toInt();
    final maxY = (cameraY + halfTilesY)
        .ceil()
        .clamp(0, map.height - 1)
        .toInt();

    // Set 仅在预加载阶段创建；避免同一视口重复解码同一纹理。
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
      await cache.preload(index);
    }
  }

  /// 高频更新只修改既有实体字段；禁止创建对象、集合或 Vector2。
  @override
  void update(double dt) {
    if (!_loaded) return;
    final currentWorld = world!;
    final entities = currentWorld.entities;
    var changed = false;

    for (var i = 0; i < entities.length; i++) {
      final entity = entities[i];
      final oldX = entity.x;
      final oldY = entity.y;
      final oldFrame = entity.animationFrame;

      entity.updateMovement(dt);
      entity.advanceAnimation(
        dt,
        animationFrameDuration,
        animationFrameCount,
      );

      if (entity.x != oldX ||
          entity.y != oldY ||
          entity.animationFrame != oldFrame) {
        changed = true;
      }
    }

    if (changed) currentWorld.revision++;
  }

  @override
  void render(Canvas canvas) {
    if (!_loaded || _viewportWidth <= 0 || _viewportHeight <= 0) return;
    _painter!.paint(canvas, _viewportSize);
  }

  @override
  void onGameResize(Vector2 size) {
    super.onGameResize(size);
    _viewportWidth = size.x;
    _viewportHeight = size.y;
    _viewportSize = Size(size.x, size.y);
  }

  /// 相机坐标以地图格为单位。移动到新区域后由相机控制器调用预加载。
  void setCamera(double x, double y) {
    if (cameraX == x && cameraY == y) return;
    cameraX = x;
    cameraY = y;
    final currentWorld = world;
    if (currentWorld != null) currentWorld.revision++;
    _painter?.updateCamera(x, y);
  }

  /// 由输入/网络层调用；实体对象在帧循环外创建。
  void addEntity(EntityData entity) {
    final currentWorld = world;
    if (currentWorld == null) return;
    currentWorld.entities.add(entity);
    currentWorld.revision++;
  }

  void removeEntity(EntityData entity) {
    final currentWorld = world;
    if (currentWorld == null) return;
    currentWorld.entities.remove(entity);
    currentWorld.revision++;
  }

  @override
  void onRemove() {
    textures?.dispose();
    textures = null;
    _painter = null;
    world = null;
    _loaded = false;
    super.onRemove();
  }
}
