import 'dart:ui' as ui;

import 'package:flame/components.dart';

import '../../core/texture_cache.dart';

/// 静态树/石头遮挡测试物件，Anchor.bottomCenter 固定在树根。
class TreeComponent extends SpriteComponent {
  TreeComponent({
    required ui.Image image,
    required String textureKey,
    required Vector2 rootPosition,
    required this.sourceIndex,
  })  : _textureKey = textureKey,
        super(
          sprite: Sprite(image),
          position: rootPosition,
          size: Vector2(image.width.toDouble(), image.height.toDouble()),
          anchor: Anchor.bottomCenter,
          priority: _depthPriority(rootPosition.y),
        ) {
    TextureCache.instance.pin(_textureKey);
  }

  final String _textureKey;
  final int sourceIndex;

  static int _depthPriority(double y) => -(y * 10).round();

  @override
  void onRemove() {
    TextureCache.instance.unpin(_textureKey);
    super.onRemove();
  }
}
