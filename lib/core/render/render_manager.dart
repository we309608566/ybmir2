import 'package:flutter/widgets.dart';

abstract interface class RenderLayer {
  void draw(Canvas canvas, Camera camera, Size size);
}

class Camera {
  const Camera({this.offset = Offset.zero, this.scale = 1});
  final Offset offset;
  final double scale;
}

class RenderManager {
  RenderManager(this.layers);
  final List<RenderLayer> layers;

  void render(Canvas canvas, Camera camera, Size size) {
    for (final layer in layers) {
      layer.draw(canvas, camera, size);
    }
  }
}

class GridTestLayer implements RenderLayer {
  const GridTestLayer();
  @override
  void draw(Canvas canvas, Camera camera, Size size) {
    final background = Paint()..color = const Color(0xff27332a);
    canvas.drawRect(Offset.zero & size, background);
    final grid = Paint()..color = const Color(0xff465344)..strokeWidth = 1;
    for (double x = 0; x < size.width; x += 48) {
      canvas.drawLine(Offset(x, 0), Offset(x, size.height), grid);
    }
    for (double y = 0; y < size.height; y += 32) {
      canvas.drawLine(Offset(0, y), Offset(size.width, y), grid);
    }
  }
}

class EmptyRenderLayer implements RenderLayer {
  const EmptyRenderLayer();
  @override
  void draw(Canvas canvas, Camera camera, Size size) {}
}

/// The list order is the mandated bottom-to-top order.
RenderManager createStageOneRenderManager() => RenderManager(const [
  GridTestLayer(), // MapLayer test surface
  EmptyRenderLayer(), // EntityLayer
  EmptyRenderLayer(), // EffectLayer
  EmptyRenderLayer(), // UiLayer
  EmptyRenderLayer(), // ControlOverlayLayer (native overlay remains separate)
]);
