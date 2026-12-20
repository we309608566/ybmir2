import 'dart:typed_data';

/// A decoded WIL frame shared by every consumer of the same source frame.
///
/// [rgbaData] is tightly packed RGBA8888 data (width * height * 4 bytes).
/// The resource manager owns the reference count and cache lifetime.
class WilFrame {
  WilFrame({
    required this.index,
    required this.width,
    required this.height,
    required this.rgbaData,
    this.refCount = 0,
    DateTime? lastAccessTime,
  }) : lastAccessTime = lastAccessTime ?? DateTime.now();

  final int index;
  final int width;
  final int height;
  final Uint8List rgbaData;

  int refCount;
  DateTime lastAccessTime;

  int get byteLength => rgbaData.lengthInBytes;

  @override
  String toString() =>
      'WilFrame(index: $index, size: ${width}x$height, refs: $refCount, bytes: $byteLength)';
}
