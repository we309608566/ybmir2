import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:vector_math/vector_math_64.dart';

import '../world/player_actor.dart';
import 'hot_zone.dart';

/// Fixed-screen joystick. Pointer callbacks only update pending values;
/// PlayerActor state is changed when [consumeInput] is called by the logic tick.
class VirtualJoystick implements HotZone {
  VirtualJoystick({
    double radius = 58,
    double marginLeft = 92,
    double marginBottom = 92,
  }) : radius = radius,
       marginLeft = marginLeft,
       marginBottom = marginBottom;

  final double radius;
  final double marginLeft;
  final double marginBottom;
  final Vector2 baseCenter = Vector2.zero();
  final Vector2 knobCenter = Vector2.zero();
  final Vector2 output = Vector2.zero();
  /// Normalized input scaled by this player's instance moveSpeed (px/second).
  final Vector2 movementVelocity = Vector2.zero();
  final Vector2 _pending = Vector2.zero();
  bool _hasPending = false;
  bool _active = false;

  void layout(double width, double height) {
    baseCenter.setValues(marginLeft, height - marginBottom);
    if (!_active) knobCenter.setFrom(baseCenter);
  }

  @override
  bool contains(Vector2 pos) {
    final dx = pos.x - baseCenter.x;
    final dy = pos.y - baseCenter.y;
    return dx * dx + dy * dy <= radius * radius;
  }

  void pointerDown(Vector2 pos) {
    _active = true;
    pointerMove(pos);
  }

  void pointerMove(Vector2 pos) {
    if (!_active) return;
    final dx = pos.x - baseCenter.x;
    final dy = pos.y - baseCenter.y;
    final distance = math.sqrt(dx * dx + dy * dy);
    final scale = distance > radius && distance > 0 ? radius / distance : 1.0;
    knobCenter.setValues(baseCenter.x + dx * scale, baseCenter.y + dy * scale);
    _pending.setValues(
      (knobCenter.x - baseCenter.x) / radius,
      (knobCenter.y - baseCenter.y) / radius,
    );
    _hasPending = true;
  }

  void pointerUp() {
    _active = false;
    knobCenter.setFrom(baseCenter);
    _pending.setZero();
    _hasPending = true;
  }

  /// Called only from the fixed-rate game logic tick.
  void consumeInput(PlayerActor player) {
    if (!_hasPending) return;
    output.setFrom(_pending);
    movementVelocity.setFrom(output);
    movementVelocity.scale(player.moveSpeed);
    _hasPending = false;
    if (output.x == 0 && output.y == 0) {
      player.state.isWalk = false;
      player.state.isIdle = true;
      return;
    }
    player.setDirectionByVector(output);
    player.state.isWalk = true;
    player.state.isIdle = false;
    // Position integration belongs to the world tick, not the joystick.
  }

  void render(ui.Canvas canvas) {
    final basePaint = ui.Paint()..color = const ui.Color(0x66505050);
    final rimPaint = ui.Paint()
      ..color = const ui.Color(0xAAE0E0E0)
      ..style = ui.PaintingStyle.stroke
      ..strokeWidth = 2;
    final knobPaint = ui.Paint()..color = const ui.Color(0xBBD0D0D0);
    canvas.drawCircle(ui.Offset(baseCenter.x, baseCenter.y), radius, basePaint);
    canvas.drawCircle(ui.Offset(baseCenter.x, baseCenter.y), radius, rimPaint);
    canvas.drawCircle(ui.Offset(knobCenter.x, knobCenter.y), radius * 0.38, knobPaint);
  }
}
