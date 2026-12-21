import 'dart:ui' as ui;
import 'package:flame/components.dart';
import '../manager/game_logger.dart';
import '../render/effect_manager.dart';
import '../resource/resource_manager.dart';
import '../resource/wil_frame.dart';
import '../world/actor.dart';

/// Binds an effect to the host body's WIL hotspot; resource ref is released on expiry.
class SkillEffectBinder {
  SkillEffectBinder({required this.resourceManager, required this.effectManager, this.onWarning});
  final ResourceManager resourceManager;
  final EffectManager effectManager;
  final void Function(String message)? onWarning;

  TimedEffect? bindAssassinationEffect({
    required Actor host, required WilFrame effectFrame, required ui.Image texture,
    required ui.Rect sourceRect, required double lifetimeSeconds, double scale = 1,
    ui.BlendMode blendMode = ui.BlendMode.srcOver,
  }) {
    final body = host.bodyFrame;
    if (body == null || !scale.isFinite || scale <= 0 || !lifetimeSeconds.isFinite || lifetimeSeconds <= 0) {
      _warn('Assassination effect skipped: missing body frame or invalid dimensions');
      resourceManager.releaseWilFrame(effectFrame);
      return null;
    }
    // WIL px/py are the source hotspot offsets. Keep a live position provider
    // so the effect follows the host even while it is moving.
    final hotX = body.hotX.toDouble() * scale;
    final hotY = body.hotY.toDouble() * scale;
    final position = () => ui.Offset(host.worldPos.x - hotX, host.worldPos.y - hotY);
    return effectManager.obtainEffect(
      texture: texture, sourceRect: sourceRect, worldPosition: position(),
      positionProvider: position, renderSize: ui.Offset(effectFrame.width * scale, effectFrame.height * scale),
      lifetimeSeconds: lifetimeSeconds, blendMode: blendMode,
      onExpired: () => resourceManager.releaseWilFrame(effectFrame),
    );
  }

  void _warn(String message) { GameLogger.instance.warn(message); onWarning?.call(message); }
}
