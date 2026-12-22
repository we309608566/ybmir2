import 'dart:ui';

/// Coordinates and frame references verified against Delphi commit
/// 98711dad31567d9a7e272956f6c5a2487000848:
/// GameOfMir/MirClient/IntroScn.pas and FState.pas.
///
/// Coordinates are in the original 800x600 logical client space. Button
/// positions are relative to the centered login dialog (WMainImages[60]),
/// not to the screen. Sprite origin/hotspot metadata remains separate from
/// the clickable bounds, which are derived from the decoded frame dimensions.
enum OriginalImageLibrary { mainImages, characterSelectionImages }

class OriginalSpriteSpec {
  const OriginalSpriteSpec({
    required this.id,
    required this.library,
    required this.frameIndex,
    required this.left,
    required this.top,
    this.relativeToLoginDialog = false,
  });

  final String id;
  final OriginalImageLibrary library;
  final int frameIndex;
  final double left;
  final double top;
  final bool relativeToLoginDialog;

  Rect rectFor(
    Size decodedFrameSize, {
    Offset viewportOrigin = Offset.zero,
    Offset loginDialogOrigin = Offset.zero,
    Offset spriteOrigin = Offset.zero,
  }) {
    final base = relativeToLoginDialog ? loginDialogOrigin : viewportOrigin;
    // Visual sprite bounds include the WIL origin offset. This rectangle
    // is for painting only; it must never be reused as a control hot rectangle.
    return Rect.fromLTWH(
      base.dx + left - spriteOrigin.dx,
      base.dy + top - spriteOrigin.dy,
      decodedFrameSize.width,
      decodedFrameSize.height,
    );
  }

  /// Delphi control hit bounds are anchored at the control's configured
  /// Client-space position. WIL origin affects bitmap placement only.
  /// Width/height are supplied by the decoded control frame at runtime.
  Rect hitRectFor(
    Size decodedFrameSize, {
    Offset viewportOrigin = Offset.zero,
    Offset loginDialogOrigin = Offset.zero,
  }) {
    final base = relativeToLoginDialog ? loginDialogOrigin : viewportOrigin;
    return Rect.fromLTWH(
      base.dx + left,
      base.dy + top,
      decodedFrameSize.width,
      decodedFrameSize.height,
    );
  }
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

  /// IntroScn.TLoginScene.PlayScene:
  /// CUSTOMLIBFILE=1 selects WMainImages[83]; the alternate branch selects
  /// WChrSelImages[102-80] (=22). Selection is a build/source branch, never
  /// an automatic substitute when a frame is missing.
  static const OriginalSpriteSpec loginBackgroundCustom = OriginalSpriteSpec(
    id: 'login-background',
    library: OriginalImageLibrary.mainImages,
    frameIndex: 83,
    left: 0,
    top: 0,
  );

  /// Share.pas sets CUSTOMLIBFILE=0 in the referenced Delphi revision, so this
  /// is the active login background for the official Data/Prguse + Data/ChrSel
  /// resource configuration. The custom branch remains explicit and opt-in.
  static const bool customLibraryFileEnabled = false;
  static const OriginalSpriteSpec loginBackground = loginBackgroundAlternate;

  static const OriginalSpriteSpec loginBackgroundAlternate = OriginalSpriteSpec(
    id: 'login-background',
    library: OriginalImageLibrary.characterSelectionImages,
    frameIndex: 22,
    left: 0,
    top: 0,
  );

  /// FState.FormCreate: login dialog frame 60 is centered using its decoded
  /// dimensions. Buttons are children of that dialog and use its origin.
  static const OriginalSpriteSpec loginDialog = OriginalSpriteSpec(
    id: 'login-dialog',
    library: OriginalImageLibrary.mainImages,
    frameIndex: 60,
    left: 0,
    top: 0,
  );

  /// FState.FormCreate exact TDButton offsets. The one-pixel press inset is
  /// part of the source coordinates for these three buttons; close is not
  /// inset because its artwork already contains the recessed effect.
  static const List<OriginalSpriteSpec> loginButtons = <OriginalSpriteSpec>[
    OriginalSpriteSpec(
      id: 'login-new-account',
      library: OriginalImageLibrary.mainImages,
      frameIndex: 61,
      left: 25,
      top: 207,
      relativeToLoginDialog: true,
    ),
    OriginalSpriteSpec(
      id: 'login-ok',
      library: OriginalImageLibrary.mainImages,
      frameIndex: 62,
      left: 169,
      top: 163,
      relativeToLoginDialog: true,
    ),
    OriginalSpriteSpec(
      id: 'login-change-password',
      library: OriginalImageLibrary.mainImages,
      frameIndex: 53,
      left: 130,
      top: 207,
      relativeToLoginDialog: true,
    ),
    OriginalSpriteSpec(
      id: 'login-close',
      library: OriginalImageLibrary.mainImages,
      frameIndex: 64,
      left: 252,
      top: 28,
      relativeToLoginDialog: true,
    ),
  ];

  /// IntroScn.TLoginScene.OpenScene: positions are relative to the screen
  /// center (cx=SCREENWIDTH div 2, cy=SCREENHEIGHT div 2), with 800x600
  /// logical dimensions. Delphi uses 112x16 edits; account MaxLength=14,
  /// password MaxLength=10, and both are borderless black with white text.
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
    library: OriginalImageLibrary.mainImages,
    frameIndex: 65,
    left: 0,
    top: 0,
  );

  static const List<OriginalSpriteSpec> characterSelectButtons =
      <OriginalSpriteSpec>[
    OriginalSpriteSpec(id: 'character-slot-1', library: OriginalImageLibrary.mainImages, frameIndex: 66, left: 134, top: 424),
    OriginalSpriteSpec(id: 'character-slot-2', library: OriginalImageLibrary.mainImages, frameIndex: 67, left: 602, top: 424),
    OriginalSpriteSpec(id: 'character-start', library: OriginalImageLibrary.mainImages, frameIndex: 68, left: 374, top: 427),
    OriginalSpriteSpec(id: 'character-create', library: OriginalImageLibrary.mainImages, frameIndex: 69, left: 349, top: 467),
    OriginalSpriteSpec(id: 'character-delete', library: OriginalImageLibrary.mainImages, frameIndex: 70, left: 349, top: 505),
    OriginalSpriteSpec(id: 'character-exit', library: OriginalImageLibrary.mainImages, frameIndex: 72, left: 349, top: 543),
  ];

  static Offset centeredViewportOrigin(Size viewportSize) => Offset(
        (viewportSize.width - logicalWidth) / 2,
        (viewportSize.height - logicalHeight) / 2,
      );

  static Rect centeredBackgroundRect(Size viewportSize, Size decodedFrameSize) {
    final origin = Offset(
      (viewportSize.width - decodedFrameSize.width) / 2,
      (viewportSize.height - decodedFrameSize.height) / 2,
    );
    return origin & decodedFrameSize;
  }
}

/// TDControl.InRange semantics: rectangle first, then the explicit real-area
/// callback or WIL pixel mask. The hit rectangle is never derived from origin.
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
