import 'dart:ui';

/// Source-verified coordinates from Delphi MIR2 commit
/// 98711dad31567d9a7e272956f6c5a2487000848:
/// GameOfMir/Client/IntroScn.pas and FState.pas.
///
/// The original logical artwork is 800x600. Sprite dimensions are deliberately
/// resolved from the decoded WIL frame; no hit-box size is guessed here.
enum OriginalImageLibrary { mainImages, characterSelectionImages }

class OriginalSpriteSpec {
  const OriginalSpriteSpec({
    required this.id,
    required this.library,
    required this.imageIndex,
    required this.left,
    required this.top,
  });

  final String id;
  final OriginalImageLibrary library;
  final int imageIndex;
  final double left;
  final double top;

  Rect rectFor(Size decodedFrameSize, {Offset viewportOrigin = Offset.zero}) {
    return Rect.fromLTWH(
      viewportOrigin.dx + left,
      viewportOrigin.dy + top,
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

  /// IntroScn.PlayScene: custom library uses WMainImages[83];
  /// the alternate build uses WChrSelImages[102 - 80] (index 22).
  static const OriginalSpriteSpec loginBackgroundCustom = OriginalSpriteSpec(
    id: 'login-background',
    library: OriginalImageLibrary.mainImages,
    imageIndex: 83,
    left: 0,
    top: 0,
  );

  static const OriginalSpriteSpec loginBackgroundAlternate = OriginalSpriteSpec(
    id: 'login-background',
    library: OriginalImageLibrary.characterSelectionImages,
    imageIndex: 22,
    left: 0,
    top: 0,
  );

  /// FState.FormCreate assigns these exact WMainImages indices and positions.
  /// Frame width/height must come from the corresponding decoded WIL frame.
  static const List<OriginalSpriteSpec> loginButtons = <OriginalSpriteSpec>[
    OriginalSpriteSpec(id: 'login-ok', library: OriginalImageLibrary.mainImages, imageIndex: 62, left: 90, top: 558),
    OriginalSpriteSpec(id: 'login-new-account', library: OriginalImageLibrary.mainImages, imageIndex: 61, left: 447, top: 558),
    OriginalSpriteSpec(id: 'login-change-password', library: OriginalImageLibrary.mainImages, imageIndex: 53, left: 268, top: 558),
    OriginalSpriteSpec(id: 'login-close', library: OriginalImageLibrary.mainImages, imageIndex: 64, left: 613, top: 558),
  ];

  /// IntroScn.TLoginScene.OpenScene creates these two native text-entry areas.
  static const List<OriginalInputFieldSpec> loginFields = <OriginalInputFieldSpec>[
    OriginalInputFieldSpec(id: 'account', left: 255, top: 511, width: 112, height: 19, maxLength: 10),
    OriginalInputFieldSpec(id: 'password', left: 495, top: 511, width: 112, height: 19, maxLength: 10, password: true),
  ];

  /// FState.FormCreate: character-select backdrop is WMainImages[65], centered
  /// using the decoded image dimensions. Button positions are relative to the
  /// centered 800x600 logical viewport.
  static const OriginalSpriteSpec characterSelectBackground = OriginalSpriteSpec(
    id: 'character-select-background',
    library: OriginalImageLibrary.mainImages,
    imageIndex: 65,
    left: 0,
    top: 0,
  );

  static const List<OriginalSpriteSpec> characterSelectButtons = <OriginalSpriteSpec>[
    OriginalSpriteSpec(id: 'character-slot-1', library: OriginalImageLibrary.mainImages, imageIndex: 66, left: 134, top: 424),
    OriginalSpriteSpec(id: 'character-slot-2', library: OriginalImageLibrary.mainImages, imageIndex: 67, left: 602, top: 424),
    OriginalSpriteSpec(id: 'character-start', library: OriginalImageLibrary.mainImages, imageIndex: 68, left: 374, top: 427),
    OriginalSpriteSpec(id: 'character-create', library: OriginalImageLibrary.mainImages, imageIndex: 69, left: 349, top: 467),
    OriginalSpriteSpec(id: 'character-delete', library: OriginalImageLibrary.mainImages, imageIndex: 70, left: 349, top: 505),
    OriginalSpriteSpec(id: 'character-exit', library: OriginalImageLibrary.mainImages, imageIndex: 72, left: 349, top: 543),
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

/// Mirrors TDControl.InRange: first test the rectangular bounds, then use an
/// explicit OnInRealArea callback if present; otherwise use the WIL frame's
/// pixel value (> 0 is clickable) when a decoded pixel mask is available.
/// If neither callback nor frame mask is available, Delphi falls back to rect.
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
