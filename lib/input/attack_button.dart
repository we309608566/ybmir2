import 'dart:ui' as ui;

import 'package:vector_math/vector_math_64.dart';

import '../world/player_actor.dart';
import '../world/actor_state.dart';
import 'hot_zone.dart';

/// Screen-space attack control. Presses are queued and consumed by game tick.
class AttackButton implements HotZone {
  AttackButton({double radius = 38, double marginRight = 88, double marginBottom = 88})
      : radius = radius, marginRight = marginRight, marginBottom = marginBottom;

  final double radius;
  final double marginRight;
  final double marginBottom;
  final Vector2 center = Vector2.zero();
  bool _pendingPress = false;
  bool isPressed = false;

  void layout(double width, double height) {
    center.setValues(width - marginRight, height - marginBottom);
  }

  @override
  bool contains(Vector2 pos) {
    final dx = pos.x - center.x;
    final dy = pos.y - center.y;
    return dx * dx + dy * dy <= radius * radius;
  }

  void pointerDown() {
    isPressed = true;
    _pendingPress = true;
  }

  void pointerUp() => isPressed = false;

  /// Consume one queued press for an external attack timeline.
  bool takePendingPress() {
    final pending = _pendingPress;
    _pendingPress = false;
    return pending;
  }

  /// Called only from the fixed-rate game logic tick when no timeline is attached.
  void consumeInput(PlayerActor player) {
    if (!_pendingPress) return;
    _pendingPress = false;
    if (!player.canAttack()) return;
    player.startAttackCooldown();
    player.state.setActive(
      // Keep walk untouched: attack and walk are additive.
      // ActorState owns the timed attack flag.
      ActorStatus.attack,
      true,
      duration: player.attackSpeed,
    );
  }

  void render(ui.Canvas canvas) {
    final fill = ui.Paint()..color = isPressed
        ? const ui.Color(0xCCB34A32)
        : const ui.Color(0xAA8E3028);
    final stroke = ui.Paint()
      ..color = const ui.Color(0xFFE6B7A0)
      ..style = ui.PaintingStyle.stroke
      ..strokeWidth = 2;
    canvas.drawCircle(ui.Offset(center.x, center.y), radius, fill);
    canvas.drawCircle(ui.Offset(center.x, center.y), radius, stroke);
  }
}
