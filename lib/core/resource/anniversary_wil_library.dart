import 'dart:io';
import 'dart:typed_data';
import 'dart:ui';

/// Strict reader for the ten-anniversary #ILIB/#INDX WIL/WIX pair.
///
/// Layout and pixel rules mirror the anniversary Android reader and MirGo.
/// Header recognition alone is not treated as a decoded frame.
class AnniversaryWilLibrary {
  AnniversaryWilLibrary._({
    required this.wilFile,
    required this.imageCount,
    required this.colorCount,
    required this.btVersion,
    required this.palette,
    required this.offsets,
  });

  static const int _paletteOffset = 56;
  static const int _dataStart = 1080;
  static const int _wixTableOffset = 48;
  static const int _maxImages = 100000;
  static const int _maxDimension = 4096;

  final File wilFile;
  final int imageCount;
  final int colorCount;
  final int btVersion;
  final Uint32List offsets;
  final Uint32List palette;

  /// Structured log line for the resource diagnostics overlay.
  String get diagnostic =>
      'formatBranch=#ILIB/#INDX file=${wilFile.path} frameCount=$imageCount indexCount=${offsets.length}';

  static Future<AnniversaryWilLibrary> open({
    required File wilFile,
    required File wixFile,
  }) async {
    if (!await wilFile.exists() || !await wixFile.exists()) {
      throw const FormatException('WIL/WIX 文件对不存在');
    }
    final wilLength = await wilFile.length();
    if (wilLength < _dataStart) {
      throw const FormatException('十周年 WIL 文件短于固定头和调色板');
    }

    final raf = await wilFile.open();
    late final Uint8List wilHeader;
    try {
      wilHeader = await raf.read(_dataStart);
    } finally {
      await raf.close();
    }
    if (wilHeader.length != _dataStart ||
        String.fromCharCodes(wilHeader.sublist(0, 5)) != '#ILIB') {
      throw const FormatException('WIL 格式分支不匹配：需要 #ILIB');
    }

    final wd = ByteData.sublistView(wilHeader);
    final versionFlag = wd.getInt32(40, Endian.little);
    final count = wd.getInt32(44, Endian.little);
    final colors = wd.getInt32(48, Endian.little);
    final paletteSize = wd.getInt32(52, Endian.little);
    if (count <= 0 || count > _maxImages) {
      throw FormatException('非法 WIL frame count: $count');
    }
    if (colors <= 0 || colors > 65536 || paletteSize < 0) {
      throw FormatException('非法 WIL colorCount/paletteSize: $colors/$paletteSize');
    }
    final palette = Uint32List(256);
    for (var i = 0; i < 256; i++) {
      final p = _paletteOffset + i * 4;
      final b = wilHeader[p];
      final g = wilHeader[p + 1];
      final r = wilHeader[p + 2];
      palette[i] = ((i == 0 ? 0 : 255) << 24) | (r << 16) | (g << 8) | b;
    }

    final wixBytes = await wixFile.readAsBytes();
    if (wixBytes.length < _wixTableOffset ||
        String.fromCharCodes(wixBytes.sublist(0, 5)) != '#INDX') {
      throw const FormatException('WIX 格式分支不匹配：需要 #INDX');
    }
    final xd = ByteData.sublistView(wixBytes);
    final indexCount = xd.getInt32(44, Endian.little);
    if (indexCount != count) {
      throw FormatException('WIX/WIL frame count 不一致：WIX=$indexCount WIL=$count');
    }
    final tableEnd = _wixTableOffset + indexCount * 4;
    if (indexCount <= 0 || tableEnd > wixBytes.length) {
      throw const FormatException('WIX offset table 截断或数量非法');
    }
    final offsets = Uint32List(indexCount);
    for (var i = 0; i < indexCount; i++) {
      offsets[i] = xd.getUint32(_wixTableOffset + i * 4, Endian.little);
      final offset = offsets[i];
      if (offset == 0) continue; // Empty slot in the original index.
      final recordHeader = versionFlag == 0 ? 12 : 8;
      if (offset < _dataStart || offset + recordHeader > wilLength) {
        throw FormatException('WIL offset 越界：frame=$i offset=$offset');
      }
    }

    return AnniversaryWilLibrary._(
      wilFile: wilFile,
      imageCount: count,
      colorCount: colors,
      btVersion: versionFlag == 0 ? 0 : 1,
      palette: palette,
      offsets: offsets,
    );
  }

  Future<AnniversaryWilFrame?> decodeFrame(int index) async {
    if (index < 0 || index >= imageCount) {
      throw RangeError.index(index, offsets, 'index');
    }
    final offset = offsets[index];
    if (offset == 0) return null;

    final recordHeaderSize = btVersion == 0 ? 12 : 8;
    final raf = await wilFile.open();
    try {
      await raf.setPosition(offset);
      final record = await raf.read(recordHeaderSize);
      if (record.length != recordHeaderSize) {
        throw FormatException('frame=$index 记录头不完整');
      }
      final rd = ByteData.sublistView(record);
      final width = rd.getInt16(0, Endian.little);
      final height = rd.getInt16(2, Endian.little);
      final hotX = rd.getInt16(4, Endian.little);
      final hotY = rd.getInt16(6, Endian.little);
      if (width <= 0 || width > _maxDimension ||
          height <= 0 || height > _maxDimension) {
        throw FormatException('frame=$index 尺寸非法：${width}x$height');
      }

      final bytesPerPixel = colorCount > 256 ? 2 : 1;
      final rowStride = (((width * bytesPerPixel * 8 + 31) ~/ 32) * 4);
      final pixelBytes = rowStride * height;
      final fileLength = await raf.length();
      final pixelOffset = offset + recordHeaderSize;
      if (pixelOffset + pixelBytes > fileLength) {
        throw FormatException('frame=$index 像素数据越过 WIL 文件末尾');
      }
      await raf.setPosition(pixelOffset);
      final raw = await raf.read(pixelBytes);
      if (raw.length != pixelBytes) {
        throw FormatException('frame=$index 像素数据不完整');
      }

      final rgba = Uint8List(width * height * 4);
      for (var y = 0; y < height; y++) {
        final sourceRow = y * rowStride;
        final destinationY = height - 1 - y; // Bottom-up storage, matching client.
        for (var x = 0; x < width; x++) {
          final dst = (destinationY * width + x) * 4;
          if (bytesPerPixel == 1) {
            final color = palette[raw[sourceRow + x]];
            rgba[dst] = (color >> 16) & 0xff;
            rgba[dst + 1] = (color >> 8) & 0xff;
            rgba[dst + 2] = color & 0xff;
            rgba[dst + 3] = (color >> 24) & 0xff;
          } else {
            final p = sourceRow + x * 2;
            final value = raw[p] | (raw[p + 1] << 8);
            if (value != 0) {
              final r5 = (value >> 11) & 0x1f;
              final g6 = (value >> 5) & 0x3f;
              final b5 = value & 0x1f;
              // Match Android Color.argb() expansion in the reference reader.
              rgba[dst] = (r5 << 3) | (r5 >> 2);
              rgba[dst + 1] = (g6 << 2) | (g6 >> 4);
              rgba[dst + 2] = (b5 << 3) | (b5 >> 2);
              rgba[dst + 3] = 255;
            }
          }
        }
      }
      return AnniversaryWilFrame(
        index: index,
        width: width,
        height: height,
        hotX: hotX,
        hotY: hotY,
        fileOffset: offset,
        rgba: rgba,
        transparentColorKey: 0,
      );
    } finally {
      await raf.close();
    }
  }
}

class AnniversaryWilFrame {
  const AnniversaryWilFrame({
    required this.index,
    required this.width,
    required this.height,
    required this.hotX,
    required this.hotY,
    required this.fileOffset,
    required this.rgba,
    this.transparentColorKey = 0,
  });

  final int index;
  final int width;
  final int height;
  final int hotX;
  final int hotY;
  final int fileOffset;
  final Uint8List rgba;
  /// Palette index / packed pixel value treated as transparent by the decoder.
  final int transparentColorKey;

  /// Raw WIL hotspot/origin metadata. Rendering decides its placement
  /// according to the source control's draw convention; hit bounds stay separate.
  Offset get origin => Offset(hotX.toDouble(), hotY.toDouble());
}
