import 'original_login_layout.dart';

import 'dart:ui';

/// A runtime control node matching Delphi DWinCtl.TDControl coordinates.
/// left/top are relative to the parent control; width/height come from the
/// decoded original sprite frame or the original edit/control dimensions.
class OriginalControl {
  OriginalControl({
    required this.id,
    required this.left,
    required this.top,
    required this.width,
    required this.height,
    this.visible = true,
    this.background = false,
    this.isButton = false,
    this.enableFocus = false,
    this.onMouseDown,
    this.onMouseUp,
    this.onClick,
    this.onBackgroundClick,
    this.onInRealArea,
    this.wilPixelValueAt,
  });

  final String id;
  final double left;
  final double top;
  final double width;
  final double height;
  bool visible;
  final bool background;
  final bool isButton;
  final bool enableFocus;
  final void Function(Offset parentLocalPoint)? onMouseDown;
  final void Function(Offset parentLocalPoint)? onMouseUp;
  final void Function(Offset parentLocalPoint)? onClick;
  final bool Function()? onBackgroundClick;
  final bool Function(Offset localPoint)? onInRealArea;
  final int Function(int x, int y)? wilPixelValueAt;

  OriginalControl? parent;
  final List<OriginalControl> children = <OriginalControl>[];
  bool downed = false;

  void addChild(OriginalControl child) {
    child.parent = this;
    children.add(child);
  }

  Offset get parentSurfaceOrigin {
    var result = Offset.zero;
    var node = parent;
    while (node != null) {
      result += Offset(node.left, node.top);
      node = node.parent;
    }
    return result;
  }

  Rect get boundsInParent => Rect.fromLTWH(left, top, width, height);

  bool inRange(Offset parentLocalPoint) => originalSpriteHitTest(
        bounds: boundsInParent,
        point: parentLocalPoint,
        onInRealArea: onInRealArea,
        wilPixelValueAt: wilPixelValueAt,
      );
}

/// Mirrors TDWinManager and TDControl/TDButton mouse routing:
/// - modal window first, then mouse capture, then DWinList in forward order;
/// - child controls in reverse order;
/// - a button captures on down and only clicks when up is still in its real
///   area; releasing outside clears the pressed state without clicking.
class OriginalControlRouter {
  final List<OriginalControl> controls = <OriginalControl>[];
  OriginalControl? modalControl;
  OriginalControl? capturedControl;
  OriginalControl? focusedControl;

  void addControl(OriginalControl control) {
    control.parent = null;
    controls.add(control);
  }

  void clear() {
    controls.clear();
    modalControl = null;
    capturedControl = null;
    focusedControl = null;
  }

  bool pointerDown(Offset surfacePoint) {
    final modal = modalControl;
    if (modal != null) {
      if (modal.visible) {
        _dispatchDown(modal, surfacePoint - modal.parentSurfaceOrigin);
        return true;
      }
      modalControl = null;
    }

    final captured = capturedControl;
    if (captured != null) {
      _dispatchDown(captured, surfacePoint - captured.parentSurfaceOrigin);
      return true;
    }

    // Delphi TDWinManager.MouseDown walks DWinList from index 0 upward.
    for (final control in controls) {
      if (control.visible &&
          _dispatchDown(control, surfacePoint - control.parentSurfaceOrigin)) {
        return true;
      }
    }
    return false;
  }

  bool pointerUp(Offset surfacePoint) {
    final modal = modalControl;
    if (modal != null) {
      if (modal.visible) {
        return _dispatchUp(modal, surfacePoint - modal.parentSurfaceOrigin);
      }
      modalControl = null;
    }

    final captured = capturedControl;
    if (captured != null) {
      _dispatchUp(captured, surfacePoint - captured.parentSurfaceOrigin);
      return true;
    }

    // Delphi's manager defaults MouseUp to handled and stops at first control.
    for (final control in controls) {
      if (control.visible &&
          _dispatchUp(control, surfacePoint - control.parentSurfaceOrigin)) {
        return true;
      }
    }
    return true;
  }

  bool _dispatchDown(OriginalControl control, Offset parentPoint) {
    if (!control.visible) return false;

    // TDControl sends to children from last to first.
    for (var i = control.children.length - 1; i >= 0; i--) {
      final child = control.children[i];
      if (child.visible &&
          _dispatchDown(child, parentPoint - Offset(control.left, control.top))) {
        return true;
      }
    }

    if (control.background) {
      final handled = control.onBackgroundClick?.call() ?? false;
      focusedControl = null;
      return handled;
    }

    if (capturedControl != null && capturedControl != control &&
        capturedControl != control.parent) {
      return false;
    }
    if (!control.inRange(parentPoint) && capturedControl != control) {
      return false;
    }

    control.onMouseDown?.call(parentPoint);
    if (control.enableFocus) focusedControl = control;
    if (control.isButton && capturedControl == null) {
      control.downed = true;
      capturedControl = control;
    }
    return true;
  }

  bool _dispatchUp(OriginalControl control, Offset parentPoint) {
    if (!control.visible) return false;

    for (var i = control.children.length - 1; i >= 0; i--) {
      final child = control.children[i];
      if (child.visible &&
          _dispatchUp(child, parentPoint - Offset(control.left, control.top))) {
        return true;
      }
    }

    final captured = capturedControl;
    if (captured != null) {
      if (captured != control) return false;
      control.onMouseUp?.call(parentPoint);
      capturedControl = null;
      if (!control.background && control.inRange(parentPoint)) {
        control.onClick?.call(parentPoint);
      }
      control.downed = false;
      return true;
    }

    if (control.background || !control.inRange(parentPoint)) return false;
    control.onMouseUp?.call(parentPoint);
    if (control.isButton) {
      if (!control.background) control.onClick?.call(parentPoint);
      control.downed = false;
    }
    return true;
  }
}
