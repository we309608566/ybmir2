import 'dart:ui';

/// Image-library identity is kept separate from the control's geometry.
enum OriginalImageLibrary { mainImages, characterSelectionImages }

class OriginalFrameRef {
  const OriginalFrameRef({
    required this.library,
    required this.frameIndex,
  });

  final OriginalImageLibrary library;
  final int frameIndex;
}

/// A drawable frame placed by its GUI control anchor in 800x600 base space.
class OriginalSpriteSpec {
  const OriginalSpriteSpec({
    required this.id,
    required this.frameRef,
    required this.controlBaseAnchor,
  });

  final String id;
  final OriginalFrameRef frameRef;
  final Offset controlBaseAnchor;
}

/// Source-relative button data. dialogOffset is resolved into an absolute
/// base-canvas anchor once the original dialog frame has been centered.
class LoginButtonSpec {
  const LoginButtonSpec({
    required this.id,
    required this.frameRef,
    required this.dialogOffset,
    required this.hotRectSize,
  });

  final String id;
  final OriginalFrameRef frameRef;
  final Offset dialogOffset;
  final Size hotRectSize;

  LoginControlRef resolve(Offset dialogBaseOrigin) {
    final anchor = dialogBaseOrigin + dialogOffset;
    return LoginControlRef(
      id: id,
      frameRef: frameRef,
      controlBaseAnchor: anchor,
      hotRect: Rect.fromLTWH(
        anchor.dx,
        anchor.dy,
        hotRectSize.width,
        hotRectSize.height,
      ),
    );
  }
}

/// Resolved login control. Its immutable hit rectangle is independent of
/// decoded WIL dimensions, alpha pixels, and sprite origin.
class LoginControlRef {
  const LoginControlRef({
    required this.id,
    required this.frameRef,
    required this.controlBaseAnchor,
    required this.hotRect,
  });

  final String id;
  final OriginalFrameRef frameRef;
  final Offset controlBaseAnchor;
  final Rect hotRect;
}

class OriginalInputFieldSpec {
  const OriginalInputFieldSpec({
    required this.id,
    required this.left,
    required this.top,
    required this.width,
    required this.height,
    required this.maxLength,
    this.password = false,
  });

  final String id;
  final double left;
  final double top;
  final double width;
  final double height;
  final int maxLength;
  final bool password;

  Rect get rect => Rect.fromLTWH(left, top, width, height);
}

class OriginalLoginLayout {
  OriginalLoginLayout._();

  static const double logicalWidth = 800;
  static const double logicalHeight = 600;
  static const Size logicalSize = Size(logicalWidth, logicalHeight);

  static const OriginalSpriteSpec loginBackgroundCustom = OriginalSpriteSpec(
    id: 'login-background',
    frameRef: OriginalFrameRef(
      library: OriginalImageLibrary.mainImages,
      frameIndex: 83,
    ),
    controlBaseAnchor: Offset.zero,
  );

  /// Share.pas selects CUSTOMLIBFILE=0: WChrSelImages[22] is the active
  /// background. The WMainImages[83] branch remains explicit and opt-in.
  static const bool customLibraryFileEnabled = false;
  static const OriginalSpriteSpec loginBackgroundAlternate = OriginalSpriteSpec(
    id: 'login-background',
    frameRef: OriginalFrameRef(
      library: OriginalImageLibrary.characterSelectionImages,
      frameIndex: 22,
    ),
    controlBaseAnchor: Offset.zero,
  );
  static const OriginalSpriteSpec loginBackground = loginBackgroundAlternate;

  /// FState.FormCreate centers WMainImages[60] in the 800x600 base canvas.
  /// Its decoded origin affects only the sprite draw position.
  static const OriginalSpriteSpec loginDialog = OriginalSpriteSpec(
    id: 'login-dialog',
    frameRef: OriginalFrameRef(
      library: OriginalImageLibrary.mainImages,
      frameIndex: 60,
    ),
    controlBaseAnchor: Offset.zero,
  );

  /// The offsets are the original TDButton child anchors within frame 60.
  /// Width/height are frozen from the verified ten-anniversary WIL record
  /// headers (frames 61, 62, 53, 64), not read from WIL at runtime.
  static const List<LoginButtonSpec> loginButtons = <LoginButtonSpec>[
    LoginButtonSpec(
      id: 'login-new-account',
      frameRef: OriginalFrameRef(
        library: OriginalImageLibrary.mainImages,
        frameIndex: 61,
      ),
      dialogOffset: Offset(25, 207),
      hotRectSize: Size(100, 32),
    ),
    LoginButtonSpec(
      id: 'login-ok',
      frameRef: OriginalFrameRef(
        library: OriginalImageLibrary.mainImages,
        frameIndex: 62,
      ),
      dialogOffset: Offset(169, 163),
      hotRectSize: Size(76, 33),
    ),
    LoginButtonSpec(
      id: 'login-change-password',
      frameRef: OriginalFrameRef(
        library: OriginalImageLibrary.mainImages,
        frameIndex: 53,
      ),
      dialogOffset: Offset(130, 207),
      hotRectSize: Size(128, 33),
    ),
    LoginButtonSpec(
      id: 'login-close',
      frameRef: OriginalFrameRef(
        library: OriginalImageLibrary.mainImages,
        frameIndex: 64,
      ),
      dialogOffset: Offset(252, 28),
      hotRectSize: Size(16, 23),
    ),
  ];

  static List<LoginControlRef> resolveLoginControls(Offset dialogBaseOrigin) =>
      loginButtons
          .map((button) => button.resolve(dialogBaseOrigin))
          .toList(growable: false);

  /// WIL origin is a sprite offset from the GUI anchor, never a hitbox offset.
  static Offset spriteTopLeft(
    Offset controlBaseAnchor,
    Offset spriteOrigin,
  ) =>
      controlBaseAnchor + spriteOrigin;

  /// IntroScn.TLoginScene.OpenScene: screen-center-relative edits, 112x16;
  /// account MaxLength=14 and password MaxLength=10.
  static const List<OriginalInputFieldSpec> loginFields =
      <OriginalInputFieldSpec>[
    OriginalInputFieldSpec(
      id: 'account',
      left: logicalWidth / 2 - 50,
      top: logicalHeight / 2 - 42,
      width: 112,
      height: 16,
      maxLength: 14,
    ),
    OriginalInputFieldSpec(
      id: 'password',
      left: logicalWidth / 2 - 50,
      top: logicalHeight / 2 - 10,
      width: 112,
      height: 16,
      maxLength: 10,
      password: true,
    ),
  ];

  static const OriginalSpriteSpec characterSelectBackground =
      OriginalSpriteSpec(
    id: 'character-select-background',
    frameRef: OriginalFrameRef(
      library: OriginalImageLibrary.mainImages,
      frameIndex: 65,
    ),
    controlBaseAnchor: Offset.zero,
  );

  static const List<OriginalSpriteSpec> characterSelectButtons =
      <OriginalSpriteSpec>[
    OriginalSpriteSpec(
      id: 'character-slot-1',
      frameRef: OriginalFrameRef(library: OriginalImageLibrary.mainImages, frameIndex: 66),
      controlBaseAnchor: Offset(134, 424),
    ),
    OriginalSpriteSpec(
      id: 'character-slot-2',
      frameRef: OriginalFrameRef(library: OriginalImageLibrary.mainImages, frameIndex: 67),
      controlBaseAnchor: Offset(602, 424),
    ),
    OriginalSpriteSpec(
      id: 'character-start',
      frameRef: OriginalFrameRef(library: OriginalImageLibrary.mainImages, frameIndex: 68),
      controlBaseAnchor: Offset(374, 427),
    ),
    OriginalSpriteSpec(
      id: 'character-create',
      frameRef: OriginalFrameRef(library: OriginalImageLibrary.mainImages, frameIndex: 69),
      controlBaseAnchor: Offset(349, 467),
    ),
    OriginalSpriteSpec(
      id: 'character-delete',
      frameRef: OriginalFrameRef(library: OriginalImageLibrary.mainImages, frameIndex: 70),
      controlBaseAnchor: Offset(349, 505),
    ),
    OriginalSpriteSpec(
      id: 'character-exit',
      frameRef: OriginalFrameRef(library: OriginalImageLibrary.mainImages, frameIndex: 72),
      controlBaseAnchor: Offset(349, 543),
    ),
  ];

  static Rect centeredBackgroundRect(Size viewportSize, Size decodedFrameSize) {
    final origin = Offset(
      (viewportSize.width - decodedFrameSize.width) / 2,
      (viewportSize.height - decodedFrameSize.height) / 2,
    );
    return origin & decodedFrameSize;
  }

  static Rect centeredDialogRect(Size decodedFrameSize) => Rect.fromLTWH(
        (logicalWidth - decodedFrameSize.width) / 2,
        (logicalHeight - decodedFrameSize.height) / 2,
        decodedFrameSize.width,
        decodedFrameSize.height,
      );
}

/// Generic Delphi TDControl helper retained for the control router. Login
/// buttons do not use WIL alpha masks; they use their frozen LoginControlRef.
bool originalSpriteHitTest({
  required Rect bounds,
  required Offset point,
  bool Function(Offset localPoint)? onInRealArea,
  int Function(int x, int y)? wilPixelValueAt,
}) {
  if (!bounds.contains(point)) return false;
  final local = point - bounds.topLeft;
  if (onInRealArea != null) return onInRealArea(local);
  if (wilPixelValueAt != null) {
    return wilPixelValueAt(local.dx.floor(), local.dy.floor()) > 0;
  }
  return true;
}
