import 'package:vector_math/vector_math_64.dart';

import 'actor.dart';
import 'actor_state.dart';

/// Player-specific actor data. Speeds remain per-instance, never global.
class PlayerActor extends Actor {
  PlayerActor({
    required super.actorId,
    required Vector2 worldPos,
    super.dir,
    super.moveSpeed,
    super.attackSpeed,
    super.state,
    this.playerName = '',
    this.isLocalPlayer = false,
  }) : super(worldPos: worldPos);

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
