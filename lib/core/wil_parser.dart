import 'dart:async';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

/// MirGo internal/wil/wil.go 的 Dart 移植。
/// 仅支持源码确认的 WIL+WIX（含 #ILIB/#INDX 变体）；不把 WZL/WZX 混入此解析器。
class WilImage {
  const WilImage({
    required this.index,
    required this.width,
    required this.height,
    required this.hotX,
    required this.hotY,
    required this.pixels,
  });

  final int index;
  final int width;
  final int height;
  final int hotX;
  final int hotY;
  final Uint8List pixels;
}

class WilParser {
  WilParser._(this.path, this._bytes, this._offsets, this._palette,
      this._colorCount, this._version);

  final String path;
  final Uint8List _bytes;
  final List<int> _offsets;
  final Uint8List _palette;
  final int _colorCount;
  final int _version;
  final Map<int, Future<ui.Image?>> _cache = {};
  final Map<int, ui.Offset> _hotspots = {};

  ui.Offset hotspot(int index) => _hotspots[index] ?? ui.Offset.zero;

  int get imageCount => _offsets.length;

  static Future<WilParser> load(String wilPath) async {
    final file = File(wilPath);
    if (!await file.exists()) {
      throw FileSystemException('WIL 文件不存在', wilPath);
    }
    final bytes = await file.readAsBytes();
    final data = ByteData.sublistView(bytes);
    if (bytes.length < 41) throw const FormatException('WIL 文件头不完整');

    final magic = String.fromCharCodes(bytes.sublist(0, 5));
    final isILib = magic == '#ILIB';
    var cursor = 0;
    int version;
    int count;
    int colorCount;
    int paletteSize;

    if (isILib) {
      cursor = 40;
      version = data.getInt32(cursor, Endian.little) == 0 ? 0 : 1;
      cursor += 4;
      count = data.getInt32(cursor, Endian.little);
      cursor += 4;
      colorCount = data.getInt32(cursor, Endian.little);
      cursor += 4;
      paletteSize = data.getInt32(cursor, Endian.little);
      cursor += 4;
    } else {
      cursor = 41; // 5-byte magic/title prefix + 36-byte title remainder.
      count = data.getInt32(cursor, Endian.little);
      cursor += 4;
      colorCount = data.getInt32(cursor, Endian.little);
      cursor += 4;
      paletteSize = data.getInt32(cursor, Endian.little);
      cursor += 4;
      final versionFlag = data.getInt32(cursor, Endian.little);
      cursor += 4;
      version = versionFlag == 0 ? 1 : 0;
      if (versionFlag == 0) cursor -= 4; // 与 mirgo btVersion 分支一致。
    }

    if (count <= 0 || count > 100000) {
      throw FormatException('WIL 图片数量无效：$count');
    }
    if (paletteSize < 0 || cursor + 1024 > bytes.length) {
      throw const FormatException('WIL 调色板位置越界');
    }
    final palette = Uint8List(256 * 4);
    for (var i = 0; i < 256; i++) {
      final p = cursor + i * 4;
      palette[i * 4] = bytes[p + 2];
      palette[i * 4 + 1] = bytes[p + 1];
      palette[i * 4 + 2] = bytes[p];
      palette[i * 4 + 3] = i == 0 ? 0 : 255;
    }

    final wixPath = _replaceExtension(wilPath, '.wix');
    final wixFile = File(wixPath);
    if (!await wixFile.exists()) {
      throw FileSystemException('缺少配对索引文件（MirGo 使用同名 .wix）', wixPath);
    }
    final wix = await wixFile.readAsBytes();
    final wixData = ByteData.sublistView(wix);
    if (wix.length < 45) throw const FormatException('WIX 文件头不完整');
    final wixMagic = String.fromCharCodes(wix.sublist(0, 5));
    var wixCursor = wixMagic == '#INDX' ? 44 : 41;
    final wixCount = wixData.getInt32(wixCursor, Endian.little);
    wixCursor += 4;
    if (wixMagic != '#INDX') {
      final wixVersionFlag = wixData.getInt32(wixCursor, Endian.little);
      wixCursor += 4;
      if (version == 1 && wixVersionFlag == 0) wixCursor -= 4;
    }
    if (wixCount != count) {
      throw FormatException('WIL/WIX 图片数量不一致：WIL=$count WIX=$wixCount');
    }
    if (wixCursor + count * 4 > wix.length) {
      throw const FormatException('WIX 偏移表被截断');
    }
    final offsets = List<int>.generate(
      count,
      (i) => wixData.getInt32(wixCursor + i * 4, Endian.little),
      growable: false,
    );
    return WilParser._(wilPath, bytes, offsets, palette, colorCount, version);
  }

  Future<ui.Image?> image(int index) {
    if (index < 0 || index >= imageCount) return Future.value(null);
    return _cache.putIfAbsent(index, () => _decode(index));
  }

  Future<ui.Image?> _decode(int index) async {
    final offset = _offsets[index];
    if (offset <= 0 || offset + 8 > _bytes.length) return null;
    final data = ByteData.sublistView(_bytes);
    var cursor = offset;
    final width = data.getInt16(cursor, Endian.little);
    cursor += 2;
    final height = data.getInt16(cursor, Endian.little);
    cursor += 2;
    final hotX = data.getInt16(cursor, Endian.little);
    cursor += 2;
    final hotY = data.getInt16(cursor, Endian.little);
    cursor += 2;
    _hotspots[index] = ui.Offset(hotX.toDouble(), hotY.toDouble());
    if (_version == 0) cursor += 4;
    if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null;

    // mirgo widthBytes(): 每行按 32-bit 边界对齐；colorCount>256 判为 RGB565。
    final bpp = _colorCount > 256 ? 16 : 8;
    final rowBytes = ((width * bpp + 31) ~/ 32) * 4;
    final rawLength = rowBytes * height;
    if (cursor < 0 || cursor + rawLength > _bytes.length) return null;
    final rgba = Uint8List(width * height * 4);
    for (var y = 0; y < height; y++) {
      final row = cursor + y * rowBytes;
      for (var x = 0; x < width; x++) {
        final dst = ((height - 1 - y) * width + x) * 4; // mirgo 最后垂直翻转。
        if (bpp == 8) {
          final p = _bytes[row + x] * 4;
          rgba[dst] = _palette[p];
          rgba[dst + 1] = _palette[p + 1];
          rgba[dst + 2] = _palette[p + 2];
          rgba[dst + 3] = _palette[p + 3];
        } else {
          final v = data.getUint16(row + x * 2, Endian.little);
          if (v == 0) {
            rgba[dst + 3] = 0;
          } else {
            rgba[dst] = ((v >> 11) & 0x1f) << 3;
            rgba[dst + 1] = ((v >> 5) & 0x3f) << 2;
            rgba[dst + 2] = (v & 0x1f) << 3;
            rgba[dst + 3] = 255;
          }
        }
      }
    }

    final completer = Completer<ui.Image>();
    ui.decodeImageFromPixels(
      rgba,
      width,
      height,
      ui.PixelFormat.rgba8888,
      completer.complete,
      rowBytes: width * 4,
    );
    final image = await completer.future;
    return image;
  }

  static String _replaceExtension(String path, String extension) {
    final slash = path.lastIndexOf('/');
    final dot = path.lastIndexOf('.');
    if (dot > slash) return path.substring(0, dot) + extension;
    return path + extension;
  }

  void clearCache() {
    for (final future in _cache.values) {
      future.then((image) => image?.dispose());
    }
    _cache.clear();
    _hotspots.clear();
  }
}
