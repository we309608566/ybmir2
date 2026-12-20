import 'package:flutter/painting.dart';

import '../game/texture_cache.dart';

/// 单个播放中的原版技能特效数据，不是绘图图形。
class EffectEntity {
  EffectEntity({
    required this.x,
    required this.y,
    required this.direction,
    required this.firstFrame,
    required this.frameCount,
    required this.frameDuration,
  });

  double x;
  double y;
  int direction;
  int firstFrame;
  int frameCount;
  double frameDuration;
  double elapsed = 0;
  int frame = 0;
  bool active = false;

  int get spriteIndex => firstFrame + frame;
}

/// Magic.wil 序列帧播放器。只选择并绘制 WIL 图片，不创建代码特效。
class EffectPlayer {
  EffectPlayer({
    required this.textures,
    this.assassinationFirstFrame = 100,
    this.assassinationFrameCount = 16,
    this.frameDuration = 0.055,
  }) : entity = EffectEntity(
          x: 0,
          y: 0,
          direction: 0,
          firstFrame: assassinationFirstFrame,
          frameCount: assassinationFrameCount,
          frameDuration: frameDuration,
        );

  final TextureCache textures;
  static final Paint _effectPaint = Paint()..filterQuality = FilterQuality.low;

  final int assassinationFirstFrame;
  final int assassinationFrameCount;
  final double frameDuration;
  final EffectEntity entity;

  bool get isPlaying => entity.active;
  int get currentFrameIndex => entity.spriteIndex;

  Future<void> preload() async {
    final end = assassinationFirstFrame + assassinationFrameCount;
    for (var index = assassinationFirstFrame; index < end; index++) {
      if (textures.infoAt(index) != null) {
        await textures.preload(index);
      }
    }
  }

  /// 在角色前方生成刺杀序列帧。方向使用原版八方向编号。
  void playAssassination({
    required double playerX,
    required double playerY,
    required int direction,
  }) {
    entity
      ..direction = direction & 7
      ..x = playerX
      ..y = playerY
      ..firstFrame = assassinationFirstFrame
      ..frameCount = assassinationFrameCount
      ..frameDuration = frameDuration
      ..elapsed = 0
      ..frame = 0
      ..active = true;

    switch (entity.direction) {
      case 0:
        entity.y -= 1;
        break;
      case 1:
        entity
          ..x += 0.7
          ..y -= 0.7;
        break;
      case 2:
        entity.x += 1;
        break;
      case 3:
        entity
          ..x += 0.7
          ..y += 0.7;
        break;
      case 4:
        entity.y += 1;
        break;
      case 5:
        entity
          ..x -= 0.7
          ..y += 0.7;
        break;
      case 6:
        entity.x -= 1;
        break;
      case 7:
        entity
          ..x -= 0.7
          ..y -= 0.7;
        break;
    }
  }

  void update(double dt) {
    if (!entity.active) return;
    entity.elapsed += dt;
    final duration = entity.frameDuration;
    if (duration <= 0) {
      entity.active = false;
      return;
    }
    final nextFrame = (entity.elapsed / duration).floor();
    if (nextFrame >= entity.frameCount) {
      entity
        ..active = false
        ..frame = entity.frameCount - 1;
      return;
    }
    entity.frame = nextFrame;
  }

  /// 绘制当前 WIL 帧；坐标由调用者换算为世界像素坐标。
  void paint(Canvas canvas, double worldPixelX, double worldPixelY) {
    if (!entity.active) return;
    final info = textures.infoAt(entity.spriteIndex);
    final image = textures.imageAt(entity.spriteIndex);
    if (info == null || image == null) return;
    canvas.save();
    canvas.translate(
      worldPixelX - info.px,
      worldPixelY - info.py,
    );
    canvas.drawImage(image, Offset.zero, _effectPaint);
    canvas.restore();
  }
}
