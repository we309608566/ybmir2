import 'dart:math' as math;
import 'dart:ui';

import 'package:flutter/painting.dart';

/// The single coordinate bridge between the original logical canvas,
/// dialog-client coordinates, and the Android render viewport.
///
/// All values are Flutter logical pixels. Safe-area insets are applied once
/// when the transform is created; callers must not add per-control offsets.
class ViewportTransform {
  ViewportTransform._({
    required this.logicalCanvasSize,
    required this.safeViewport,
    required this.scale,
    required this.renderOrigin,
    required this.clientOriginInCanvas,
  });

  factory ViewportTransform.fit({
    required Size screenSize,
    required Size logicalCanvasSize,
    EdgeInsets safeInsets = EdgeInsets.zero,
    Offset clientOriginInCanvas = Offset.zero,
  }) {
    if (screenSize.width <= 0 ||
        screenSize.height <= 0 ||
        logicalCanvasSize.width <= 0 ||
        logicalCanvasSize.height <= 0) {
      throw ArgumentError('Screen and logical canvas dimensions must be positive.');
    }
    if (safeInsets.left < 0 ||
        safeInsets.top < 0 ||
        safeInsets.right < 0 ||
        safeInsets.bottom < 0 ||
        safeInsets.left + safeInsets.right >= screenSize.width ||
        safeInsets.top + safeInsets.bottom >= screenSize.height) {
      throw ArgumentError.value(safeInsets, 'safeInsets', 'Insets leave no usable viewport.');
    }

    final safeViewport = Rect.fromLTRB(
      safeInsets.left,
      safeInsets.top,
      screenSize.width - safeInsets.right,
      screenSize.height - safeInsets.bottom,
    );
    final scale = math.min(
      safeViewport.width / logicalCanvasSize.width,
      safeViewport.height / logicalCanvasSize.height,
    );
    final renderedSize = Size(
      logicalCanvasSize.width * scale,
      logicalCanvasSize.height * scale,
    );
    final renderOrigin = Offset(
      safeViewport.left + (safeViewport.width - renderedSize.width) / 2,
      safeViewport.top + (safeViewport.height - renderedSize.height) / 2,
    );

    return ViewportTransform._(
      logicalCanvasSize: logicalCanvasSize,
      safeViewport: safeViewport,
      scale: scale,
      renderOrigin: renderOrigin,
      clientOriginInCanvas: clientOriginInCanvas,
    );
  }

  final Size logicalCanvasSize;
  final Rect safeViewport;
  final double scale;
  final Offset renderOrigin;
  final Offset clientOriginInCanvas;

  Offset baseToScreen(Offset point) =>
      renderOrigin + Offset(point.dx * scale, point.dy * scale);

  Offset screenToBase(Offset point) => Offset(
        (point.dx - renderOrigin.dx) / scale,
        (point.dy - renderOrigin.dy) / scale,
      );

  Offset clientToScreen(Offset clientPoint) =>
      baseToScreen(clientOriginInCanvas + clientPoint);

  Offset screenToClient(Offset screenPoint) =>
      screenToBase(screenPoint) - clientOriginInCanvas;

  Rect baseRectToScreen(Rect rect) => Rect.fromPoints(
        baseToScreen(rect.topLeft),
        baseToScreen(rect.bottomRight),
      );

  Rect clientRectToScreen(Rect rect) => Rect.fromPoints(
        clientToScreen(rect.topLeft),
        clientToScreen(rect.bottomRight),
      );
}
