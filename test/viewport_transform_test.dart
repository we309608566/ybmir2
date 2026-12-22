import 'package:flutter/painting.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/presentation/viewport_transform.dart';

void main() {
  group('ViewportTransform', () {
    test('round-trips points with a non-zero letterbox origin', () {
      final transform = ViewportTransform.contain(
        baseSize: const Size(800, 600),
        viewportSize: const Size(1200, 600),
      );

      expect(transform.scale, 1);
      expect(transform.offset, const Offset(200, 0));
      const basePoint = Offset(281, 243);
      final renderPoint = transform.baseToRender(basePoint);
      expect(renderPoint, const Offset(481, 243));
      expect(transform.renderToBase(renderPoint), basePoint);
    });

    test('round-trips at a different aspect ratio with uniform scaling', () {
      final transform = ViewportTransform.contain(
        baseSize: const Size(800, 600),
        viewportSize: const Size(1000, 700),
      );

      expect(transform.scale, closeTo(7 / 6, 1e-10));
      expect(transform.offset.dx, closeTo(1000 / 2 - 800 * 7 / 12, 1e-10));
      expect(transform.offset.dy, 0);
      const basePoint = Offset(350, 258);
      final renderPoint = transform.baseToRender(basePoint);
      final restored = transform.renderToBase(renderPoint);
      expect(restored.dx, closeTo(basePoint.dx, 1e-10));
      expect(restored.dy, closeTo(basePoint.dy, 1e-10));
    });

    test('includes all safe-area insets in the one shared view offset', () {
      final transform = ViewportTransform.contain(
        baseSize: const Size(800, 600),
        viewportSize: const Size(1200, 800),
        safeAreaInsets: const EdgeInsets.fromLTRB(20, 30, 10, 10),
      );

      expect(transform.contentViewportSize, const Size(1170, 760));
      expect(transform.scale, closeTo(760 / 600, 1e-10));
      expect(transform.offset.dx, closeTo(20 + (1170 - 800 * 760 / 600) / 2, 1e-10));
      expect(transform.offset.dy, 30);
      expect(transform.baseToRender(Offset.zero), transform.viewOffset);
      const basePoint = Offset(281, 243);
      final restored = transform.renderToBase(transform.baseToRender(basePoint));
      expect(restored.dx, closeTo(basePoint.dx, 1e-9));
      expect(restored.dy, closeTo(basePoint.dy, 1e-9));
    });

    test('maps hit rectangles and input rectangles through the same transform', () {
      final transform = ViewportTransform.contain(
        baseSize: const Size(800, 600),
        viewportSize: const Size(1600, 900),
      );
      const baseRect = Rect.fromLTWH(281, 243, 76, 33);
      const inputRect = Rect.fromLTWH(350, 258, 112, 16);
      expect(transform.scale, 1.5);
      expect(transform.offset, const Offset(200, 0));
      expect(
        transform.hotToRenderRect(baseRect),
        const Rect.fromLTWH(621.5, 364.5, 114, 49.5),
      );
      expect(
        transform.hotToRenderRect(inputRect),
        const Rect.fromLTWH(725, 387, 168, 24),
      );
    });

    test('rejects empty or non-finite viewport sizes and consuming insets', () {
      expect(
        () => ViewportTransform.contain(
          baseSize: const Size(800, 600),
          viewportSize: Size.zero,
        ),
        throwsArgumentError,
      );
      expect(
        () => ViewportTransform.contain(
          baseSize: const Size(800, 600),
          viewportSize: const Size(800, 600),
          safeAreaInsets: const EdgeInsets.all(400),
        ),
        throwsArgumentError,
      );
    });
  });
}
