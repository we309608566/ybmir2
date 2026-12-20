import 'dart:async';
import 'dart:io';
import 'dart:isolate';
import 'dart:typed_data';
import 'dart:ui' as ui;

/// WIL 图像头信息。HotX/HotY 即原始资源 px/py，必须参与实体锚点计算。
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

/// 在后台 Isolate 中执行的纯字节解码函数。
/// 这里不创建 ui.Image（Flutter 引擎图像对象只能在主 Isolate 创建）。
/// 返回 RGBA 字节，主 Isolate 再通过 decodeImageFromPixels 创建 ui.Image。
Uint8List _decodeWilPixels(Map<String, Object> args) {
  final source = args['source'] as Uint8List;
  final palette = args['palette'] as Uint8List;
  final width = args['width'] as int;
  final height = args['height'] as int;
  final rowBytes = args['rowBytes'] as int;
  final bitsPerPixel = args['bitsPerPixel'] as int;
  final rgba = Uint8List(width * height * 4);

  for (var y = 0; y < height; y++) {
    // WIL 原始扫描线为底行优先，转换成 Flutter 顶行优先。
    final srcY = height - 1 - y;
    final srcRow = srcY * rowBytes;
    for (var x = 0; x < width; x++) {
      final dst = (y * width + x) * 4;
      if (bitsPerPixel == 8) {
        final p = source[srcRow + x] * 4;
        rgba[dst] = palette[p];
        rgba[dst + 1] = palette[p + 1];
        rgba[dst + 2] = palette[p + 2];
        rgba[dst + 3] = palette[p + 3];
      } else {
        final p = srcRow + x * 2;
        final value = source[p] | (source[p + 1] << 8);
        if (value == 0) {
          rgba[dst + 3] = 0;
        } else {
          // MirGo 16-bit RGB565：按其位域展开，0 值作为透明像素。
          rgba[dst] = ((value >> 11) & 0x1f) << 3;
          rgba[dst + 1] = ((value >> 5) & 0x3f) << 2;
          rgba[dst + 2] = (value & 0x1f) << 3;
          rgba[dst + 3] = 255;
        }
      }
    }
  }
  return rgba;
}

/// Mir2 WIL/WIX 文件解析器。
///
/// 支持 MirGo 的两类文件头：
/// - ILIB/INDX：WIL 元数据从偏移 40 开始；WIX 索引数量从偏移 44 开始。
/// - 传统 WIL/WIX：36 字节标题 + 四个 Int32 元数据字段。
///
/// btVersion=0 时图像头为 12 字节（Width/Height/HotX/HotY + 4 字节 Bits）；
/// btVersion=1 时图像头为 8 字节（Width/Height/HotX/HotY）。
class WilParser {
  WilParser._({
    required this.wilBytes,
    required this.offsets,
    required this.paletteRgba,
    required this.colorCount,
    required this.btVersion,
    required this.title,
  });

  static const int _maxImageCount = 100000;
  static const int _maxDimension = 4096;

  final Uint8List wilBytes;
  final List<int> offsets;
  final Uint8List paletteRgba;
  final int colorCount;
  final int btVersion;
  final String title;

  final Map<int, WilImageInfo> _infoCache = <int, WilImageInfo>{};

  /// 已完成的图像缓存。绘制帧只读取该缓存，不触发解码和分配。
  final Map<int, ui.Image> imageCache = <int, ui.Image>{};

  /// 防止同一帧/并发请求对同一张图重复启动 Isolate。
  final Map<int, Future<ui.Image>> _pending = <int, Future<ui.Image>>{};

  bool _disposed = false;

  int get imageCount => offsets.length;
  bool get isDisposed => _disposed;

  static Future<WilParser> fromFiles({
    required File wilFile,
    required File wixFile,
  }) async {
    final wil = await wilFile.readAsBytes();
    final wix = await wixFile.readAsBytes();
    return WilParser.fromBytes(wilBytes: wil, wixBytes: wix);
  }

  factory WilParser.fromBytes({
    required Uint8List wilBytes,
    required Uint8List wixBytes,
  }) {
    if (wilBytes.length < 53 || wixBytes.length < 48) {
      throw FormatException('WIL/WIX 文件头不完整');
    }

    final wilData = ByteData.sublistView(wilBytes);
    final magic = String.fromCharCodes(wilBytes.sublist(0, 5));
    final isILib = magic == '#ILIB';

    late int btVersion;
    late int count;
    late int colors;
    late int paletteSize;
    late String title;
    late int paletteOffset;

    if (isILib) {
      if (wilBytes.length < 56) {
        throw FormatException('ILIB WIL 文件头不足 56 字节');
      }
      final versionFlag = wilData.getInt32(40, Endian.little);
      btVersion = versionFlag == 0 ? 0 : 1;
      count = wilData.getInt32(44, Endian.little);
      colors = wilData.getInt32(48, Endian.little);
      paletteSize = wilData.getInt32(52, Endian.little);
      paletteOffset = 56;
      title = '#ILIB';
    } else {
      // MirGo 传统头：Magic[5]+Title[36]+Count/ColorCount/PaletteSize/VerFlag。
      if (wilBytes.length < 57) {
        throw FormatException('传统 WIL 文件头不足 57 字节');
      }
      final rawTitle = wilBytes.sublist(0, 41);
      title = String.fromCharCodes(rawTitle).replaceAll('\u0000', '').trim();
      count = wilData.getInt32(41, Endian.little);
      colors = wilData.getInt32(45, Endian.little);
      paletteSize = wilData.getInt32(49, Endian.little);
      final versionFlag = wilData.getInt32(53, Endian.little);
      if (versionFlag == 0) {
        btVersion = 1;
        paletteOffset = 53;
      } else {
        btVersion = 0;
        paletteOffset = 57;
      }
    }

    if (count <= 0 || count > _maxImageCount) {
      throw FormatException('WIL 图片数量异常：$count');
    }
    if (colors <= 0 || colors > 65536) {
      throw FormatException('WIL ColorCount 异常：$colors');
    }

    final palette = Uint8List(256 * 4);
    if (colors <= 256) {
      if (paletteOffset + 1024 > wilBytes.length) {
        throw FormatException('WIL 调色板越界：offset=$paletteOffset');
      }
      if (paletteSize != 0 && paletteSize < 1024) {
        throw FormatException('WIL PaletteSize 无效：$paletteSize');
      }
      for (var i = 0; i < 256; i++) {
        final src = paletteOffset + i * 4;
        final dst = i * 4;
        // MirGo 调色板顺序 B,G,R,A；索引 0 固定透明。
        palette[dst] = wilBytes[src + 2];
        palette[dst + 1] = wilBytes[src + 1];
        palette[dst + 2] = wilBytes[src];
        palette[dst + 3] = i == 0 ? 0 : 255;
      }
    }

    final wixMagic = String.fromCharCodes(wixBytes.sublist(0, 5));
    final wixIsILib = wixMagic == '#INDX';
    final wixData = ByteData.sublistView(wixBytes);
    final countOffset = wixIsILib ? 44 : 41;
    if (wixBytes.length < countOffset + 4) {
      throw FormatException('WIX 索引头不完整');
    }
    final wixCount = wixData.getInt32(countOffset, Endian.little);
    // MirGo loadWix：传统 WIX 在 count 后读取 VerFlag；
    // btVersion=1 时回退 4 字节，因此偏移表从 count 后立即开始。
    // btVersion=0 时偏移表从 VerFlag 后开始。
    final offsetTable = wixIsILib
        ? countOffset + 4
        : countOffset + 4 + (btVersion == 1 ? 0 : 4);
    if (wixCount != count) {
      throw FormatException('WIX/WIL 数量不一致：WIX=$wixCount，WIL=$count');
    }
    final requiredLength = offsetTable + count * 4;
    if (wixBytes.length < requiredLength) {
      throw FormatException('WIX 偏移表截断：需要 $requiredLength，实际 ${wixBytes.length}');
    }

    final offsets = List<int>.generate(
      count,
      (i) => wixData.getInt32(offsetTable + i * 4, Endian.little),
      growable: false,
    );
    for (var i = 0; i < offsets.length; i++) {
      final offset = offsets[i];
      if (offset != 0 && (offset < 0 || offset + 8 > wilBytes.length)) {
        throw FormatException('WIX[$i] 图像偏移越界：$offset');
      }
    }

    return WilParser._(
      wilBytes: wilBytes,
      offsets: offsets,
      paletteRgba: palette,
      colorCount: colors,
      btVersion: btVersion,
      title: title,
    );
  }

  /// 读取图像头并保留 px/py。空索引（offset=0）不返回伪图像。
  WilImageInfo getImageInfo(int index) {
    _checkIndex(index);
    final cached = _infoCache[index];
    if (cached != null) return cached;

    final offset = offsets[index];
    if (offset == 0) {
      throw FormatException('WIL[$index] 是空图索引');
    }
    final headerSize = btVersion == 0 ? 12 : 8;
    if (offset + headerSize > wilBytes.length) {
      throw FormatException('WIL[$index] 图像头越界');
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
      throw FormatException('WIL[$index] 尺寸异常：${width}x$height');
    }

    final bpp = colorCount > 256 ? 16 : 8;
    final rowBytes = (((width * bpp) + 31) ~/ 32) * 4;
    final pixelLength = rowBytes * height;
    final dataOffset = offset + headerSize;
    final nextOffset = _nextImageOffset(offset);
    final dataEnd = dataOffset + pixelLength;
    if (dataEnd > wilBytes.length ||
        (nextOffset != null && dataEnd > nextOffset)) {
      throw FormatException(
        'WIL[$index] 像素数据越界：end=$dataEnd next=$nextOffset file=${wilBytes.length}',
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
      bitsPerPixel: bpp,
    );
    _infoCache[index] = info;
    return info;
  }

  /// 后台 Isolate 解码并缓存 ui.Image。并发调用会合并为同一个 Future。
  Future<ui.Image> decodeImage(int index) {
    if (_disposed) {
      return Future<ui.Image>.error(StateError('WilParser 已释放'));
    }
    final cached = imageCache[index];
    if (cached != null) return Future<ui.Image>.value(cached);
    final pending = _pending[index];
    if (pending != null) return pending;

    final future = _decodeAndCache(index);
    _pending[index] = future;
    return future;
  }

  Future<ui.Image> _decodeAndCache(int index) async {
    try {
      final info = getImageInfo(index);
      final rowBytes = (((info.width * info.bitsPerPixel) + 31) ~/ 32) * 4;
      final source = Uint8List.fromList(
        wilBytes.sublist(info.dataOffset, info.dataOffset + info.dataLength),
      );

      // 只把可发送的纯数据交给后台 Isolate。
      // 不能让闭包引用 WilParser / ui.Image 缓存，否则闭包会捕获包含
      // dart:ui Image 的对象图，触发 "object is unsendable"。
      final decodeArgs = <String, Object>{
        'source': source,
        'palette': Uint8List.fromList(paletteRgba),
        'width': info.width,
        'height': info.height,
        'rowBytes': rowBytes,
        'bitsPerPixel': info.bitsPerPixel,
      };
      final rgba = await Isolate.run<Uint8List>(
        () => _decodeWilPixels(decodeArgs),
      );

      if (_disposed) {
        throw StateError('解码完成时 WilParser 已释放');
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
      final image = await completer.future;
      if (_disposed) {
        image.dispose();
        throw StateError('图像创建完成时 WilParser 已释放');
      }
      imageCache[index] = image;
      return image;
    } finally {
      _pending.remove(index);
    }
  }

  int? _nextImageOffset(int current) {
    int? next;
    for (final offset in offsets) {
      if (offset > current && (next == null || offset < next)) {
        next = offset;
      }
    }
    return next;
  }

  void _checkIndex(int index) {
    if (index < 0 || index >= offsets.length) {
      throw RangeError.range(index, 0, offsets.length - 1, 'index');
    }
  }

  /// 释放 ui.Image 缓存；外部不得在 dispose 后继续使用这些图像。
  void dispose() {
    if (_disposed) return;
    _disposed = true;
    for (final image in imageCache.values) {
      image.dispose();
    }
    imageCache.clear();
    _pending.clear();
    _infoCache.clear();
  }
}
