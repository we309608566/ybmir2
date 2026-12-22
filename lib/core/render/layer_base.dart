import 'dart:ui';
import 'viewport_transform.dart';
abstract class RenderLayer {
  RenderLayer(this.name);
  final String name;
  bool visible = true;
  void tick(double dt) {}
  void render(Canvas canvas, ViewportTransform viewport) {}
  bool hitTest(Offset position) => false;
}
