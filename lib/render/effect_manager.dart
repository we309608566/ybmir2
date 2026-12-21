import 'dart:ui' as ui;

import 'package:flame/components.dart';

import 'renderable_entity.dart';
import '../manager/game_logger.dart';

/// Pooled render entity. The position provider supports a moving host Actor.
class TimedEffect extends Component implements RenderableEntity {
  TimedEffect({
    required ui.Image texture,
    required ui.Rect sourceRect,
    required ui.Offset worldPosition,
    required ui.Offset renderSize,
    required double lifetimeSeconds,
    int renderOrderBias = 0,
    ui.BlendMode blendMode = ui.BlendMode.srcOver,
    double rotation = 0,
    ui.Offset anchor = ui.Offset.zero,
    ui.Offset Function()? positionProvider,
    void Function()? onExpired,
  }) : _worldPosition = worldPosition {
    reset(texture: texture, sourceRect: sourceRect, worldPosition: worldPosition,
      renderSize: renderSize, lifetimeSeconds: lifetimeSeconds,
      renderOrderBias: renderOrderBias, blendMode: blendMode, rotation: rotation,
      anchor: anchor, positionProvider: positionProvider, onExpired: onExpired);
  }

  late ui.Image texture;
  late ui.Rect sourceRect;
  ui.Offset _worldPosition;
  late ui.Offset renderSize;
  late int renderOrderBias;
  late ui.BlendMode blendMode;
  late double rotation;
  late ui.Offset anchor;
  ui.Offset Function()? positionProvider;
  void Function()? _onExpired;
  double _remainingSeconds = 0;
  bool _expired = false;
  bool _expiryNotified = false;

  @override
  ui.Offset get worldPosition => positionProvider?.call() ?? _worldPosition;
  double get remainingSeconds => _remainingSeconds;
  bool get isExpired => _expired;

  /// Reset an expired instance before returning it to the active component tree.
  void reset({
    required ui.Image texture,
    required ui.Rect sourceRect,
    required ui.Offset worldPosition,
    required ui.Offset renderSize,
    required double lifetimeSeconds,
    int renderOrderBias = 0,
    ui.BlendMode blendMode = ui.BlendMode.srcOver,
    double rotation = 0,
    ui.Offset anchor = ui.Offset.zero,
    ui.Offset Function()? positionProvider,
    void Function()? onExpired,
  }) {
    if (!lifetimeSeconds.isFinite || lifetimeSeconds <= 0) {
      throw ArgumentError.value(lifetimeSeconds, 'lifetimeSeconds');
    }
    this.texture = texture;
    this.sourceRect = sourceRect;
    _worldPosition = worldPosition;
    this.renderSize = renderSize;
    this.renderOrderBias = renderOrderBias;
    this.blendMode = blendMode;
    this.rotation = rotation;
    this.anchor = anchor;
    this.positionProvider = positionProvider;
    _onExpired = onExpired;
    _remainingSeconds = lifetimeSeconds;
    _expired = false;
    _expiryNotified = false;
  }

  @override
  RenderLayer get renderLayer => RenderLayer.effect;
  @override
  double get spriteHeight => renderSize.dy;
  @override
  double get ySortBase => worldPosition.dy + spriteHeight;
  @override
  bool get isVisible => !_expired;

  void releaseNow() {
    if (_expired) return;
    _expired = true;
    _remainingSeconds = 0;
    if (!_expiryNotified) {
      _expiryNotified = true;
      try { _onExpired?.call(); }
      catch (error, stack) { GameLogger.instance.error('Timed effect resource release failed', error, stack); }
    }
    removeFromParent();
  }

  @override
  void update(double dt) {
    super.update(dt);
    if (_expired) return;
    if (!dt.isFinite || dt < 0) return;
    _remainingSeconds -= dt;
    if (_remainingSeconds <= 0) {
      _remainingSeconds = 0;
      _expired = true;
      if (!_expiryNotified) {
        _expiryNotified = true;
        try { _onExpired?.call(); }
        catch (error, stack) { GameLogger.instance.error('Timed effect resource release failed', error, stack); }
      }
      removeFromParent();
    }
  }
}

/// Owns a reusable effect pool; expired effects release their frame references.
class EffectManager extends Component {
  final List<TimedEffect> _effects = <TimedEffect>[];
  final List<TimedEffect> _pool = <TimedEffect>[];

  int get effectCount => _effects.length;
  int get pooledEffectCount => _pool.length;

  TimedEffect obtainEffect({
    required ui.Image texture,
    required ui.Rect sourceRect,
    required ui.Offset worldPosition,
    required ui.Offset renderSize,
    required double lifetimeSeconds,
    int renderOrderBias = 0,
    ui.BlendMode blendMode = ui.BlendMode.srcOver,
    double rotation = 0,
    ui.Offset anchor = ui.Offset.zero,
    ui.Offset Function()? positionProvider,
    void Function()? onExpired,
  }) {
    late final TimedEffect effect;
    if (_pool.isNotEmpty) {
      effect = _pool.removeLast();
      effect.reset(texture: texture, sourceRect: sourceRect, worldPosition: worldPosition,
        renderSize: renderSize, lifetimeSeconds: lifetimeSeconds,
        renderOrderBias: renderOrderBias, blendMode: blendMode, rotation: rotation,
        anchor: anchor, positionProvider: positionProvider, onExpired: onExpired);
    } else {
      effect = TimedEffect(texture: texture, sourceRect: sourceRect, worldPosition: worldPosition,
        renderSize: renderSize, lifetimeSeconds: lifetimeSeconds,
        renderOrderBias: renderOrderBias, blendMode: blendMode, rotation: rotation,
        anchor: anchor, positionProvider: positionProvider, onExpired: onExpired);
    }
    addEffect(effect);
    return effect;
  }

  void addEffect(TimedEffect effect) {
    _effects.add(effect);
    add(effect);
  }

  void collectVisible(List<RenderableEntity> output) {
    for (final effect in _effects) {
      if (effect.isVisible) output.add(effect);
    }
  }

  @override
  void update(double dt) {
    super.update(dt);
    for (var i = _effects.length - 1; i >= 0; i--) {
      final effect = _effects[i];
      if (effect.isExpired) {
        _effects.removeAt(i);
        _pool.add(effect);
      }
    }
  }

  @override
  void onRemove() {
    for (final effect in _effects) { effect.releaseNow(); }
    _effects.clear();
    _pool.clear();
    super.onRemove();
  }
}
