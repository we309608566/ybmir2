import 'package:flame/components.dart';
import 'package:flame/events.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/painting.dart';

import '../texture_cache.dart';

/// 攻击热区只显示 Prguse.wil 中的原版按钮图像，不绘制圆环或剑形占位图。
class AttackButton extends PositionComponent with TapCallbacks {
  AttackButton({
    required this.textures,
    required this.spriteIndex,
    required this.onAttack,
  }) : super(
          size: Vector2.all(82),
          position: Vector2.zero(),
          anchor: Anchor.center,
          priority: 110,
        );

  final TextureCache textures;
  final int spriteIndex;
  final VoidCallback onAttack;

  static final Paint _paint = Paint()..filterQuality = FilterQuality.low;

  @override
  void onGameResize(Vector2 gameSize) {
    super.onGameResize(gameSize);
    position.setValues(gameSize.x - 66, gameSize.y - 68);
  }

  @override
  void render(Canvas canvas) {
    final image = textures.imageAt(spriteIndex);
    if (image == null) return;
    canvas.drawImageRect(
      image,
      Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
      Rect.fromLTWH(0, 0, size.x, size.y),
      _paint,
    );
  }

  @override
  void onTapDown(TapDownEvent event) {
    onAttack();
  }
}
