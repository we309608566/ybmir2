import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/presentation/original_login_layout.dart';

void main() {
  group('Delphi original login layout', () {
    test('selects the source-enabled login background and explicit alternate', () {
      expect(OriginalLoginLayout.customLibraryFileEnabled, isFalse);
      expect(
        OriginalLoginLayout.loginBackground.frameRef.library,
        OriginalImageLibrary.characterSelectionImages,
      );
      expect(OriginalLoginLayout.loginBackground.frameRef.frameIndex, 22);
      expect(
        OriginalLoginLayout.loginBackgroundCustom.frameRef.library,
        OriginalImageLibrary.mainImages,
      );
      expect(
        OriginalLoginLayout.loginBackgroundCustom.frameRef.frameIndex,
        83,
      );
    });

    test('keeps original button frame references and source child anchors', () {
      expect(
        OriginalLoginLayout.loginButtons
            .map((button) => [
                  button.id,
                  button.frameRef.frameIndex,
                  button.dialogOffset.dx,
                  button.dialogOffset.dy,
                ])
            .toList(),
        [
          ['login-new-account', 61, 25, 207],
          ['login-ok', 62, 169, 163],
          ['login-change-password', 53, 130, 207],
          ['login-close', 64, 252, 28],
        ],
      );
    });

    test('freezes hotRect dimensions from verified historical WIL headers', () {
      expect(
        OriginalLoginLayout.loginButtons
            .map((button) => [
                  button.frameRef.frameIndex,
                  button.hotRectSize.width,
                  button.hotRectSize.height,
                ])
            .toList(),
        [
          [61, 100, 32],
          [62, 76, 33],
          [53, 128, 33],
          [64, 16, 23],
        ],
      );
    });

    test('resolves absolute base-canvas anchors and independent hit rectangles', () {
      final controls = OriginalLoginLayout.resolveLoginControls(
        const Offset(112, 80),
      );
      final login = controls[1];
      expect(login.id, 'login-ok');
      expect(
        login.frameRef.frameIndex,
        62,
      );
      expect(login.controlBaseAnchor, const Offset(281, 243));
      expect(
        login.hotRect,
        const Rect.fromLTWH(281, 243, 76, 33),
      );

      // WIL origin changes only the sprite's visual origin; it cannot move
      // or resize the historical hit rectangle.
      expect(
        OriginalLoginLayout.spriteTopLeft(
          login.controlBaseAnchor,
          const Offset(7, -44),
        ),
        const Offset(288, 199),
      );
      expect(login.hotRect, const Rect.fromLTWH(281, 243, 76, 33));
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

    test('centers the original dialog and backdrop in the base canvas', () {
      expect(
        OriginalLoginLayout.centeredBackgroundRect(
          OriginalLoginLayout.logicalSize,
          const Size(800, 600),
        ),
        const Rect.fromLTWH(0, 0, 800, 600),
      );
      expect(
        OriginalLoginLayout.centeredDialogRect(const Size(400, 300)),
        const Rect.fromLTWH(200, 150, 400, 300),
      );
    });

    test('keeps generic TDControl rectangle and optional mask semantics', () {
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

    test('character selection buttons retain Delphi frame indices and anchors', () {
      expect(
        OriginalLoginLayout.characterSelectButtons
            .map((button) => [
                  button.frameRef.frameIndex,
                  button.controlBaseAnchor.dx,
                  button.controlBaseAnchor.dy,
                ])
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
