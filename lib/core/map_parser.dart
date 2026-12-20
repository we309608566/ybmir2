import 'dart:typed_data';

/// MAP 头布局。
/// autoDetect 同时识别已验证的 Delphi 旧布局（Title[48]+Width+Height）
/// 与 MirGo 文档中的布局（Width+Height+TitleLen+Title+Date+Reserved）。
enum MapHeaderLayout {
  autoDetect,
  title48ThenDimensions,
  mirgo,
}

/// 地图头信息。保留原始 52 字节，避免丢失暂未使用的字段。
class MapHeader {
  const MapHeader({
    required this.width,
    required this.height,
    required this.title,
    required this.layout,
    required this.rawBytes,
  });

  final int width;
  final int height;
  final String title;
  final MapHeaderLayout layout;
  final Uint8List rawBytes;
}

/// 12 字节地图格子数据。
///
/// 三个图像 ID 保留原始 Word（包括 bit15 碰撞标记）；
/// backImageIndex/midImageIndex/frontImageIndex 提供去标记后的 0-based 索引。
class MapTile {
  const MapTile({
    required this.backImage,
    required this.midImage,
    required this.frontImage,
    required this.doorIndex,
    required this.doorOffset,
    required this.aniFrame,
    required this.aniTick,
    required this.area,
    required this.light,
  });

  /// 原始 wBkImg；bit15 为碰撞标记，低 15 位为 1-based 图片编号。
  final int backImage;

  /// 原始 wMidImg；低 15 位为 1-based 图片编号。
  final int midImage;

  /// 原始 wFrImg；bit15 为碰撞标记，低 15 位为 1-based 图片编号。
  final int frontImage;

  final int doorIndex;
  final int doorOffset;
  final int aniFrame;
  final int aniTick;
  final int area;
  final int light;

  int? get backImageIndex => _zeroBased(backImage);
  int? get midImageIndex => _zeroBased(midImage);
  int? get frontImageIndex => _zeroBased(frontImage);

  bool get hasBackCollision => (backImage & 0x8000) != 0;
  bool get hasFrontCollision => (frontImage & 0x8000) != 0;
  bool get hasDoor => (doorIndex & 0x80) != 0;
  bool get isDoorOpen => (doorOffset & 0x80) != 0;
  bool get hasAnimation => (aniFrame & 0x7f) > 0;
  bool get usesAlphaBlend => (aniFrame & 0x80) != 0;

  static int? _zeroBased(int raw) {
    final oneBased = raw & 0x7fff;
    return oneBased == 0 ? null : oneBased - 1;
  }
}

/// 传奇 MAP 解析器。
///
/// 文件格子按列优先存储，索引公式为 x * Height + y。
/// 解析时保留文件原始顺序，因此 getTile 不需要额外转置或复制整张地图。
class MapParser {
  MapParser._({
    required this.header,
    required this.tiles,
  });

  static const int headerSize = 52;
  static const int tileSize = 12;
  static const int maxMapDimension = 8192;

  final MapHeader header;
  final List<MapTile> tiles;

  int get width => header.width;
  int get height => header.height;
  String get title => header.title;
  int get tileCount => tiles.length;

  /// 解析 MAP 文件字节。
  factory MapParser.fromBytes(
    Uint8List bytes, {
    MapHeaderLayout layout = MapHeaderLayout.autoDetect,
  }) {
    if (bytes.length < headerSize) {
      throw FormatException('MAP 文件过短：${bytes.length} bytes');
    }

    final selected = _detectLayout(bytes, layout);
    final parsedHeader = _parseHeader(bytes, selected);
    final width = parsedHeader.width;
    final height = parsedHeader.height;
    if (width <= 0 ||
        height <= 0 ||
        width > maxMapDimension ||
        height > maxMapDimension) {
      throw FormatException('MAP 尺寸无效：${width}x$height');
    }

    final cellCount = width * height;
    final expectedLength = headerSize + cellCount * tileSize;
    if (bytes.length < expectedLength) {
      throw FormatException(
        'MAP 数据被截断：需要 $expectedLength bytes，实际 ${bytes.length}',
      );
    }
    if (bytes.length > expectedLength) {
      throw FormatException(
        'MAP 文件长度不匹配：52 + $cellCount × 12 = $expectedLength，'
        '实际 ${bytes.length} bytes',
      );
    }

    final data = ByteData.sublistView(bytes);
    final parsedTiles = List<MapTile>.generate(cellCount, (index) {
      final offset = headerSize + index * tileSize;
      return MapTile(
        backImage: data.getUint16(offset, Endian.little),
        midImage: data.getUint16(offset + 2, Endian.little),
        frontImage: data.getUint16(offset + 4, Endian.little),
        doorIndex: bytes[offset + 6],
        doorOffset: bytes[offset + 7],
        aniFrame: bytes[offset + 8],
        aniTick: bytes[offset + 9],
        area: bytes[offset + 10],
        light: bytes[offset + 11],
      );
    }, growable: false);

    return MapParser._(
      header: parsedHeader,
      tiles: parsedTiles,
    );
  }

  /// 从文件解析 MAP。
  static Future<MapParser> fromFile(
    String path, {
    MapHeaderLayout layout = MapHeaderLayout.autoDetect,
  }) async {
    final bytes = await (await _readFile(path));
    return MapParser.fromBytes(bytes, layout: layout);
  }

  /// 按列优先索引 x*Height+y 取得地图格子。
  MapTile getTile(int x, int y) {
    if (x < 0 || x >= width || y < 0 || y >= height) {
      throw RangeError('地图坐标越界：($x,$y)，地图尺寸：${width}x$height');
    }
    return tiles[x * height + y];
  }

  static Future<Uint8List> _readFile(String path) async {
    // 单独封装文件读取，避免解析逻辑与文件句柄生命周期耦合。
    final file = _MapFileReader(path);
    return file.read();
  }

  static MapHeaderLayout _detectLayout(
    Uint8List bytes,
    MapHeaderLayout requested,
  ) {
    if (requested != MapHeaderLayout.autoDetect) return requested;

    final data = ByteData.sublistView(bytes);
    final firstWidth = data.getUint16(0, Endian.little);
    final firstHeight = data.getUint16(2, Endian.little);
    final lastWidth = data.getInt16(48, Endian.little);
    final lastHeight = data.getInt16(50, Endian.little);

    final mirgoValid = _plausibleDimensions(firstWidth, firstHeight) &&
        bytes.length == headerSize + firstWidth * firstHeight * tileSize;
    final legacyValid = _plausibleDimensions(lastWidth, lastHeight) &&
        bytes.length == headerSize + lastWidth * lastHeight * tileSize;

    if (mirgoValid && !legacyValid) return MapHeaderLayout.mirgo;
    if (legacyValid && !mirgoValid) {
      return MapHeaderLayout.title48ThenDimensions;
    }
    if (mirgoValid && legacyValid) {
      // 两种布局同时通过长度校验时，优先使用 MirGo 标准布局。
      return MapHeaderLayout.mirgo;
    }
    throw FormatException(
      '无法识别 MAP 头布局：文件长度 ${bytes.length}，'
      '候选尺寸 MirGo=${firstWidth}x$firstHeight，'
      'Title48=${lastWidth}x$lastHeight',
    );
  }

  static bool _plausibleDimensions(int width, int height) {
    return width > 0 &&
        height > 0 &&
        width <= maxMapDimension &&
        height <= maxMapDimension;
  }

  static MapHeader _parseHeader(
    Uint8List bytes,
    MapHeaderLayout layout,
  ) {
    final data = ByteData.sublistView(bytes);
    if (layout == MapHeaderLayout.title48ThenDimensions) {
      final rawTitle = bytes.sublist(0, 48);
      final title = String.fromCharCodes(rawTitle)
          .replaceAll('\u0000', '')
          .trim();
      return MapHeader(
        width: data.getInt16(48, Endian.little),
        height: data.getInt16(50, Endian.little),
        title: title,
        layout: layout,
        rawBytes: Uint8List.fromList(bytes.sublist(0, headerSize)),
      );
    }

    // MirGo / Delphi TMapHeader: Word Width, Word Height, Byte TitleLen,
    // Title[16], TDateTime(8), Reserved[23]，总计 52 字节。
    final titleLength = bytes[4].clamp(0, 16);
    final title = String.fromCharCodes(bytes.sublist(5, 5 + titleLength))
        .replaceAll('\u0000', '')
        .trim();
    return MapHeader(
      width: data.getUint16(0, Endian.little),
      height: data.getUint16(2, Endian.little),
      title: title,
      layout: layout,
      rawBytes: Uint8List.fromList(bytes.sublist(0, headerSize)),
    );
  }
}

/// 延迟导入 dart:io 的小包装；MAP 解析器本身仍可直接用 fromBytes。
class _MapFileReader {
  _MapFileReader(this.path);

  final String path;

  Future<Uint8List> read() async {
    // 使用 dart:io File 的完整字节读取，文件句柄由 readAsBytes 管理。
    return await _readMapBytes(path);
  }
}

Future<Uint8List> _readMapBytes(String path) async {
  // dart:io 在文件访问入口统一读取，便于后续替换 Android SAF 数据源。
  // ignore: avoid_dynamic_calls
  return await _mapFileRead(path);
}
