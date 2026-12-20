import 'package:flame/components.dart';
import 'package:flame/events.dart';
import 'package:flutter/material.dart';

/// 屏幕右下角圆形攻击按钮。点击只发出动作请求，不在组件内操作渲染对象。
class AttackButton extends PositionComponent with TapCallbacks {
  AttackButton({required this.onAttack})
      : super(
          size: Vector2.all(82),
          position: Vector2.zero(),
          anchor: Anchor.center,
          priority: 110,
        );

  final VoidCallback onAttack;

  static final Paint _outerPaint = Paint()
    ..color = const Color(0xCC5A1010)
    ..style = PaintingStyle.fill;

  static final Paint _rimPaint = Paint()
    ..color = const Color(0xFFE0B84C)
    ..style = PaintingStyle.stroke
    ..strokeWidth = 3;

  static final Paint _innerPaint = Paint()
    ..color = const Color(0xAA9B2525)
    ..style = PaintingStyle.fill;

  @override
  void onGameResize(Vector2 gameSize) {
    super.onGameResize(gameSize);
    // 复用 PositionComponent 自带位置向量，不创建新的 Vector2。
    position.setValues(gameSize.x - 66, gameSize.y - 68);
  }

  @override
  void render(Canvas canvas) {
    final centerX = size.x * 0.5;
    final centerY = size.y * 0.5;
    canvas.drawCircle(Offset(centerX, centerY), 39, _outerPaint);
    canvas.drawCircle(Offset(centerX, centerY), 39, _rimPaint);
    canvas.drawCircle(Offset(centerX, centerY), 30, _innerPaint);

    // 简洁剑形符号，不使用图片资源占位。
    canvas.drawLine(
      Offset(centerX - 12, centerY + 13),
      Offset(centerX + 13, centerY - 12),
      _rimPaint,
    );
    canvas.drawLine(
      Offset(centerX - 17, centerY + 7),
      Offset(centerX - 7, centerY + 17),
      _rimPaint,
    );
  }

  @override
  void onTapDown(TapDownEvent event) {
    onAttack();
  }
}
