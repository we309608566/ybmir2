import 'package:flame/components.dart';
import 'package:flutter/material.dart';

/// Flame 原生虚拟摇杆。使用相对位移实现八方向输入。
///
/// intensity 接近 1.0 表示摇杆推至边缘，游戏层据此切换跑步。
class Mir2JoystickComponent extends JoystickComponent {
  Mir2JoystickComponent()
      : super(
          size: 116,
          knobRadius: 39,
          background: CircleComponent(
            radius: 58,
            paint: Paint()
              ..color = const Color(0x995A1717)
              ..style = PaintingStyle.fill,
          ),
          knob: CircleComponent(
            radius: 25,
            paint: Paint()
              ..color = const Color(0xD9D4AF37)
              ..style = PaintingStyle.fill,
          ),
          margin: const EdgeInsets.only(left: 26, bottom: 24),
          priority: 100,
        );

  /// 八方向枚举来自 Flame；方向向量取自 relativeDelta，不创建 Vector2。
  double get inputX => delta.x / knobRadius;
  double get inputY => delta.y / knobRadius;

  bool get isRunning => isDragged && intensity >= 0.95;
}
