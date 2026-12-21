import 'dart:typed_data';

/// Shared decoded WIL frame. hotX/hotY preserve the original px/py anchor.
class WilFrame {
  WilFrame({
    required this.index,
    required this.width,
    required this.height,
    required this.rgbaData,
    this.hotX = 0,
    this.hotY = 0,
    this.refCount = 0,
    DateTime? lastAccessTime,
  }) : lastAccessTime = lastAccessTime ?? DateTime.now();

  final int index, width, height;
  final Uint8List rgbaData;
  final int hotX, hotY;
  int refCount;
  DateTime lastAccessTime;
  int get byteLength => rgbaData.lengthInBytes;

  @override
  String toString() => 'WilFrame(index: $index, size: ${width}x$height, hot: ($hotX,$hotY), refs: $refCount, bytes: $byteLength)';
}
