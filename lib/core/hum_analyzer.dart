import 'dart:ui' as ui;

import 'texture_cache.dart';
import 'wil_parser.dart';

/// Hum.wil 帧索引诊断器与已实测的待机/行走帧布局。
///
/// 当前采用用户真机诊断结果：每个方向占 8 个索引槽；
/// 待机从 0 开始（4 帧 + 4 空槽），行走从 80 开始（6 帧 + 2 空槽）。
/// 方向编号按项目约定 0下、1左下、2左、3左上、4上、5右上、6右、7右下。
/// 其他动作仍属于待源码/素材核验范围，不在本阶段用于动画播放。
class HumAnalyzer {
  HumAnalyzer._();

  static const int previewCount = 100;
  static const int columns = 8;
  static const int directionStride = 8;

  static const int idleBaseIndex = 0;
  static const int idleFrameCount = 4;
  static const int walkBaseIndex = 80;
  static const int walkFrameCount = 6;

  static const List<HumActionRange> knownHumanActions = <HumActionRange>[
    HumActionRange(name: '待机', start: idleBaseIndex, frames: idleFrameCount, skip: 4, frameTimeMs: 200),
    HumActionRange(name: '行走（实测首方向 #80-#85）', start: walkBaseIndex, frames: walkFrameCount, skip: 2, frameTimeMs: 90),
  ];

  /// 按 action + direction + frame 返回 Hum.wil 零基索引。
  /// frame 会按动作帧数取模，方向限制在 0..7。
  static int getFrameIndex(HumAction action, int direction, int frame) {
    final safeDirection = direction.clamp(0, 7).toInt();
    final frameCount = action == HumAction.idle ? idleFrameCount : walkFrameCount;
    final base = action == HumAction.idle ? idleBaseIndex : walkBaseIndex;
    final safeFrame = frame % frameCount;
    return base + safeDirection * directionStride + safeFrame;
  }

  /// 依次异步解码 Hum.wil[0..99]，避免一次性并发解码造成内存尖峰。
  static Future<List<HumFrameSample>> loadFirst100(WilParser parser) async {
    final count = parser.imageCount < previewCount
        ? parser.imageCount
        : previewCount;
    final samples = <HumFrameSample>[];

    for (var index = 0; index < count; index++) {
      final key = '${parser.path.split('/').last}#$index';
      final image = await TextureCache.instance.getOrLoad(
        key,
        () => parser.decodeImage(index),
      );
      samples.add(HumFrameSample(index: index, image: image));
    }
    return samples;
  }

  static int directionStart(HumActionRange action, int directionIndex) {
    return action.start + directionIndex * (action.frames + action.skip);
  }

  static String diagnosticSummary(WilParser parser) {
    final lines = <String>[
      '[HUM] imageCount=${parser.imageCount}; preview=0..${parser.imageCount < 100 ? parser.imageCount - 1 : 99}',
      '[HUM] verified-layout: base + direction * 8 + frame',
      '[HUM] idle: base=0, frames=4, stride=8',
      '[HUM] walk: base=80, frames=6, stride=8 (observed #80-#85)',
      '[HUM] direction order: 0下 1左下 2左 3左上 4上 5右上 6右 7右下（项目约定，需真机走向复核）',
      '[HUM][TODO] 其他动作、装备/衣服偏移仍待 Delphi Actor 源码及对应素材组核验。',
    ];
    return lines.join('\n');
  }
}

enum HumAction { idle, walk }

class HumActionRange {
  const HumActionRange({
    required this.name,
    required this.start,
    required this.frames,
    required this.skip,
    required this.frameTimeMs,
  });

  final String name;
  final int start;
  final int frames;
  final int skip;
  final int frameTimeMs;
}

class HumFrameSample {
  const HumFrameSample({required this.index, required this.image});

  final int index;
  final ui.Image? image;
}
