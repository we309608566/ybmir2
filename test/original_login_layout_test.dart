import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/presentation/original_login_layout.dart';

void main() {
  group('Delphi original login layout', () {
    test('selects the source-enabled login background and explicit alternate', () {
      expect(OriginalLoginLayout.customLibraryFileEnabled, isFalse);
      expect(OriginalLoginLayout.loginBackground.library,
          OriginalImageLibrary.characterSelectionImages);
      expect(OriginalLoginLayout.loginBackground.frameIndex, 22);
      expect(OriginalLoginLayout.loginBackgroundCustom.library,
          OriginalImageLibrary.mainImages);
      expect(OriginalLoginLayout.loginBackgroundCustom.frameIndex, 83);
    });

    test('uses source-defined dialog button frame references and offsets', () {
      expect(
        OriginalLoginLayout.loginButtons
            .map((button) => [
                  button.id,
                  button.frameIndex,
                  button.left,
                  button.top,
                  button.relativeToLoginDialog,
                ])
            .toList(),
        [
          ['login-new-account', 61, 25, 207, true],
          ['login-ok', 62, 169, 163, true],
          ['login-change-password', 53, 130, 207, true],
          ['login-close', 64, 252, 28, true],
        ],
      );
    });

    test('keeps account and password input rectangles source-defined', () {
      final account = OriginalLoginLayout.loginFields[0];
      final password = OriginalLoginLayout.loginFields[1];
      expect(account.rect, const Rect.fromLTWH(350, 258, 112, 16));
      expect(account.maxLength, 14);
      expect(account.password, isFalse);
      expect(password.rect, const Rect.fromLTWH(350, 290, 112, 16));
      expect(password.maxLength, 10);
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

    test('keeps sprite origin separate from dialog-relative hit bounds', () {
      final button = OriginalLoginLayout.loginButtons.first;
      expect(
        button.rectFor(
          const Size(80, 24),
          viewportOrigin: const Offset(100, 50),
          loginDialogOrigin: const Offset(300, 200),
          spriteOrigin: const Offset(7, 3),
        ),
        const Rect.fromLTWH(318, 404, 80, 24),
      );
    });

    test('aligns rendered button bounds and hit bounds when frame origin is non-zero', () {
      const spec = OriginalSpriteSpec(
        id: 'origin-offset-button',
        library: OriginalImageLibrary.mainImages,
        frameIndex: 62,
        left: 169,
        top: 163,
        relativeToLoginDialog: true,
      );
      final visualRect = spec.rectFor(
        const Size(90, 28),
        loginDialogOrigin: const Offset(112, 80),
        spriteOrigin: const Offset(11, 6),
      );
      final pointer = visualRect.topLeft + const Offset(4, 4);
      expect(visualRect, const Rect.fromLTWH(270, 237, 90, 28));
      expect(originalSpriteHitTest(bounds: visualRect, point: pointer), isTrue);
      expect(originalSpriteHitTest(
        bounds: const Rect.fromLTWH(281, 243, 90, 28),
        point: pointer,
      ), isFalse);
    });

    test('supports rectangular bounds and explicit alpha-mask hit testing', () {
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

    test('character selection buttons retain Delphi frame indices and offsets', () {
      expect(
        OriginalLoginLayout.characterSelectButtons
            .map((button) => [button.frameIndex, button.left, button.top])
            .toList(),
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
