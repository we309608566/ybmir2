import 'dart:math' as math;

import 'package:vector_math/vector_math_64.dart';

import '../resource/wil_frame.dart';
import 'actor_state.dart';

/// Fixed legacy direction order: down, down-left, left, left-up,
/// up, up-right, right, right-down.
enum Dir8 { down, downLeft, left, upLeft, up, upRight, right, downRight }

abstract class Actor {
  Actor({
    required this.actorId,
    required Vector2 worldPos,
    this.dir = Dir8.down,
    this.moveSpeed = 60,
    this.attackSpeed = 0.8,
    ActorState? state,
  }) : worldPos = worldPos.clone(),
       state = state ?? ActorState() {
    if (!moveSpeed.isFinite || moveSpeed < 0) {
      throw ArgumentError.value(moveSpeed, 'moveSpeed');
    }
    if (!attackSpeed.isFinite || attackSpeed <= 0) {
      throw ArgumentError.value(attackSpeed, 'attackSpeed');
    }
  }

  final int actorId;
  final Vector2 worldPos;
  Dir8 dir;
  final ActorState state;
  double moveSpeed;
  double attackSpeed;
  double attackCooldownTimer = 0;
  WilFrame? bodyFrame;
  /// Current absolute WIL frame selected by the animation driver, if known.
  int? animationFrameIndex;

  /// Set by SpaceHashGrid's observer-relative activity refresh.
  bool lowFreqUpdate = false;

  /// Tick uses seconds. Low-frequency actors keep positional updates elsewhere,
  /// but skip local animation advancement.
  void tick(double dt) {
    if (!dt.isFinite || dt < 0) {
      throw ArgumentError.value(dt, 'dt', 'must be finite and >= 0 seconds');
    }
    state.tick(dt);
    if (attackCooldownTimer > 0) {
      final remaining = attackCooldownTimer - dt;
      attackCooldownTimer = remaining > 0 ? remaining : 0;
    }
    if (!lowFreqUpdate) {
      updateAnimation(dt);
    }
  }

  /// Animation hook for a later animation driver; deliberately no rendering here.
  void updateAnimation(double dt) {}

  void setDirectionByVector(Vector2 delta) {
    if (delta.x == 0 && delta.y == 0) return;
    // Screen/world Y grows down. Angle is measured clockwise from down.
    final angle = math.atan2(delta.x, delta.y);
    final eighthTurns = (-angle / (math.pi / 4)).round();
    final index = (eighthTurns % 8 + 8) % 8;
    dir = Dir8.values[index];
  }

  bool canAttack() => attackCooldownTimer <= 0 && !state.isDead;

  /// Starts the instance-specific cooldown, in seconds.
  void startAttackCooldown() {
    attackCooldownTimer = attackSpeed;
  }
}
