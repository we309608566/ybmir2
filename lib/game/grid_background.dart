import 'package:flame/components.dart';
import 'package:flutter/painting.dart';

/// 传奇地图网格背景。
///
/// 对应原版传奇机制：地图逻辑格与客户端屏幕坐标的可视化辅助层。
/// 当前每格为 48x32 像素，用于验证画布坐标；并非最终地图瓦片渲染器。
class GridBackground extends PositionComponent {
  GridBackground()
      : super(
          position: Vector2.zero(),
          size: Vector2.zero(),
          priority: -100,
        );

  static const double cellWidth = 48;
  static const double cellHeight = 32;

  final Paint _gridPaint = Paint()
    ..color = const Color(0x557D7067)
    ..strokeWidth = 1;

  @override
  void render(Canvas canvas) {
    // 竖线：每 48 像素一格。
    for (double x = 0; x <= size.x; x += cellWidth) {
      canvas.drawLine(
        Offset(x, 0),
        Offset(x, size.y),
        _gridPaint,
      );
    }

    // 横线：每 32 像素一格。
    for (double y = 0; y <= size.y; y += cellHeight) {
      canvas.drawLine(
        Offset(0, y),
        Offset(size.x, y),
        _gridPaint,
      );
    }
  }
}
