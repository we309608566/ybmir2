import 'package:vector_math/vector_math_64.dart';

import 'actor.dart';
import 'actor_state.dart';

/// Player-specific actor data. Speeds remain per-instance, never global.
class PlayerActor extends Actor {
  PlayerActor({
    required int actorId,
    required Vector2 worldPos,
    Dir8 dir = Dir8.down,
    double moveSpeed = 60,
    double attackSpeed = 0.8,
    ActorState? state,
    this.playerName = '',
    this.isLocalPlayer = false,
  }) : super(
          actorId: actorId,
          worldPos: worldPos,
          dir: dir,
          moveSpeed: moveSpeed,
          attackSpeed: attackSpeed,
          state: state,
        );

  String playerName;
  bool isLocalPlayer;

  /// UI tuning must target this player instance's properties.
  void setMovementSpeeds({double? moveSpeed, double? attackSpeed}) {
    if (moveSpeed != null) {
      if (!moveSpeed.isFinite || moveSpeed < 0) {
        throw ArgumentError.value(moveSpeed, 'moveSpeed');
      }
      this.moveSpeed = moveSpeed;
    }
    if (attackSpeed != null) {
      if (!attackSpeed.isFinite || attackSpeed <= 0) {
        throw ArgumentError.value(attackSpeed, 'attackSpeed');
      }
      this.attackSpeed = attackSpeed;
    }
  }
}
