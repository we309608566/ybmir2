import 'dart:ui';
import 'layer_base.dart';
import 'layers.dart';
import 'viewport_transform.dart';
class Renderer {
  final ViewportTransform viewport = ViewportTransform();
  final List<RenderLayer> layers = [];
  void setupLayers() { layers..clear()..add(BackgroundLayer())..add(GameUILayer())..add(ControlLayer())..add(DebugOverlayLayer()); }
  void tick(double dt) { for (final layer in layers) { layer.tick(dt); } }
  void render(Canvas canvas) { for (final layer in layers) { if (layer.visible) layer.render(canvas, viewport); } }
  void dispose() { layers.clear(); }
}
