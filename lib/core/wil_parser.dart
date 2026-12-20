import 'dart:async';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

/// WIL 图像头。px/py 是原始资源中的热点偏移，渲染时不可丢弃。
class WilImageInfo {
  const WilImageInfo({
    required this.index,
    required this.width,
    required this.height,
    required this.px,
    required this.py,
    required this.dataOffset,
    required this.dataLength,
    required this.bitsPerPixel,
  });

  final int index;
  final int width;
  final int height;
  final int px;
  final int py;
  final int dataOffset;
  final int dataLength;
  final int bitsPerPixel;
}

/// WIL/WIX 资源解析器。
///
/// 当前实现按 MirGo 已验证的 ILIB/INDX 容器约定读取：
/// - WIX：跳过 44 字节，读取 Int32 图片数量，随后读取 Int32 绝对偏移表。
/// - WIL：ILIB 头中读取版本、图片数量、颜色数量和 256 色 BGRA 调色板。
/// - 图片头：Width/Height/px/py 共 8 字节；旧版 12 字节头额外包含 4 字节 Bits。
/// - ColorCount <= 256 使用 8-bit 调色板；ColorCount > 256 使用 RGB565。
///
/// 图片采用懒解码并缓存 Future，避免每帧重复解码。关闭解析器时释放 ui.Image。
class WilParser {
  WilParser._({
    required this.wilBytes,
    required this.offsets,
    required this.paletteRgba,
    required this.colorCount,
    required this.bitsVersion,
  });

  static const int _maxImageCount = 200000;
  static const int _maxDimension = 4096;
  static const int _wilHeaderSize = 56;
  static const int _wixHeaderSize = 44;

  final Uint8List wilBytes;
  final List<int> offsets;
  final Uint8List paletteRgba;
  final int colorCount;

  /// MirGo btVersion：0 表示 12 字节图像头，1 表示 8 字节图像头。
  final int bitsVersion;

  final Map<int, WilImageInfo> _infoCache = <int, WilImageInfo>{};
  final Map<int, Future<ui.Image>> _imageCache = <int, Future<ui.Image>>{};
  bool _closed = false;

  int get imageCount => offsets.length;
  bool get isClosed => _closed;

  /// 从文件加载一组同名 .wil/.wix。
  static Future<WilParser> fromFiles({
    required File wilFile,
    required File wixFile,
  }) async {
    final wil = await wilFile.readAsBytes();
    final wix = await wixFile.readAsBytes();
    return fromBytes(wilBytes: wil, wixBytes: wix);
  }

  /// 从内存加载，便于 Android SAF/file_picker 读取后的字节直接交给解析器。
  static WilParser fromBytes({
    required Uint8List wilBytes,
    required Uint8List wixBytes,
  }) {
    if (wilBytes.length < _wilHeaderSize) {
      throw FormatException('WIL 文件过短：${wilBytes.length} bytes');
    }
    if (wixBytes.length < _wixHeaderSize + 4) {
      throw FormatException('WIX 文件过短：${wixBytes.length} bytes');
    }

    final wilData = ByteData.sublistView(wilBytes);
    final signature = String.fromCharCodes(wilBytes.sublist(0, 5));
    if (signature != '#ILIB') {
      throw FormatException('不支持的 WIL 签名：$signature（期望 #ILIB）');
    }

    final versionFlag = wilData.getInt32(40, Endian.little);
    final count = wilData.getInt32(44, Endian.little);
    final colors = wilData.getInt32(48, Endian.little);
    final paletteSize = wilData.getInt32(52, Endian.little);
    if (count <= 0 || count > _maxImageCount) {
      throw FormatException('WIL 图片数量异常：$count');
    }
    if (colors <= 0 || colors > 65536) {
      throw FormatException('WIL ColorCount 异常：$colors');
    }

    // ILIB 调色板固定按 BGRA 四字节读取；16-bit 资源不依赖调色板。
    final palette = Uint8List(256 * 4);
    if (colors <= 256) {
      final actualPaletteSize = paletteSize > 0 ? paletteSize : 1024;
      if (actualPaletteSize < 1024 ||
          _wilHeaderSize + 1024 > wilBytes.length) {
        throw FormatException(
          '8-bit WIL 缺少完整 256 色调色板：PaletteSize=$paletteSize',
        );
      }
      for (var i = 0; i < 256; i++) {
        final src = _wilHeaderSize + i * 4;
        final dst = i * 4;
        // 文件为 BGRA，ui.decodeImageFromPixels 使用 RGBA。
        palette[dst] = wilBytes[src + 2];
        palette[dst + 1] = wilBytes[src + 1];
        palette[dst + 2] = wilBytes[src];
        palette[dst + 3] = i == 0 ? 0 : 255;
      }
    }

    final wixData = ByteData.sublistView(wixBytes);
    final wixSignature = String.fromCharCodes(wixBytes.sublist(0, 5));
    if (wixSignature != '#INDX') {
      throw FormatException('不支持的 WIX 签名：$wixSignature（期望 #INDX）');
    }
    final wixCount = wixData.getInt32(_wixHeaderSize, Endian.little);
    if (wixCount != count) {
      throw FormatException('WIX/WIL 图片数量不一致：WIX=$wixCount，WIL=$count');
    }
    final expectedLength = _wixHeaderSize + 4 + count * 4;
    if (wixBytes.length < expectedLength) {
      throw FormatException(
        'WIX 索引表被截断：需要 $expectedLength bytes，实际 ${wixBytes.length}',
      );
    }

    final offsets = List<int>.generate(
      count,
      (i) => wixData.getInt32(_wixHeaderSize + 4 + i * 4, Endian.little),
      growable: false,
    );
    for (var i = 0; i < offsets.length; i++) {
      final offset = offsets[i];
      // 0 是部分资源中用于表示空槽的索引值。
      if (offset == 0) continue;
      if (offset < 0 || offset + 8 > wilBytes.length) {
        throw FormatException('WIX[$i] 越界：offset=$offset');
      }
    }

    return WilParser._(
      wilBytes: wilBytes,
      offsets: offsets,
      paletteRgba: palette,
      colorCount: colors,
      bitsVersion: versionFlag == 0 ? 0 : 1,
    );
  }

  /// 返回图片头元数据，包含必须保留的 px/py。
  WilImageInfo getImageInfo(int index) {
    _checkIndex(index);
    final cached = _infoCache[index];
    if (cached != null) return cached;

    final offset = offsets[index];
    if (offset == 0) {
      throw FormatException('WIL[$index] 是空索引（offset=0）');
    }

    final headerLength = bitsVersion == 0 ? 12 : 8;
    if (offset + headerLength > wilBytes.length) {
      throw FormatException('WIL[$index] 图像头越界：offset=$offset');
    }

    final data = ByteData.sublistView(wilBytes);
    final width = data.getInt16(offset, Endian.little);
    final height = data.getInt16(offset + 2, Endian.little);
    final px = data.getInt16(offset + 4, Endian.little);
    final py = data.getInt16(offset + 6, Endian.little);

    if (width <= 0 ||
        height <= 0 ||
        width > _maxDimension ||
        height > _maxDimension) {
      throw FormatException('WIL[$index] 尺寸无效：${width}x$height');
    }

    // WIL 扫描线按 32-bit 边界对齐；不能简单使用 width*height。
    final bytesPerPixel = colorCount > 256 ? 2 : 1;
    final rowBytes = ((width * bytesPerPixel + 3) ~/ 4) * 4;
    final pixelLength = rowBytes * height;
    final dataOffset = offset + headerLength;
    final nextOffset = _findNextOffset(offset);
    final dataEnd = dataOffset + pixelLength;
    if (dataEnd > wilBytes.length ||
        (nextOffset != null && dataEnd > nextOffset)) {
      throw FormatException(
        'WIL[$index] 像素数据越界：需要到 $dataEnd，'
        '下一索引边界=$nextOffset，文件长度=${wilBytes.length}',
      );
    }

    final info = WilImageInfo(
      index: index,
      width: width,
      height: height,
      px: px,
      py: py,
      dataOffset: dataOffset,
      dataLength: pixelLength,
      bitsPerPixel: bytesPerPixel * 8,
    );
    _infoCache[index] = info;
    return info;
  }

  /// 获取 ui.Image。相同索引只解码一次，避免渲染循环重复分配纹理源图。
  Future<ui.Image> getImage(int index) {
    if (_closed) {
      return Future<ui.Image>.error(StateError('WilParser 已关闭'));
    }
    _checkIndex(index);
    return _imageCache.putIfAbsent(index, () => _decodeImage(index));
  }

  Future<ui.Image> _decodeImage(int index) async {
    final info = getImageInfo(index);
    final bytes = ByteData.sublistView(wilBytes);
    final sourceRowBytes =
        ((info.width * (info.bitsPerPixel ~/ 8) + 3) ~/ 4) * 4;
    final rgba = Uint8List(info.width * info.height * 4);

    for (var y = 0; y < info.height; y++) {
      // 文件从底行向顶行存储，转换为 Flutter 常规的顶行优先像素。
      final sourceY = info.height - 1 - y;
      final sourceRow = info.dataOffset + sourceY * sourceRowBytes;
      for (var x = 0; x < info.width; x++) {
        final dst = (y * info.width + x) * 4;
        if (info.bitsPerPixel == 8) {
          final paletteIndex = wilBytes[sourceRow + x];
          final paletteOffset = paletteIndex * 4;
          rgba[dst] = paletteRgba[paletteOffset];
          rgba[dst + 1] = paletteRgba[paletteOffset + 1];
          rgba[dst + 2] = paletteRgba[paletteOffset + 2];
          rgba[dst + 3] = paletteRgba[paletteOffset + 3];
        } else {
          final pixel = bytes.getUint16(sourceRow + x * 2, Endian.little);
          if (pixel == 0) {
            rgba[dst + 3] = 0;
          } else {
            // MirGo 已验证的 16-bit RGB565 格式。
            rgba[dst] = ((pixel >> 11) & 0x1f) * 255 ~/ 31;
            rgba[dst + 1] = ((pixel >> 5) & 0x3f) * 255 ~/ 63;
            rgba[dst + 2] = (pixel & 0x1f) * 255 ~/ 31;
            rgba[dst + 3] = 255;
          }
        }
      }
    }

    final completer = Completer<ui.Image>();
    ui.decodeImageFromPixels(
      rgba,
      info.width,
      info.height,
      ui.PixelFormat.rgba8888,
      completer.complete,
      rowBytes: info.width * 4,
    );
    return completer.future;
  }

  int? _findNextOffset(int current) {
    int? next;
    for (final candidate in offsets) {
      if (candidate > current && (next == null || candidate < next)) {
        next = candidate;
      }
    }
    return next;
  }

  void _checkIndex(int index) {
    if (index < 0 || index >= offsets.length) {
      throw RangeError.range(index, 0, offsets.length - 1, 'index');
    }
  }

  /// 释放已解码图像。解析器关闭后不可继续 getImage。
  void dispose() {
    if (_closed) return;
    _closed = true;
    for (final future in _imageCache.values) {
      future.then((image) => image.dispose()).catchError((Object _) {});
    }
    _imageCache.clear();
    _infoCache.clear();
  }
}
