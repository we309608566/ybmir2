import 'dart:ui' as ui;

import 'package:flame/components.dart';

/// 玩家占位形象：直接使用 Hum.wil 解码出的真实站立帧，不绘制色块。
class PlayerComponent extends SpriteComponent {
  PlayerComponent({
    required ui.Image image,
    required Vector2 position,
  }) : super(
          sprite: Sprite(image),
          position: position,
          size: Vector2(image.width.toDouble(), image.height.toDouble()),
          anchor: Anchor.bottomCenter,
          priority: 1000,
        );

  Vector2 targetPosition = Vector2.zero();

  void setMoveTarget(Vector2 target) {
    targetPosition = target.clone();
  }

  void moveTowardTarget(double dt) {
    final factor = (dt * 5.0).clamp(0.0, 1.0).toDouble();
    position += (targetPosition - position) * factor;
  }
}
