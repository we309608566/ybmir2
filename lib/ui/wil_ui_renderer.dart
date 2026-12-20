import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flutter/material.dart';

import '../core/wil_loader.dart';
import 'hit_area_system.dart';

/// 仅绘制原版 WIL 静态素材，不绘制按钮、边框、文字或特效。
class WilUiRenderer extends CustomPainter {
  WilUiRenderer({
    required this.wilLoader,
    required this.designSize,
    this.backgroundIndex = 0,
    this.staticImageIndices = const <int>[],
    this.revision = 0,
  });

  final WilLoader wilLoader;
  final Size designSize;
  final int backgroundIndex;
  final List<int> staticImageIndices;
  final int revision;

  static final Paint _imagePaint = Paint()
    ..filterQuality = FilterQuality.low;

  /// 以设计分辨率坐标返回命中的 actionId。
  String? actionAt(Offset position) =>
      LoginSceneHitAreas.hitTest(position);

  @override
  void paint(Canvas canvas, Size size) {
    final scale = math.min(
      size.width / designSize.width,
      size.height / designSize.height,
    );
    final dx = (size.width - designSize.width * scale) / 2;
    final dy = (size.height - designSize.height * scale) / 2;

    canvas.save();
    canvas.translate(dx, dy);
    canvas.scale(scale, scale);

    final background = wilLoader.getImage(backgroundIndex);
    if (background != null) {
      canvas.drawImageRect(
        background,
        ui.Rect.fromLTWH(
          0,
          0,
          background.width.toDouble(),
          background.height.toDouble(),
        ),
        ui.Rect.fromLTWH(
          0,
          0,
          designSize.width,
          designSize.height,
        ),
        _imagePaint,
      );
    }

    // 可选静态素材（例如原版 Logo/面板），只绘制素材本身。
    // 不把按钮图片放在这里；按钮只由透明 HitArea 响应点击。
    for (final index in staticImageIndices) {
      final image = wilLoader.getImage(index);
      if (image == null) continue;
      canvas.drawImage(
        image,
        Offset.zero,
        _imagePaint,
      );
    }
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant WilUiRenderer oldDelegate) =>
      !identical(wilLoader, oldDelegate.wilLoader) ||
      designSize != oldDelegate.designSize ||
      backgroundIndex != oldDelegate.backgroundIndex ||
      revision != oldDelegate.revision ||
      !identical(staticImageIndices, oldDelegate.staticImageIndices);
}
