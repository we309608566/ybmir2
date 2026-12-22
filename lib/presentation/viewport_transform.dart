import 'dart:math' as math;
import 'dart:ui';

/// Uniform contain transform between the fixed 800x600 game coordinate
/// system and the actual device viewport, including letterbox origin.
class ViewportTransform {
  const ViewportTransform._({
    required this.baseSize,
    required this.viewportSize,
    required this.scale,
    required this.offset,
  });

  factory ViewportTransform.contain({
    required Size baseSize,
    required Size viewportSize,
  }) {
    if (baseSize.width <= 0 ||
        baseSize.height <= 0 ||
        viewportSize.width <= 0 ||
        viewportSize.height <= 0 ||
        !baseSize.width.isFinite ||
        !baseSize.height.isFinite ||
        !viewportSize.width.isFinite ||
        !viewportSize.height.isFinite) {
      throw ArgumentError('Viewport and base dimensions must be finite and positive');
    }
    final scale = math.min(
      viewportSize.width / baseSize.width,
      viewportSize.height / baseSize.height,
    );
    final renderedWidth = baseSize.width * scale;
    final renderedHeight = baseSize.height * scale;
    return ViewportTransform._(
      baseSize: baseSize,
      viewportSize: viewportSize,
      scale: scale,
      offset: Offset(
        (viewportSize.width - renderedWidth) / 2,
        (viewportSize.height - renderedHeight) / 2,
      ),
    );
  }

  final Size baseSize;
  final Size viewportSize;
  final double scale;
  final Offset offset;

  Offset baseToRender(Offset point) => Offset(
        offset.dx + point.dx * scale,
        offset.dy + point.dy * scale,
      );

  Offset renderToBase(Offset point) => Offset(
        (point.dx - offset.dx) / scale,
        (point.dy - offset.dy) / scale,
      );

  Rect baseRectToRender(Rect rect) {
    final topLeft = baseToRender(rect.topLeft);
    return Rect.fromLTWH(
      topLeft.dx,
      topLeft.dy,
      rect.width * scale,
      rect.height * scale,
    );
  }

  Size baseSizeToRender(Size size) =>
      Size(size.width * scale, size.height * scale);
}
