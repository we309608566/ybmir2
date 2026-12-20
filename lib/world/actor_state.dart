/// Additive actor state flags. Multiple states may be active simultaneously.
enum ActorStatus { idle, walk, attack, hurt, dead }

class ActorState {
  bool isIdle = true;
  bool isWalk = false;
  bool isAttack = false;
  bool isHurt = false;
  bool isDead = false;

  double idleTimer = 0;
  double walkTimer = 0;
  double attackTimer = 0;
  double hurtTimer = 0;
  double deadTimer = 0;

  /// Decreases active state timers in seconds. Inactive timers are preserved.
  void tick(double dt) {
    if (!dt.isFinite || dt < 0) {
      throw ArgumentError.value(dt, 'dt', 'must be finite and >= 0 seconds');
    }
    if (isIdle && idleTimer > 0) idleTimer = _decrement(idleTimer, dt);
    if (isWalk && walkTimer > 0) walkTimer = _decrement(walkTimer, dt);
    if (isAttack) {
      if (attackTimer > 0) attackTimer = _decrement(attackTimer, dt);
      if (attackTimer <= 0) isAttack = false;
    }
    if (isHurt && hurtTimer > 0) hurtTimer = _decrement(hurtTimer, dt);
    if (isDead && deadTimer > 0) deadTimer = _decrement(deadTimer, dt);
  }

  /// Sets one flag without clearing any other active state.
  void setActive(ActorStatus status, bool active, {double duration = 0}) {
    if (!duration.isFinite || duration < 0) {
      throw ArgumentError.value(duration, 'duration', 'must be finite and >= 0 seconds');
    }
    switch (status) {
      case ActorStatus.idle:
        isIdle = active;
        if (active) idleTimer = duration;
      case ActorStatus.walk:
        isWalk = active;
        if (active) walkTimer = duration;
      case ActorStatus.attack:
        isAttack = active;
        if (active) attackTimer = duration;
      case ActorStatus.hurt:
        isHurt = active;
        if (active) hurtTimer = duration;
      case ActorStatus.dead:
        isDead = active;
        if (active) deadTimer = duration;
    }
  }

  /// Highest-priority active animation state: attack > hurt > walk > idle.
  ActorStatus get animationPriority {
    if (isAttack) return ActorStatus.attack;
    if (isHurt) return ActorStatus.hurt;
    if (isWalk) return ActorStatus.walk;
    return ActorStatus.idle;
  }

  double timerFor(ActorStatus status) {
    switch (status) {
      case ActorStatus.idle: return idleTimer;
      case ActorStatus.walk: return walkTimer;
      case ActorStatus.attack: return attackTimer;
      case ActorStatus.hurt: return hurtTimer;
      case ActorStatus.dead: return deadTimer;
    }
  }

  static double _decrement(double value, double dt) {
    final next = value - dt;
    return next > 0 ? next : 0;
  }
}
