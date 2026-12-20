import 'package:flame/components.dart';
import 'package:flutter/painting.dart';

/// NPC 实体渲染组件。
///
/// 对应原版传奇机制：服务端广播实体坐标，客户端按广播结果更新 NPC。
/// NPC 的权威坐标来自后台 Isolate；本组件不自行巡逻、不预测服务端位置。
class NpcComponent extends PositionComponent {
  NpcComponent({required Vector2 position})
      : super(position: position, size: Vector2.all(40));

  final Paint _paint = Paint()..color = const Color(0xFF00FF00);

  /// 将 Isolate 广播的基础数值坐标应用到 Flame 组件。
  void setTarget(double x, double y) {
    position = Vector2(x, y);
  }

  @override
  void render(Canvas canvas) {
    canvas.drawRect(
      Rect.fromLTWH(0, 0, size.x, size.y),
      _paint,
    );
  }
}
