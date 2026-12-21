import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/presentation/original_login_layout.dart';

void main() {
  group('Delphi original login layout', () {
    test('uses the source-defined login image indices and button positions', () {
      expect(OriginalLoginLayout.loginBackgroundCustom.imageIndex, 83);
      expect(OriginalLoginLayout.loginBackgroundAlternate.imageIndex, 22);
      expect(
        OriginalLoginLayout.loginButtons.map((button) => [button.imageIndex, button.left, button.top]).toList(),
        [
          [62, 90, 558],
          [61, 447, 558],
          [53, 268, 558],
          [64, 613, 558],
        ],
      );
    });

    test('keeps login input rectangles and password behavior source-defined', () {
      final account = OriginalLoginLayout.loginFields[0];
      final password = OriginalLoginLayout.loginFields[1];
      expect(account.rect, const Rect.fromLTWH(255, 511, 112, 19));
      expect(account.maxLength, 10);
      expect(password.rect, const Rect.fromLTWH(495, 511, 112, 19));
      expect(password.password, isTrue);
    });

    test('centers the 800x600 logical viewport and decoded backdrop', () {
      expect(
        OriginalLoginLayout.centeredViewportOrigin(const Size(1000, 700)),
        const Offset(100, 50),
      );
      expect(
        OriginalLoginLayout.centeredBackgroundRect(
          const Size(1000, 700),
          const Size(800, 600),
        ),
        const Rect.fromLTWH(100, 50, 800, 600),
      );
    });

    test('uses decoded WIL dimensions for button bounds', () {
      final button = OriginalLoginLayout.loginButtons.first;
      expect(
        button.rectFor(const Size(80, 24), viewportOrigin: const Offset(100, 50)),
        const Rect.fromLTWH(190, 608, 80, 24),
      );
    });

    test('matches TDControl rectangular and alpha-mask hit testing', () {
      const bounds = Rect.fromLTWH(10, 20, 30, 40);
      expect(originalSpriteHitTest(bounds: bounds, point: const Offset(10, 20)), isTrue);
      expect(originalSpriteHitTest(bounds: bounds, point: const Offset(40, 60)), isFalse);
      expect(
        originalSpriteHitTest(
          bounds: bounds,
          point: const Offset(15, 25),
          wilPixelValueAt: (x, y) => x == 5 && y == 5 ? 0 : 255,
        ),
        isFalse,
      );
      expect(
        originalSpriteHitTest(
          bounds: bounds,
          point: const Offset(15, 25),
          onInRealArea: (local) => local == const Offset(5, 5),
          wilPixelValueAt: (_, __) => 255,
        ),
        isTrue,
      );
    });

    test('character selection buttons use Delphi image indices and coordinates', () {
      expect(
        OriginalLoginLayout.characterSelectButtons.map((button) => [button.imageIndex, button.left, button.top]).toList(),
        [
          [66, 134, 424],
          [67, 602, 424],
          [68, 374, 427],
          [69, 349, 467],
          [70, 349, 505],
          [72, 349, 543],
        ],
      );
    });
  });
}
