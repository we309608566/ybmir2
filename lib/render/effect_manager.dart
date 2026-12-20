import 'dart:ui' as ui;

import 'package:flame/components.dart';

import 'renderable_entity.dart';

/// A time-limited render entity. Lifetime and dt are expressed in seconds.
class TimedEffect extends Component implements RenderableEntity {
  TimedEffect({
    required this.texture,
    required this.sourceRect,
    required this.worldPosition,
    required this.renderSize,
    required double lifetimeSeconds,
    this.renderOrderBias = 0,
    this.blendMode = ui.BlendMode.srcOver,
    this.rotation = 0,
    this.anchor = ui.Offset.zero,
  }) : _remainingSeconds = lifetimeSeconds {
    if (!lifetimeSeconds.isFinite || lifetimeSeconds <= 0) {
      throw ArgumentError.value(lifetimeSeconds, 'lifetimeSeconds');
    }
  }

  @override
  final ui.Image texture;
  @override
  final ui.Rect sourceRect;
  @override
  final ui.Offset worldPosition;
  @override
  final ui.Offset renderSize;
  @override
  final int renderOrderBias;
  @override
  final ui.BlendMode blendMode;
  @override
  final double rotation;
  @override
  final ui.Offset anchor;

  double _remainingSeconds;
  bool _expired = false;

  double get remainingSeconds => _remainingSeconds;
  bool get isExpired => _expired;

  @override
  RenderLayer get renderLayer => RenderLayer.effect;
  @override
  double get spriteHeight => renderSize.dy;
  @override
  double get ySortBase => worldPosition.dy + spriteHeight;
  @override
  bool get isVisible => !_expired;

  @override
  void update(double dt) {
    super.update(dt);
    if (_expired) return;
    if (!dt.isFinite || dt < 0) {
      throw ArgumentError.value(dt, 'dt', 'must be finite and >= 0 seconds');
    }
    _remainingSeconds -= dt;
    if (_remainingSeconds <= 0) {
      _remainingSeconds = 0;
      _expired = true;
      removeFromParent();
    }
  }
}

/// Flame-owned effect lifecycle. Adding/removing effects follows Component
/// lifecycle; [collectVisible] exposes the active renderables to SceneRenderer.
class EffectManager extends Component {
  final List<TimedEffect> _effects = <TimedEffect>[];

  int get effectCount => _effects.length;

  void addEffect(TimedEffect effect) {
    _effects.add(effect);
    add(effect);
  }

  void collectVisible(List<RenderableEntity> output) {
    for (final effect in _effects) {
      if (effect.isVisible) output.add(effect);
    }
    _effects.removeWhere((effect) => effect.isExpired);
  }

  @override
  void update(double dt) {
    super.update(dt);
    _effects.removeWhere((effect) => effect.isExpired);
  }

  @override
  void onRemove() {
    _effects.clear();
    super.onRemove();
  }
}
