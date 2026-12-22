import 'dart:typed_data';
class WilFrame {
  const WilFrame({required this.bytes, required this.width, required this.height, this.hotX = 0, this.hotY = 0});
  final Uint8List bytes;
  final int width;
  final int height;
  final int hotX;
  final int hotY;
}
