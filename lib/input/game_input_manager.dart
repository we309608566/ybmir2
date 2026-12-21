import 'dart:ui' as ui;

import 'package:flame/components.dart';
import 'package:vector_math/vector_math_64.dart' as vm64;

import '../world/player_actor.dart';
import '../debug/debug_overlay_panel.dart';
import '../debug/debug_switch.dart';
import '../combat/attack_timeline.dart';
import '../map/map_collision_checker.dart';
import 'attack_button.dart';
import 'hot_zone.dart';
import 'touch_hierarchy.dart';
import 'virtual_joystick.dart';

/// Singleton input router. Raw pointer callbacks only queue compact values;
/// gameplay state is mutated by [tick] at the fixed logic cadence.
class GameInputManager {
  GameInputManager._();

  static final GameInputManager instance = GameInputManager._();

  final TouchHierarchy hierarchy = TouchHierarchy();
  final VirtualJoystick joystick = VirtualJoystick();
  final AttackButton attackButton = AttackButton();
  final DebugToggleButton debugButton = DebugToggleButton();
  final vm64.Vector2 _pointerPosition = vm64.Vector2.zero();
  final vm64.Vector2 _candidateWorldPosition = vm64.Vector2.zero();
  HotZone? _capturedZone;
  bool _worldTapPending = false;
  bool _debugTogglePending = false;
  PlayerActor? player;
  AttackTimeline attackTimeline = AttackTimeline();
  MapCollisionChecker? collisionChecker;
  DebugOverlayPanel? debugPanel;

  void attachAttackTimeline(AttackTimeline timeline) { attackTimeline = timeline; }
  void attachCollisionChecker(MapCollisionChecker checker) { collisionChecker = checker; }

  void attachDebugPanel(DebugOverlayPanel panel) {
    debugPanel = panel;
    hierarchy.remove(panel, TouchLayer.modalMask);
    hierarchy.add(panel, TouchLayer.modalMask);
  }

  /// Optional client-side joystick destination preview; never mutates Actor position.
  bool canWalkPreview(vm64.Vector2 candidateWorldPosition) =>
      collisionChecker?.canWalkAt(candidateWorldPosition) ?? true;

  void attach(PlayerActor target) {
    player = target;
    hierarchy
      ..remove(joystick, TouchLayer.uiButton)
      ..remove(attackButton, TouchLayer.uiButton)
      ..remove(debugButton, TouchLayer.uiButton)
      ..add(joystick, TouchLayer.uiButton)
      ..add(attackButton, TouchLayer.uiButton);
    if (DebugSwitch.instance.enableDebugPanel) {
      hierarchy.add(debugButton, TouchLayer.uiButton);
    }
  }

  void layout(double width, double height) {
    joystick.layout(width, height);
    attackButton.layout(width, height);
    debugButton.layout(width, height);
  }

  void onTapDown(vm64.Vector2 position) {
    _pointerPosition.setFrom(position);
    final zone = hierarchy.hitTestZone(_pointerPosition);
    if (zone == null) {
      _worldTapPending = true;
      return;
    }
    if (!hierarchy.isUiZone(zone)) return;
    _capturedZone = zone;
    if (identical(zone, debugPanel)) debugPanel?.pointerDown(_pointerPosition);
    if (identical(zone, joystick)) joystick.pointerDown(_pointerPosition);
    if (identical(zone, attackButton)) attackButton.pointerDown();
    if (identical(zone, debugButton)) queueDebugToggle();
  }

  void onTapMove(vm64.Vector2 position) {
    _pointerPosition.setFrom(position);
    final zone = _capturedZone;
    if (identical(zone, debugPanel)) debugPanel?.pointerMove(_pointerPosition);
    if (identical(zone, joystick)) joystick.pointerMove(_pointerPosition);
  }

  void onTapUp() {
    final zone = _capturedZone;
    if (identical(zone, debugPanel)) debugPanel?.pointerUp();
    if (identical(zone, joystick)) joystick.pointerUp();
    if (identical(zone, attackButton)) attackButton.pointerUp();
    _capturedZone = null;
  }

  /// Modal masks can be registered above button zones to block all lower UI.
  void addModalMask(HotZone mask) => hierarchy.add(mask, TouchLayer.modalMask);
  void removeModalMask(HotZone mask) => hierarchy.remove(mask, TouchLayer.modalMask);

  /// Debug toggle is reserved for phase 9; this only queues a marker.
  void queueDebugToggle() => _debugTogglePending = true;

  /// Consume a queued world tap from the fixed-rate gameplay loop.
  bool takeWorldTap() {
    final pending = _worldTapPending;
    _worldTapPending = false;
    return pending;
  }

  /// Consume a queued debug-toggle request from the fixed-rate gameplay loop.
  bool takeDebugToggle() {
    final pending = _debugTogglePending;
    _debugTogglePending = false;
    return pending;
  }

  /// Called by the 20 TPS game loop, never by a raw touch callback.
  void tick() {
    final target = player;
    if (target == null) return;
    joystick.consumeInput(target);
    final checker = collisionChecker;
    if (checker != null && (joystick.movementVelocity.x != 0 || joystick.movementVelocity.y != 0)) {
      const stepSeconds = 1.0 / 20.0;
      _candidateWorldPosition.setValues(
        target.worldPos.x + joystick.movementVelocity.x * stepSeconds,
        target.worldPos.y + joystick.movementVelocity.y * stepSeconds,
      );
      if (!checker.canWalkAt(_candidateWorldPosition)) {
        joystick.movementVelocity.setZero();
        target.state.isWalk = false;
        target.state.isIdle = true;
      }
    }
    if (takeDebugToggle() && DebugSwitch.instance.enableDebugPanel) {
      final panel = debugPanel;
      if (panel != null) {
        if (panel.visible) panel.close(); else panel.open();
      }
    }
    if (attackButton.takePendingPress()) {
      attackTimeline.start(target, AttackActionKind.normal);
    }
    attackTimeline.tick(1.0 / 20.0);
    // World taps and debug requests remain queued until their owning systems
    // explicitly consume them through takeWorldTap/takeDebugToggle.
  }

  void renderHud(ui.Canvas canvas) {
    joystick.render(canvas);
    attackButton.render(canvas);
    if (DebugSwitch.instance.enableDebugPanel) {
      debugButton.render(canvas);
      debugPanel?.render(canvas);
    }
  }
}

/// Camera-independent screen HUD, intended to be mounted in Camera.viewport.
class InputHud extends Component {
  InputHud(this.inputManager);

  final GameInputManager inputManager;
  double _width = 0;
  double _height = 0;

  @override
  void onGameResize(Vector2 size) {
    super.onGameResize(size);
    _width = size.x;
    _height = size.y;
    inputManager.layout(_width, _height);
    inputManager.debugPanel?.layout(_width, _height);
  }

  @override
  void render(ui.Canvas canvas) {
    super.render(canvas);
    inputManager.renderHud(canvas);
  }
}

/// Small reserved HUD toggle hit target; phase 9 supplies the actual panel.
class DebugToggleButton implements HotZone {
  final vm64.Vector2 center = vm64.Vector2.zero();
  static const double radius = 17;

  void layout(double width, double height) {
    center.setValues(width - 34, 34);
  }

  @override
  bool contains(vm64.Vector2 pos) {
    final dx = pos.x - center.x;
    final dy = pos.y - center.y;
    return dx * dx + dy * dy <= radius * radius;
  }

  void render(ui.Canvas canvas) {
    final paint = ui.Paint()..color = const ui.Color(0x99707070);
    final border = ui.Paint()
      ..color = const ui.Color(0xFFDADADA)
      ..style = ui.PaintingStyle.stroke
      ..strokeWidth = 1.5;
    canvas.drawCircle(ui.Offset(center.x, center.y), radius, paint);
    canvas.drawCircle(ui.Offset(center.x, center.y), radius, border);
  }
}
