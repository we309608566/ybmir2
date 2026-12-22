import 'package:flutter/widgets.dart';

import '../viewport/viewport_transform.dart';
import 'render_manager.dart';

/// Shared logical-canvas host for every game scene.
class GameCanvas extends StatelessWidget {
  const GameCanvas({
    required this.logicalCanvasSize,
    required this.renderManager,
    this.camera = const Camera(),
    this.onTap,
    this.backgroundColor = const Color(0xff000000),
    super.key,
  });

  final Size logicalCanvasSize;
  final RenderManager renderManager;
  final Camera camera;
  final ValueChanged<Offset>? onTap;
  final Color backgroundColor;

  @override
  Widget build(BuildContext context) {
    // GestureDetector.localPosition and the painter share this widget-local
    // coordinate space. SafeArea/window offsets belong to the parent layout;
    // applying MediaQuery.padding here would subtract them a second time.
    return LayoutBuilder(
      builder: (context, constraints) {
        final screenSize = Size(constraints.maxWidth, constraints.maxHeight);
        if (!screenSize.width.isFinite ||
            !screenSize.height.isFinite ||
            screenSize.width <= 0 ||
            screenSize.height <= 0) {
          return const SizedBox.shrink();
        }
        final transform = ViewportTransform.fit(
          screenSize: screenSize,
          logicalCanvasSize: logicalCanvasSize,
          safeInsets: EdgeInsets.zero,
        );
        return GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTapDown: onTap == null
              ? null
              : (details) {
                  final point = transform.screenToClient(details.localPosition);
                  final bounds = Rect.fromLTWH(
                    0, 0, logicalCanvasSize.width, logicalCanvasSize.height);
                  if (bounds.contains(point)) onTap!(point);
                },
          child: CustomPaint(
            size: Size.infinite,
            painter: _GameCanvasPainter(
              transform: transform,
              renderManager: renderManager,
              camera: camera,
              backgroundColor: backgroundColor,
            ),
          ),
        );
      },
    );
  }
}

class _GameCanvasPainter extends CustomPainter {
  const _GameCanvasPainter({
    required this.transform,
    required this.renderManager,
    required this.camera,
    required this.backgroundColor,
  });

  final ViewportTransform transform;
  final RenderManager renderManager;
  final Camera camera;
  final Color backgroundColor;

  @override
  void paint(Canvas canvas, Size size) {
    canvas.drawColor(backgroundColor, BlendMode.src);
    canvas.save();
    canvas.translate(transform.renderOrigin.dx, transform.renderOrigin.dy);
    canvas.scale(transform.scale);
    canvas.save();
    canvas.scale(camera.scale);
    canvas.translate(-camera.offset.dx, -camera.offset.dy);
    renderManager.render(canvas, camera, transform.logicalCanvasSize);
    canvas.restore();
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant _GameCanvasPainter oldDelegate) =>
      oldDelegate.transform != transform ||
      oldDelegate.renderManager != renderManager ||
      oldDelegate.camera != camera ||
      oldDelegate.backgroundColor != backgroundColor;
}
