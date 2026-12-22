import 'dart:ui';
class ViewportTransform {
  double scale = 1;
  Offset offset = Offset.zero;
  Offset clientToScreen(Offset value) => value * scale + offset;
  Offset screenToClient(Offset value) => (value - offset) / scale;
}
