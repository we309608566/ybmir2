import 'dart:ui' as ui;

import 'package:flame/components.dart';
import 'package:vector_math/vector_math.dart' as vm;
import 'package:vector_math/vector_math_64.dart';

import '../world/player_actor.dart';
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
  final Vector2 _pointerPosition = Vector2.zero();
  HotZone? _capturedZone;
  bool _worldTapPending = false;
  bool _debugTogglePending = false;
  PlayerActor? player;

  void attach(PlayerActor target) {
    player = target;
    hierarchy
      ..remove(joystick, TouchLayer.uiButton)
      ..remove(attackButton, TouchLayer.uiButton)
      ..remove(debugButton, TouchLayer.uiButton)
      ..add(joystick, TouchLayer.uiButton)
      ..add(attackButton, TouchLayer.uiButton)
      ..add(debugButton, TouchLayer.uiButton);
  }

  void layout(double width, double height) {
    joystick.layout(width, height);
    attackButton.layout(width, height);
    debugButton.layout(width, height);
  }

  void onTapDown(Vector2 position) {
    _pointerPosition.setFrom(position);
    final zone = hierarchy.hitTestZone(_pointerPosition);
    if (zone == null) {
      _worldTapPending = true;
      return;
    }
    if (!hierarchy.isUiZone(zone)) return;
    _capturedZone = zone;
    if (identical(zone, joystick)) joystick.pointerDown(_pointerPosition);
    if (identical(zone, attackButton)) attackButton.pointerDown();
    if (identical(zone, debugButton)) queueDebugToggle();
  }

  void onTapMove(Vector2 position) {
    _pointerPosition.setFrom(position);
    final zone = _capturedZone;
    if (identical(zone, joystick)) joystick.pointerMove(_pointerPosition);
  }

  void onTapUp() {
    final zone = _capturedZone;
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
    attackButton.consumeInput(target);
    // Reserved branches are deliberately consumed without world movement,
    // debug panel construction, network calls or resource work.
    _worldTapPending = false;
    _debugTogglePending = false;
  }

  void renderHud(ui.Canvas canvas) {
    joystick.render(canvas);
    attackButton.render(canvas);
    debugButton.render(canvas);
  }
}

/// Camera-independent screen HUD, intended to be mounted in Camera.viewport.
class InputHud extends Component {
  InputHud(this.inputManager);

  final GameInputManager inputManager;
  double _width = 0;
  double _height = 0;

  @override
  void onGameResize(vm.Vector2 size) {
    super.onGameResize(size);
    _width = size.x;
    _height = size.y;
    inputManager.layout(_width, _height);
  }

  @override
  void render(ui.Canvas canvas) {
    super.render(canvas);
    inputManager.renderHud(canvas);
  }
}

/// Small reserved HUD toggle hit target; phase 9 supplies the actual panel.
class DebugToggleButton implements HotZone {
  final Vector2 center = Vector2.zero();
  static const double radius = 17;

  void layout(double width, double height) {
    center.setValues(width - 34, 34);
  }

  @override
  bool contains(Vector2 pos) {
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
