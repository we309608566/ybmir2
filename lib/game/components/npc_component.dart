import 'dart:async';

import 'package:flame/components.dart';
import 'package:flame/events.dart';

/// Lua NPC 对话数据，和 Flutter UI 解耦。
class NpcDialogData {
  const NpcDialogData({
    required this.npcId,
    required this.text,
    required this.options,
  });

  final int npcId;
  final String text;
  final List<NpcDialogOption> options;

  factory NpcDialogData.fromLua(int npcId, dynamic value) {
    if (value is! Map) {
      return NpcDialogData(
        npcId: npcId,
        text: '这位 NPC 暂时没有可说的话。',
        options: const <NpcDialogOption>[],
      );
    }

    final rawOptions = value['options'];
    final options = <NpcDialogOption>[];
    if (rawOptions is List) {
      for (final item in rawOptions) {
        if (item is Map) {
          options.add(
            NpcDialogOption(
              text: item['text']?.toString() ?? '',
              action: item['action']?.toString() ?? 'close',
            ),
          );
        }
      }
    }
    return NpcDialogData(
      npcId: npcId,
      text: value['text']?.toString() ?? '',
      options: options,
    );
  }
}

class NpcDialogOption {
  const NpcDialogOption({required this.text, required this.action});

  final String text;
  final String action;
}

/// NPC 点击热区。NPC 的实际图像仍由 GamePainter 按 Y-Sort 绘制，
/// 本组件只负责接收点击，不创建实体渲染组件。
class NpcComponent extends PositionComponent with TapCallbacks {
  NpcComponent({
    required this.npcId,
    required this.onInteract,
  }) : super(
          size: Vector2(88, 88),
          position: Vector2.zero(),
          anchor: Anchor.center,
          priority: 105,
        );

  final int npcId;
  final Future<void> Function(int npcId) onInteract;

  /// 由游戏在初始化、窗口尺寸变化或相机移动时更新屏幕坐标。
  void setScreenPosition(double x, double y) {
    position.setValues(x, y);
  }

  @override
  void onTapDown(TapDownEvent event) {
    unawaited(onInteract(npcId));
  }
}
