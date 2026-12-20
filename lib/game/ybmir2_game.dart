import 'dart:ui';

import 'package:flame/components.dart';
import 'package:flame/game.dart';

import 'grid_background.dart';
import 'npc_component.dart';
import 'player_component.dart';

/// ybmir2 Phase 0.2 Flame 游戏主类。
///
/// 对应原版传奇机制：客户端地图场景、玩家本地表现和服务端实体广播。
/// Game/World/PositionComponent 全部只运行在 Flutter 主 Isolate。
/// 后台 Isolate 只发送 NPC 坐标数值，由 GamePage 调用 updateNpcPosition。
class YbMir2Game extends FlameGame {
  GridBackground? _gridBackground;
  PlayerComponent? playerComponent;
  NpcComponent? npcComponent;

  @override
  Color backgroundColor() => const Color(0xFF1A0B0B);

  @override
  Future<void> onLoad() async {
    await super.onLoad();

    // 默认相机中心锚点会让地图坐标原点落在屏幕中央。
    // 本阶段以左上角为逻辑坐标原点，点击坐标才能直接映射到组件坐标。
    camera.viewfinder.anchor = Anchor.topLeft;
    camera.viewfinder.position = Vector2.zero();

    _gridBackground = GridBackground();
    playerComponent = PlayerComponent(position: Vector2(80, 100));
    npcComponent = NpcComponent(position: Vector2(100, 200));

    // World 管理地图背景、玩家与 NPC；背景 priority 最低，实体绘制在上层。
    world.addAll(<Component>[
      _gridBackground!,
      playerComponent!,
      npcComponent!,
    ]);

    _gridBackground!.size = size.clone();
  }

  @override
  void onGameResize(Vector2 canvasSize) {
    super.onGameResize(canvasSize);
    _gridBackground?.size = canvasSize.clone();
  }

  /// Flame 每帧调用 update。玩家移动在主 Isolate 中进行 lerp。
  @override
  void update(double dt) {
    super.update(dt);
    playerComponent?.moveTowardTarget(dt);
  }

  /// GamePage 收到 Isolate 的 NPC_POS 消息后调用此方法。
  ///
  /// 这一步是服务端实体广播到客户端实体渲染的主线程桥接点。
  void updateNpcPosition(double x, double y) {
    npcComponent?.setTarget(x, y);
  }

  /// 将屏幕点击点转换为 40x40 玩家方块的左上角目标位置。
  void movePlayerTo(Vector2 screenPoint) {
    final player = playerComponent;
    if (player == null) return;

    final maxX = (size.x - player.size.x).clamp(0.0, double.infinity);
    final maxY = (size.y - player.size.y).clamp(0.0, double.infinity);
    final x = (screenPoint.x - player.size.x / 2).clamp(0.0, maxX);
    final y = (screenPoint.y - player.size.y / 2).clamp(0.0, maxY);

    player.setMoveTarget(Vector2(x.toDouble(), y.toDouble()));
  }
}
