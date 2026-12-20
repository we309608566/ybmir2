import 'dart:io';

import 'package:flame/components.dart';
import 'package:flame/game.dart';
import 'package:flutter/painting.dart';

import '../core/script_engine.dart';
import '../core/vfs.dart';
import '../core/effect_player.dart';
import '../core/map_parser.dart';
import '../core/wil_parser.dart';
import 'components/attack_button.dart';
import 'components/joystick_component.dart';
import 'components/npc_component.dart';
import 'game_config.dart';
import 'renderers/game_painter.dart';
import 'texture_cache.dart';
import 'world_data.dart';

/// Flame 只负责 Game Loop 与输入组件。
/// 玩家/NPC/怪物均为 WorldData.entities 中的纯 EntityData，不挂载实体 Component。
class YbMir2Game extends FlameGame<World> {
  YbMir2Game({
    this.mapPath,
    this.wilPath,
    this.wixPath,
    this.resourceRoot,
    this.tileWidth = 48,
    this.tileHeight = 32,
    this.maxDrawCommands = 8192,
    this.playerSpriteIndex = 0,
    this.joystickBackgroundIndex = 3,
    this.joystickKnobIndex = 4,
    this.attackButtonIndex = 5,
    this.onNpcDialog,
  });

  final String? mapPath;
  final String? wilPath;
  final String? wixPath;
  final String? resourceRoot;
  final int tileWidth;
  final int tileHeight;
  final int maxDrawCommands;
  final int playerSpriteIndex;
  final int joystickBackgroundIndex;
  final int joystickKnobIndex;
  final int attackButtonIndex;
  final void Function(NpcDialogData dialog)? onNpcDialog;

  WorldData? worldData;
  TextureCache? textures;
  TextureCache? _tileTextures;
  TextureCache? _magicTextures;
  TextureCache? _uiTextures;
  EffectPlayer? _effectPlayer;
  GamePainter? _painter;
  Mir2JoystickComponent? _joystick;
  AttackButton? _attackButton;
  NpcComponent? _npcHotspot;
  ScriptEngine? scriptEngine;

  double _npcX = 0;
  double _npcY = 0;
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

    // 文件读取、解析、实体创建和资源解码只在加载阶段执行。
    late final String resolvedMapPath;
    late final File humWil;
    late final File humWix;
    late final File tilesWil;
    late final File tilesWix;
    late final File magicWil;
    late final File magicWix;
    late final File uiWil;
    late final File uiWix;

    if (resourceRoot != null) {
      final vfs = await Mir2Vfs.initialize(rootPath: resourceRoot!);
      resolvedMapPath = (await vfs.map('0.map')).path;
      final hum = await vfs.wilPair('Hum');
      final tiles = await vfs.wilPair('Tiles');
      final magic = await vfs.wilPair('Magic');
      humWil = hum.wil;
      humWix = hum.wix;
      tilesWil = tiles.wil;
      tilesWix = tiles.wix;
      magicWil = magic.wil;
      magicWix = magic.wix;
      final ui = await vfs.wilPair('Prguse');
      uiWil = ui.wil;
      uiWix = ui.wix;
    } else {
      if (mapPath == null || wilPath == null || wixPath == null) {
        throw StateError('必须提供 resourceRoot，或同时提供 MAP/WIL/WIX 路径');
      }
      resolvedMapPath = mapPath!;
      humWil = File(wilPath!);
      humWix = File(wixPath!);
      tilesWil = humWil;
      tilesWix = humWix;
      magicWil = humWil;
      magicWix = humWix;
      uiWil = humWil;
      uiWix = humWix;
    }

    final map = await MapParser.fromFile(resolvedMapPath);
    final humParser = await WilParser.fromFiles(wilFile: humWil, wixFile: humWix);
    final tilesParser = identical(tilesWil, humWil)
        ? humParser
        : await WilParser.fromFiles(wilFile: tilesWil, wixFile: tilesWix);
    final magicParser = identical(magicWil, humWil)
        ? humParser
        : await WilParser.fromFiles(wilFile: magicWil, wixFile: magicWix);
    final uiParser = identical(uiWil, humWil)
        ? humParser
        : await WilParser.fromFiles(wilFile: uiWil, wixFile: uiWix);
    final textureCache = TextureCache(humParser);
    final tileCache = TextureCache(tilesParser);
    final magicCache = TextureCache(magicParser);
    final uiCache = TextureCache(uiParser);
    final effects = EffectPlayer(textures: magicCache);
    final currentWorld = WorldData(map: map);

    cameraX = map.width / 2;
    cameraY = map.height / 2;

    // 初始实体只在场景初始化阶段创建；帧循环只修改其字段。
    currentWorld.entities.add(
      EntityData(
        x: cameraX,
        y: cameraY,
        spriteIndex: playerSpriteIndex,
        hp: 100,
        maxHp: 100,
        isPlayer: true,
      ),
    );

    // NPC 001 的 spriteIndex=200 仍是临时资源映射，需按实际 Hum.wil 核验。
    _npcX = cameraX + 3;
    _npcY = cameraY;
    currentWorld.entities.add(
      EntityData(
        x: _npcX,
        y: _npcY,
        spriteIndex: 200,
        hp: 1,
        maxHp: 1,
        isNpc: true,
        npcId: 1,
      ),
    );

    worldData = currentWorld;
    textures = textureCache;
    _tileTextures = tileCache;
    _magicTextures = magicCache;
    _uiTextures = uiCache;
    _effectPlayer = effects;
    await effects.preload();
    for (final index in <int>[joystickBackgroundIndex, joystickKnobIndex, attackButtonIndex]) {
      if (uiCache.infoAt(index) != null) await uiCache.preload(index);
    }

    final engine = ScriptEngine();
    await engine.initialize();
    await engine.executeFile('assets/scripts/npc_001.lua');
    scriptEngine = engine;

    await preloadVisibleTextures();

    _painter = GamePainter(
      world: currentWorld,
      textures: textureCache,
      tileTextures: tileCache,
      effects: effects,
      cameraX: cameraX,
      cameraY: cameraY,
      tileWidth: tileWidth,
      tileHeight: tileHeight,
      maxDrawCommands: maxDrawCommands,
    );

    _worldCanvas = _WorldCanvasComponent(this);
    _joystick = Mir2JoystickComponent(
      textures: uiCache,
      backgroundIndex: joystickBackgroundIndex,
      knobIndex: joystickKnobIndex,
    );
    _attackButton = AttackButton(
      textures: uiCache,
      spriteIndex: attackButtonIndex,
      onAttack: _triggerPlayerAttack,
    );
    _npcHotspot = NpcComponent(npcId: 1, onInteract: _talkToNpc);

    camera.viewport.add(_worldCanvas!);
    camera.viewport.add(_joystick!);
    camera.viewport.add(_attackButton!);
    camera.viewport.add(_npcHotspot!);

    _loaded = true;
    _updateNpcHotspot();
  }

  /// 仅在加载/切换场景/相机区域变化时调用，不进入帧循环。
  /// 所有 Set、Future 与资源解码分配都限制在此异步加载路径。
  Future<void> preloadVisibleTextures() async {
    final currentWorld = worldData;
    final cache = textures;
    final tileCache = _tileTextures ?? cache;
    if (currentWorld == null || cache == null || tileCache == null) return;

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

    final requiredTiles = <int>{};
    for (var x = minX; x <= maxX; x++) {
      for (var y = minY; y <= maxY; y++) {
        final back = map.getBackImage(x, y);
        final mid = map.getMidImage(x, y);
        final front = map.getFrontImage(x, y);
        if (back != null) requiredTiles.add(back);
        if (mid != null) requiredTiles.add(mid);
        if (front != null) requiredTiles.add(front);
      }
    }
    for (final index in requiredTiles) {
      if (tileCache.infoAt(index) != null) await tileCache.preload(index);
    }

    final requiredHum = <int>{playerSpriteIndex, 200};
    for (final index in requiredHum) {
      if (index >= 0 && cache.infoAt(index) != null) {
        await cache.preload(index);
      }
    }
  }

  @override
  void update(double dt) {
    // Flame 输入组件先更新；本方法内不创建实体、集合、Vector2 或临时对象。
    super.update(dt);
    if (!_loaded) return;
    _effectPlayer?.update(dt);

    final currentWorld = worldData!;
    final entities = currentWorld.entities;
    final joystick = _joystick;
    final player = currentWorld.player;
    var changed = false;

    if (player != null && joystick != null && joystick.isDragged) {
      final direction = joystick.direction;
      if (direction != JoystickDirection.idle) {
        var dx = joystick.inputX;
        var dy = joystick.inputY;

        switch (direction) {
          case JoystickDirection.up:
            player.direction = 0;
            break;
          case JoystickDirection.upRight:
            player.direction = 1;
            break;
          case JoystickDirection.right:
            player.direction = 2;
            break;
          case JoystickDirection.downRight:
            player.direction = 3;
            break;
          case JoystickDirection.down:
            player.direction = 4;
            break;
          case JoystickDirection.downLeft:
            player.direction = 5;
            break;
          case JoystickDirection.left:
            player.direction = 6;
            break;
          case JoystickDirection.upLeft:
            player.direction = 7;
            break;
          case JoystickDirection.idle:
            break;
        }

        // 八方向归一化，避免对角线速度更快。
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
          player.action =
              joystick.isRunning ? GameAction.run : GameAction.walk;
        }
        changed = true;
      }
    } else if (player != null && player.action != GameAction.attack) {
      if (player.action == GameAction.walk || player.action == GameAction.run) {
        player.action = GameAction.idle;
        changed = true;
      }
    }

    // 百人场景下仍逐个修改现有 EntityData，不生成新的状态对象。
    for (var i = 0; i < entities.length; i++) {
      final entity = entities[i];
      final oldX = entity.x;
      final oldY = entity.y;
      final oldFrame = entity.animationFrame;
      final oldAction = entity.action;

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
          entity.animationFrame != oldFrame ||
          entity.action != oldAction) {
        changed = true;
      }
    }

    if (changed) currentWorld.revision++;
  }

  @override
  void render(Canvas canvas) {
    // 世界由 viewport 中唯一的 _WorldCanvasComponent 调用 GamePainter 绘制。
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
    _updateNpcHotspot();
  }

  void setCamera(double x, double y) {
    if (cameraX == x && cameraY == y) return;
    cameraX = x;
    cameraY = y;
    final currentWorld = worldData;
    if (currentWorld != null) currentWorld.revision++;
    _painter?.updateCamera(x, y);
    _updateNpcHotspot();
  }

  void addEntity(EntityData entity) {
    final currentWorld = worldData;
    if (currentWorld == null) return;
    currentWorld.entities.add(entity);
    currentWorld.revision++;
  }

  void removeEntity(EntityData entity) {
    final currentWorld = worldData;
    if (currentWorld == null) return;
    currentWorld.entities.remove(entity);
    currentWorld.revision++;
  }

  Future<void> _talkToNpc(int npcId) async {
    final engine = scriptEngine;
    if (engine == null) return;
    try {
      final result = await engine.callFunction('onTalk', <dynamic>[npcId]);
      onNpcDialog?.call(NpcDialogData.fromLua(npcId, result));
    } catch (error) {
      onNpcDialog?.call(
        NpcDialogData(
          npcId: npcId,
          text: 'NPC 脚本执行失败：$error',
          options: const <NpcDialogOption>[],
        ),
      );
    }
  }

  void _updateNpcHotspot() {
    final hotspot = _npcHotspot;
    if (hotspot == null || _viewportWidth <= 0 || _viewportHeight <= 0) return;
    final screenX = _viewportWidth * 0.5 + (_npcX - cameraX) * tileWidth;
    final screenY = _viewportHeight * 0.5 + (_npcY - cameraY) * tileHeight - 32;
    hotspot.setScreenPosition(screenX, screenY);
  }

  void _triggerPlayerAttack() {
    final player = worldData?.player;
    if (player == null) return;
    player.action = GameAction.attack;
    player.actionElapsed = 0;
    player.animationElapsed = 0;
    player.animationFrame = 0;
    _effectPlayer?.playAssassination(
      playerX: player.x,
      playerY: player.y,
      direction: player.direction,
    );
    worldData!.revision++;
  }

  /// 无临时 Vector2 的平方根近似，仅用于摇杆向量归一化。
  double _sqrt(double value) {
    if (value <= 0) return 0;
    var estimate = value >= 1 ? value : 1.0;
    for (var i = 0; i < 8; i++) {
      estimate = (estimate + value / estimate) * 0.5;
    }
    return estimate;
  }

  @override
  void onRemove() {
    textures?.dispose();
    if (!identical(_tileTextures, textures)) _tileTextures?.dispose();
    if (!identical(_magicTextures, textures) && !identical(_magicTextures, _tileTextures)) _magicTextures?.dispose();
    if (!identical(_uiTextures, textures) && !identical(_uiTextures, _tileTextures) && !identical(_uiTextures, _magicTextures)) _uiTextures?.dispose();
    textures = null;
    _tileTextures = null;
    _magicTextures = null;
    _uiTextures = null;
    _effectPlayer = null;
    _painter = null;
    _joystick = null;
    _attackButton = null;
    _npcHotspot = null;
    scriptEngine?.dispose();
    scriptEngine = null;
    _worldCanvas = null;
    worldData = null;
    _loaded = false;
    super.onRemove();
  }
}

/// 仅负责调用单一 GamePainter；不承载任何游戏实体数据。
class _WorldCanvasComponent extends Component {
  _WorldCanvasComponent(this.owner) : super(priority: -100);

  final YbMir2Game owner;

  @override
  void render(Canvas canvas) {
    owner._paintWorld(canvas);
  }
}
