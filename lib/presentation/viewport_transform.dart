import 'dart:math' as math;
import 'dart:ui';

import 'package:flutter/painting.dart';

/// One transform for every login-scene element. The safe-area inset is
/// represented in the transform origin; callers must not add a second offset.
class ViewportTransform {
  const ViewportTransform._({
    required this.baseSize,
    required this.viewportSize,
    required this.safeAreaInsets,
    required this.contentViewportSize,
    required this.scale,
    required this.offset,
  });

  factory ViewportTransform.contain({
    required Size baseSize,
    required Size viewportSize,
    EdgeInsets safeAreaInsets = EdgeInsets.zero,
  }) {
    final insetValues = <double>[
      safeAreaInsets.left,
      safeAreaInsets.top,
      safeAreaInsets.right,
      safeAreaInsets.bottom,
    ];
    if (baseSize.width <= 0 ||
        baseSize.height <= 0 ||
        viewportSize.width <= 0 ||
        viewportSize.height <= 0 ||
        !baseSize.width.isFinite ||
        !baseSize.height.isFinite ||
        !viewportSize.width.isFinite ||
        !viewportSize.height.isFinite ||
        insetValues.any((value) => !value.isFinite || value < 0)) {
      throw ArgumentError('Viewport, base dimensions and safe-area insets must be finite and valid');
    }

    final contentWidth =
        viewportSize.width - safeAreaInsets.left - safeAreaInsets.right;
    final contentHeight =
        viewportSize.height - safeAreaInsets.top - safeAreaInsets.bottom;
    if (contentWidth <= 0 || contentHeight <= 0) {
      throw ArgumentError('Safe-area insets consume the complete viewport');
    }

    final contentSize = Size(contentWidth, contentHeight);
    final scale = math.min(
      contentSize.width / baseSize.width,
      contentSize.height / baseSize.height,
    );
    final renderedWidth = baseSize.width * scale;
    final renderedHeight = baseSize.height * scale;
    return ViewportTransform._(
      baseSize: baseSize,
      viewportSize: viewportSize,
      safeAreaInsets: safeAreaInsets,
      contentViewportSize: contentSize,
      scale: scale,
      offset: Offset(
        safeAreaInsets.left + (contentWidth - renderedWidth) / 2,
        safeAreaInsets.top + (contentHeight - renderedHeight) / 2,
      ),
    );
  }

  final Size baseSize;
  final Size viewportSize;
  final EdgeInsets safeAreaInsets;
  final Size contentViewportSize;
  final double scale;
  final Offset offset;

  /// Alias used by coordinate diagnostics and legacy callers.
  Offset get viewOffset => offset;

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

  /// Hit rectangles and input layout use the same base-to-render mapping.
  Rect hotToRenderRect(Rect baseRect) => baseRectToRender(baseRect);

  Size baseSizeToRender(Size size) =>
      Size(size.width * scale, size.height * scale);
}
