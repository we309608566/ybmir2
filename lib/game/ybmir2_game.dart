import 'dart:io';

import 'package:flame/components.dart';
import 'package:flame/game.dart';
import 'package:flutter/painting.dart';

import '../core/map_parser.dart';
import '../core/wil_parser.dart';
import 'components/attack_button.dart';
import 'components/joystick_component.dart';
import 'game_config.dart';
import 'renderers/game_painter.dart';
import 'texture_cache.dart';
import 'world_data.dart';

/// FlameGame 提供组件树供摇杆/攻击按钮使用；实体仍是纯数据，不创建实体组件。
class YbMir2Game extends FlameGame<World> {
  YbMir2Game({
    required this.mapPath,
    required this.wilPath,
    required this.wixPath,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.maxDrawCommands = 4096,
    this.playerSpriteIndex = 0,
  });

  final String mapPath;
  final String wilPath;
  final String wixPath;
  final int tileWidth;
  final int tileHeight;
  final int maxDrawCommands;
  final int playerSpriteIndex;

  WorldData? worldData;
  TextureCache? textures;
  GamePainter? _painter;
  Mir2JoystickComponent? _joystick;
  AttackButton? _attackButton;
  _WorldCanvasComponent? _worldCanvas;

  double cameraX = 0;
  double cameraY = 0;
  double _viewportWidth = 0;
  double _viewportHeight = 0;
  Size _viewportSize = Size.zero;
  bool _loaded = false;

  @override
  Future<void> onLoad() async {
    await super.onLoad();

    // 地图与 WIL/WIX 只在加载阶段读取；WIL 像素转换由解析器后台 Isolate 执行。
    final map = await MapParser.fromFile(mapPath);
    final wil = await WilParser.fromFiles(
      wilFile: File(wilPath),
      wixFile: File(wixPath),
    );
    final textureCache = TextureCache(wil);
    final worldData = WorldData(map: map);

    // 初始玩家数据只在场景初始化时分配一次；资源编号后续由角色帧表替换。
    worldData.entities.add(
      EntityData(
        x: map.width / 2,
        y: map.height / 2,
        spriteIndex: playerSpriteIndex,
        hp: 100,
        maxHp: 100,
        isPlayer: true,
      ),
    );

    this.worldData = worldData;
    textures = textureCache;

    // 初始屏幕视锥纹理预加载，不在 paint/update 中进行异步操作。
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

    _worldCanvas = _WorldCanvasComponent(this);
    _joystick = Mir2JoystickComponent();
    _attackButton = AttackButton(onAttack: _triggerPlayerAttack);
    // 世界绘制器与 HUD 都挂在 viewport：负优先级先画地图，之后画摇杆和按钮。
    camera.viewport.add(_worldCanvas!);
    camera.viewport.add(_joystick!);
    camera.viewport.add(_attackButton!);
    _loaded = true;
  }

  /// 资源预加载仅允许在 onLoad 或场景切换/相机区域加载阶段调用。
  Future<void> preloadVisibleTextures() async {
    final currentWorld = worldData;
    final cache = textures;
    if (currentWorld == null || cache == null) return;

    final map = currentWorld.map;
    final halfTilesX = _viewportWidth > 0
        ? (_viewportWidth / (2 * tileWidth)).ceil() + 2
        : 16;
    final halfTilesY = _viewportHeight > 0
        ? (_viewportHeight / (2 * tileHeight)).ceil() + 3
        : 12;

    final minX = (cameraX - halfTilesX).floor().clamp(0, map.width - 1).toInt();
    final maxX = (cameraX + halfTilesX).ceil().clamp(0, map.width - 1).toInt();
    final minY = (cameraY - halfTilesY).floor().clamp(0, map.height - 1).toInt();
    final maxY = (cameraY + halfTilesY).ceil().clamp(0, map.height - 1).toInt();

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
    required.add(playerSpriteIndex);

    for (final index in required) {
      if (index >= 0) await cache.preload(index);
    }
  }

  @override
  void update(double dt) {
    // Flame 组件（摇杆、攻击按钮）先更新自身输入状态。
    super.update(dt);
    if (!_loaded) return;

    final currentWorld = worldData!;
    final entities = currentWorld.entities;
    var changed = false;
    final joystick = _joystick;
    final player = currentWorld.player;

    // 连续摇杆移动：八方向，摇杆推到边缘时速度乘二（跑步）。
    if (player != null && joystick != null && joystick.isDragged) {
      final direction = joystick.direction;
      if (direction != JoystickDirection.idle) {
        var dx = joystick.inputX;
        var dy = joystick.inputY;
        // 方向编号统一为 0上、1右上、2右、3右下、4下、5左下、6左、7左上。
        switch (direction) {
          case JoystickDirection.up: player.direction = 0; break;
          case JoystickDirection.upRight: player.direction = 1; break;
          case JoystickDirection.right: player.direction = 2; break;
          case JoystickDirection.downRight: player.direction = 3; break;
          case JoystickDirection.down: player.direction = 4; break;
          case JoystickDirection.downLeft: player.direction = 5; break;
          case JoystickDirection.left: player.direction = 6; break;
          case JoystickDirection.upLeft: player.direction = 7; break;
          case JoystickDirection.idle: break;
        }

        // 归一化对角线，防止斜向移动比直线更快。
        final lengthSquared = dx * dx + dy * dy;
        if (lengthSquared > 1) {
          final length = _sqrt(lengthSquared);
          dx /= length;
          dy /= length;
        }

        final runMultiplier = joystick.isRunning
            ? GameConfig.runSpeedMultiplier
            : GameConfig.walkSpeedMultiplier;
        final speed = GameConfig.movementSpeed * runMultiplier;
        player.x += dx * speed * dt;
        player.y += dy * speed * dt;
        if (player.action != GameAction.attack) {
          player.action = joystick.isRunning ? GameAction.run : GameAction.walk;
        }
        changed = true;
      }
    } else if (player != null && player.action != GameAction.attack) {
      if (player.action == GameAction.walk || player.action == GameAction.run) {
        player.action = GameAction.idle;
        changed = true;
      }
    }

    for (var i = 0; i < entities.length; i++) {
      final entity = entities[i];
      final oldX = entity.x;
      final oldY = entity.y;
      final oldFrame = entity.animationFrame;

      if (!entity.isPlayer) entity.updateMovement(dt);

      if (entity.action == GameAction.attack) {
        entity.actionElapsed += dt;
        entity.advanceAnimation(
          dt,
          GameConfig.attackFrameDuration,
          GameConfig.attackFrameCount,
        );
        if (entity.actionElapsed >=
            GameConfig.attackFrameDuration * GameConfig.attackFrameCount) {
          entity.action = GameAction.idle;
          entity.actionElapsed = 0;
          entity.animationFrame = 0;
        }
      } else {
        entity.advanceAnimation(dt, 0.12, 8);
      }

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
    // 世界绘制和 HUD 均由 Camera viewport 的组件优先级排序完成。
    super.render(canvas);
  }

  void _paintWorld(Canvas canvas) {
    if (_loaded && _viewportWidth > 0 && _viewportHeight > 0) {
      _painter?.paint(canvas, _viewportSize);
    }
  }

  @override
  void onGameResize(Vector2 size) {
    super.onGameResize(size);
    _viewportWidth = size.x;
    _viewportHeight = size.y;
    _viewportSize = Size(size.x, size.y);
  }

  /// 相机坐标单位为地图格；相机跨区后由场景控制器调用 preloadVisibleTextures。
  void setCamera(double x, double y) {
    if (cameraX == x && cameraY == y) return;
    cameraX = x;
    cameraY = y;
    final currentWorld = worldData;
    if (currentWorld != null) currentWorld.revision++;
    _painter?.updateCamera(x, y);
  }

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

  void _triggerPlayerAttack() {
    final player = worldData?.player;
    if (player == null) return;
    player.action = GameAction.attack;
    player.actionElapsed = 0;
    player.animationElapsed = 0;
    player.animationFrame = 0;
    worldData!.revision++;
  }

  /// 避免在高频 update 中创建临时 Vector2。
  double _sqrt(double value) {
    if (value <= 0) return 0;
    var estimate = value >= 1 ? value : 1;
    for (var i = 0; i < 8; i++) {
      estimate = (estimate + value / estimate) * 0.5;
    }
    return estimate;
  }

  @override
  void onRemove() {
    textures?.dispose();
    textures = null;
    _painter = null;
    _joystick = null;
    _attackButton = null;
    _worldCanvas = null;
    worldData = null;
    _loaded = false;
    super.onRemove();
  }
}


/// 只负责调用单一 GamePainter；作为 viewport 子组件，priority=-100 确保先于 HUD。
class _WorldCanvasComponent extends Component {
  _WorldCanvasComponent(this.owner) : super(priority: -100);

  final YbMir2Game owner;

  @override
  void render(Canvas canvas) {
    owner._paintWorld(canvas);
  }
}
