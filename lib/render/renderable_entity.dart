import 'dart:ui' as ui;

/// Stable render layer order. Ground is submitted first; UI is always last.
enum RenderLayer { ground, staticObject, actor, effect, ui }

/// One draw item. [texture] is expected to be a shared atlas image, not a
/// per-entity decoded copy of a WIL frame.
abstract interface class RenderableEntity {
  RenderLayer get renderLayer;
  ui.Image get texture;
  ui.Rect get sourceRect;
  ui.Offset get worldPosition;
  double get spriteHeight;
  double get ySortBase;
  int get renderOrderBias;
  ui.Offset get renderSize;
  ui.BlendMode get blendMode;
  double get rotation;
  ui.Offset get anchor;
  bool get isVisible;

  /// Defaults to the bottom edge of the sprite in world coordinates.
  /// Implementations may override for legacy anchor conventions.
}

/// Shared default implementation for the common Y-sort calculation.
mixin DefaultYSortBase implements RenderableEntity {
  @override
  double get ySortBase => worldPosition.dy + spriteHeight;
}
