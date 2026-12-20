import 'package:flame/components.dart';
import 'package:flame/sprite.dart';
import 'package:flutter/painting.dart';

import '../texture_cache.dart';

/// 使用 Prguse.wil 原版摇杆底盘与摇杆钮的 Flame 输入组件。
/// 这里只处理拖动输入；不再用 CircleComponent/Paint 代码绘制虚拟摇杆。
class Mir2JoystickComponent extends JoystickComponent {
  Mir2JoystickComponent({
    required TextureCache textures,
    required int backgroundIndex,
    required int knobIndex,
  }) : super(
          size: 116,
          knobRadius: 39,
          background: _spriteComponent(textures, backgroundIndex, 116),
          knob: _spriteComponent(textures, knobIndex, 50),
          margin: const EdgeInsets.only(left: 26, bottom: 24),
          priority: 100,
        );

  static SpriteComponent _spriteComponent(
    TextureCache textures,
    int index,
    double extent,
  ) {
    final image = textures.imageAt(index);
    if (image == null) {
      return SpriteComponent(size: Vector2.all(extent));
    }
    return SpriteComponent(
      sprite: Sprite(image),
      size: Vector2.all(extent),
    );
  }

  /// Flame 的 delta 是摇杆当前位置相对中心的位移。
  double get inputX => delta.x / knobRadius;
  double get inputY => delta.y / knobRadius;

  bool get isRunning => isDragged && intensity >= 0.95;
}
