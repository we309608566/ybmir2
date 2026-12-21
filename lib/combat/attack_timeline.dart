import '../manager/game_logger.dart';
import '../world/actor.dart';
import '../world/actor_state.dart';

enum AttackActionKind { normal, heavy, strong, fireReady, spell }

class AttackActionTiming {
  const AttackActionTiming({required this.startFrame, required this.activeFrames, required this.skipFrames, required this.frameMilliseconds});
  final int startFrame, activeFrames, skipFrames, frameMilliseconds;
  /// Skip is the per-direction frame stride padding, not displayed frames.
  int get directionStride => activeFrames + skipFrames;
  int get totalFrames => activeFrames;
  double get totalSeconds => activeFrames * frameMilliseconds / 1000.0;
}

class AttackTimelineConfig {
  const AttackTimelineConfig({this.impactFrameIndex, this.effectFrameIndex});
  /// Set only after verifying the precise original frame index.
  final int? impactFrameIndex;
  final int? effectFrameIndex;
}

typedef AttackFrameCallback = void Function(Actor actor, int frameIndex);
typedef AttackEventCallback = void Function(Actor actor);

/// Human action timings copied from Delphi MirClient/Actor.pas HA.
class AttackTimeline {
  AttackTimeline({AttackTimelineConfig config = const AttackTimelineConfig(), this.onFrame, this.onImpact, this.onEffectTrigger}) : config = config;
  static const Map<AttackActionKind, AttackActionTiming> timings = {
    AttackActionKind.normal: AttackActionTiming(startFrame: 200, activeFrames: 6, skipFrames: 2, frameMilliseconds: 85),
    AttackActionKind.heavy: AttackActionTiming(startFrame: 264, activeFrames: 6, skipFrames: 2, frameMilliseconds: 90),
    AttackActionKind.strong: AttackActionTiming(startFrame: 328, activeFrames: 8, skipFrames: 0, frameMilliseconds: 70),
    AttackActionKind.fireReady: AttackActionTiming(startFrame: 192, activeFrames: 6, skipFrames: 4, frameMilliseconds: 70),
    AttackActionKind.spell: AttackActionTiming(startFrame: 392, activeFrames: 6, skipFrames: 2, frameMilliseconds: 60),
  };
  final AttackTimelineConfig config;
  final AttackFrameCallback? onFrame;
  final AttackEventCallback? onImpact, onEffectTrigger;
  Actor? _actor;
  AttackActionTiming? _timing;
  double _elapsed = 0;
  int _lastFrame = -1, _generation = 0;
  bool _impactFired = false, _effectFired = false;
  bool get isRunning => _actor != null;
  int get generation => _generation;
  double get elapsedSeconds => _elapsed;

  bool start(Actor actor, AttackActionKind kind, {bool interruptExisting = false}) {
    // Normal button presses obey cooldown. Explicit replacement may interrupt an active timeline.
    if (actor.state.isDead) return false;
    if (!actor.canAttack() && !interruptExisting) return false;
    final timing = timings[kind]!;
    if (timing.totalFrames <= 0 || timing.frameMilliseconds <= 0) {
      GameLogger.instance.warn('Invalid attack timing: $kind'); return false;
    }
    final previousActor = _actor;
    if (previousActor != null && !identical(previousActor, actor)) {
      previousActor.state.setActive(ActorStatus.attack, false);
    }
    _generation++;
    _actor = actor; _timing = timing; _elapsed = 0; _lastFrame = -1;
    _impactFired = false; _effectFired = false;
    final attackStateDuration = actor.attackSpeed < timing.totalSeconds ? actor.attackSpeed : timing.totalSeconds;
    actor.state.setActive(ActorStatus.attack, true, duration: attackStateDuration);
    actor.startAttackCooldown();
    _emitFrame(actor, 0);
    return true;
  }

  void tick(double dt) {
    if (!dt.isFinite || dt < 0) { GameLogger.instance.warn('AttackTimeline ignored invalid dt=$dt'); return; }
    final actor = _actor, timing = _timing;
    if (actor == null || timing == null) return;
    _elapsed += dt;
    final frame = (_elapsed * 1000 / timing.frameMilliseconds).floor().clamp(0, timing.totalFrames - 1).toInt();
    if (frame != _lastFrame) _emitFrame(actor, frame);
    final impact = config.impactFrameIndex;
    if (!_impactFired && impact != null && frame >= impact) {
      _impactFired = true;
      try { onImpact?.call(actor); }
      catch (error, stack) { GameLogger.instance.error('Attack impact callback failed', error, stack); }
    }
    final effect = config.effectFrameIndex;
    if (!_effectFired && effect != null && frame >= effect) {
      _effectFired = true;
      try { onEffectTrigger?.call(actor); }
      catch (error, stack) { GameLogger.instance.error('Attack effect callback failed', error, stack); }
    }
    if (_elapsed >= timing.totalSeconds) {
      actor.state.setActive(ActorStatus.attack, false);
      _actor = null; _timing = null;
    }
  }

  void cancel({bool clearActorState = true}) {
    if (clearActorState) _actor?.state.setActive(ActorStatus.attack, false);
    _actor = null; _timing = null; _elapsed = 0; _lastFrame = -1; _generation++;
  }
  void _emitFrame(Actor actor, int frame) {
    _lastFrame = frame;
    // Delphi Actor.pas: start + Dir * (frame + skip) + currentFrame.
    final absoluteFrame = _timing!.startFrame + actor.dir.index * _timing!.directionStride + frame;
    actor.animationFrameIndex = absoluteFrame;
    try { onFrame?.call(actor, absoluteFrame); }
    catch (error, stack) { GameLogger.instance.error('Attack frame callback failed', error, stack); }
  }
}
