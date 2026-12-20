import 'dart:typed_data';

import 'wil_frame.dart';

/// Parsed WIL metadata. Pixel payloads are decoded lazily by ResourceManager.
class WilFile {
  WilFile({
    required this.wilPath,
    required this.totalFrameCount,
    required this.frameOffsetTable,
    required this.fileLength,
    required this.colorCount,
    required this.palette,
    required this.version,
    required this.paletteOffset,
    this.wixPath,
    this.isResident = false,
  }) : frameCache = <int, WilFrame?>{};

  final String wilPath;
  final int totalFrameCount;
  final List<int> frameOffsetTable;

  /// Per-file frame references; values are shared with the global resource pools.
  final Map<int, WilFrame?> frameCache;

  final int fileLength;
  final int colorCount;
  final Uint8List palette;
  final int version;
  final int paletteOffset;
  final String? wixPath;

  /// Resident files are never removed by the temporary LRU.
  bool isResident;

  bool get isValid =>
      totalFrameCount > 0 && frameOffsetTable.length == totalFrameCount;

  @override
  String toString() =>
      'WilFile($wilPath, frames: $totalFrameCount, version: $version, colorCount: $colorCount)';
}
