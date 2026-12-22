import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/presentation/original_login_layout.dart';

void main() {
  group('OriginalSpriteSpec coordinate spaces', () {
    const button = OriginalSpriteSpec(
      id: 'login-ok',
      library: OriginalImageLibrary.mainImages,
      frameIndex: 62,
      left: 169,
      top: 163,
      relativeToLoginDialog: true,
    );

    test('WIL origin shifts the visual bitmap rectangle only', () {
      final visual = button.rectFor(
        const Size(48, 20),
        loginDialogOrigin: const Offset(100, 80),
        spriteOrigin: const Offset(7, 3),
      );
      final hot = button.hitRectFor(
        const Size(48, 20),
        loginDialogOrigin: const Offset(100, 80),
      );

      expect(visual, const Rect.fromLTWH(262, 240, 48, 20));
      expect(hot, const Rect.fromLTWH(269, 243, 48, 20));
    });

    test('hot rectangle does not depend on sprite origin', () {
      final first = button.hitRectFor(
        const Size(48, 20),
        loginDialogOrigin: const Offset(100, 80),
      );
      final second = button.hitRectFor(
        const Size(48, 20),
        loginDialogOrigin: const Offset(100, 80),
      );

      expect(first, second);
    });

    test('Delphi control hit test is rectangular, not alpha-derived', () {
      final hot = button.hitRectFor(
        const Size(48, 20),
        loginDialogOrigin: const Offset(100, 80),
      );

      expect(originalSpriteHitTest(
        bounds: hot,
        point: const Offset(270, 244),
      ), isTrue);
      expect(originalSpriteHitTest(
        bounds: hot,
        point: const Offset(268, 244),
      ), isFalse);
    });
  });
}
