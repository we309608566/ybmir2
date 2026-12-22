import 'dart:ui';

import 'package:flutter/painting.dart';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/viewport/viewport_transform.dart';

void main() {
  group('ViewportTransform', () {
    test('centres the logical canvas inside a wide safe viewport', () {
      final transform = ViewportTransform.fit(
        screenSize: const Size(1200, 800),
        logicalCanvasSize: const Size(800, 600),
      );

      expect(transform.scale, closeTo(1.3333333, 0.0001));
      expect(transform.renderOrigin.dx, closeTo(66.666666, 0.001));
      expect(transform.renderOrigin.dy, closeTo(0, 0.001));
    });

    test('applies safe-area insets once before centring', () {
      final transform = ViewportTransform.fit(
        screenSize: const Size(1000, 600),
        logicalCanvasSize: const Size(800, 600),
        safeInsets: const EdgeInsets.fromLTRB(40, 20, 40, 20),
      );

      expect(transform.safeViewport, const Rect.fromLTRB(40, 20, 960, 580));
      expect(transform.scale, closeTo(0.9333333, 0.0001));
      expect(transform.renderOrigin.dx, closeTo(126.666666, 0.001));
      expect(transform.renderOrigin.dy, closeTo(20, 0.001));
    });

    test('screen and base transforms are inverse operations', () {
      final transform = ViewportTransform.fit(
        screenSize: const Size(1920, 1080),
        logicalCanvasSize: const Size(800, 600),
      );
      const point = Offset(213.5, 487.25);

      final restored = transform.screenToBase(transform.baseToScreen(point));
      expect(restored.dx, closeTo(point.dx, 0.000001));
      expect(restored.dy, closeTo(point.dy, 0.000001));
    });

    test('dialog client transform includes its base-canvas origin', () {
      final transform = ViewportTransform.fit(
        screenSize: const Size(1280, 720),
        logicalCanvasSize: const Size(800, 600),
        clientOriginInCanvas: const Offset(120, 90),
      );
      const clientPoint = Offset(25, 207);

      final restored = transform.screenToClient(
        transform.clientToScreen(clientPoint),
      );
      expect(restored.dx, closeTo(clientPoint.dx, 0.000001));
      expect(restored.dy, closeTo(clientPoint.dy, 0.000001));
    });

    test('rejects invalid or fully occluded viewports', () {
      expect(
        () => ViewportTransform.fit(
          screenSize: const Size(0, 600),
          logicalCanvasSize: const Size(800, 600),
        ),
        throwsArgumentError,
      );
      expect(
        () => ViewportTransform.fit(
          screenSize: const Size(800, 600),
          logicalCanvasSize: const Size(800, 600),
          safeInsets: const EdgeInsets.fromLTRB(400, 0, 400, 0),
        ),
        throwsArgumentError,
      );
    });
  });
}
