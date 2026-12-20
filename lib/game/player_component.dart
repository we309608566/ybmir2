import 'package:flame/components.dart';
import 'package:flutter/painting.dart';

/// 本地玩家渲染组件。
///
/// 对应原版传奇机制：玩家本地角色表现与客户端预测移动。
/// 本组件只保存渲染位置和目标位置，不把 Component 对象传入服务端 Isolate。
class PlayerComponent extends PositionComponent {
  PlayerComponent({required Vector2 position})
      : targetPosition = position.clone(),
        super(position: position, size: Vector2.all(40));

  /// 玩家点击地图后产生的目标坐标。
  Vector2 targetPosition;

  final Paint _paint = Paint()..color = const Color(0xFFD4AF37);

  /// 设置本地移动目标。实际平滑移动由 Flame Game.update(dt) 驱动。
  void setMoveTarget(Vector2 target) {
    targetPosition = target.clone();
  }

  /// 以 dt 为时间因子进行 lerp，帧率变化时仍保持近似一致的移动速度。
  void moveTowardTarget(double dt) {
    final factor = (dt * 8.0).clamp(0.0, 1.0);
    position += (targetPosition - position) * factor;
  }

  @override
  void render(Canvas canvas) {
    canvas.drawRect(
      Rect.fromLTWH(0, 0, size.x, size.y),
      _paint,
    );
  }
}
