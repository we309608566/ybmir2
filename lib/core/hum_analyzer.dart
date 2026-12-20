import 'dart:ui' as ui;

import 'texture_cache.dart';
import 'wil_parser.dart';

/// Hum.wil 帧索引诊断器。
///
/// 只负责读取前 100 张并返回真实 ui.Image，不推断方向顺序或动作公式。
/// 图像生命周期由 TextureCache 统一管理。
class HumAnalyzer {
  HumAnalyzer._();

  static const int previewCount = 100;
  static const int columns = 8;

  static const List<HumActionRange> knownHumanActions = <HumActionRange>[
    HumActionRange(name: '待机', start: 0, frames: 4, skip: 4, frameTimeMs: 200),
    HumActionRange(name: '行走', start: 64, frames: 6, skip: 2, frameTimeMs: 90),
    HumActionRange(name: '跑步', start: 128, frames: 6, skip: 2, frameTimeMs: 120),
    HumActionRange(name: '战斗姿态', start: 192, frames: 1, skip: 0, frameTimeMs: 200),
    HumActionRange(name: '普通攻击', start: 200, frames: 6, skip: 2, frameTimeMs: 85),
    HumActionRange(name: '重击', start: 264, frames: 6, skip: 2, frameTimeMs: 90),
    HumActionRange(name: '大攻击', start: 328, frames: 8, skip: 0, frameTimeMs: 70),
    HumActionRange(name: '施法', start: 392, frames: 6, skip: 2, frameTimeMs: 60),
    HumActionRange(name: '坐下', start: 456, frames: 2, skip: 0, frameTimeMs: 300),
    HumActionRange(name: '受击', start: 472, frames: 3, skip: 5, frameTimeMs: 70),
    HumActionRange(name: '死亡', start: 536, frames: 4, skip: 4, frameTimeMs: 120),
  ];

  /// 依次异步解码 Hum.wil[0..99]，避免一次性并发解码造成内存尖峰。
  static Future<List<HumFrameSample>> loadFirst100(WilParser parser) async {
    final count = parser.imageCount < previewCount
        ? parser.imageCount
        : previewCount;
    final samples = <HumFrameSample>[];

    for (var index = 0; index < count; index++) {
      final key = 'Hum.wil#$index';
      final image = await TextureCache.instance.getOrLoad(
        key,
        () => parser.decodeImage(index),
      );
      samples.add(HumFrameSample(index: index, image: image));
    }

    return samples;
  }

  /// 按 Delphi TActionInfo 的真实布局计算单方向起始索引。
  /// directionIndex 的具体语义顺序仍需通过资源图和方向枚举核对。
  static int directionStart(HumActionRange action, int directionIndex) {
    return action.start + directionIndex * (action.frames + action.skip);
  }

  static String diagnosticSummary(WilParser parser) {
    final lines = <String>[
      '[HUM] imageCount=${parser.imageCount}; preview=0..${parser.imageCount < 100 ? parser.imageCount - 1 : 99}',
      '[HUM] layout: directionStart = action.start + direction * (frame + skip)',
    ];
    for (final action in knownHumanActions) {
      lines.add('[HUM] ${action.name}: start=${action.start}, '
          'frame=${action.frames}, skip=${action.skip}, '
          'stride=${action.frames + action.skip}, '
          'ftime=${action.frameTimeMs}ms');
    }
    lines.add('[HUM][TODO] 方向编号语义及男女/衣服/武器偏移，须继续核对 Actor.pas 与实物帧图。');
    return lines.join('\n');
  }
}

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
