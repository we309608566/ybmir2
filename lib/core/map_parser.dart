import 'dart:io' as io;
import 'dart:typed_data';

/// Mir2 MAP 固定 52 字节文件头。
class MapHeader {
  const MapHeader({
    required this.width,
    required this.height,
    required this.titleLength,
    required this.title,
    required this.updateDate,
    required this.reserved,
    required this.rawBytes,
  });

  final int width;
  final int height;
  final int titleLength;
  final String title;
  final double updateDate;
  final Uint8List reserved;
  final Uint8List rawBytes;
}

/// 一个 12 字节地图格子（TMapUnitInfo）。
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

  /// 原始 Word 图像 ID。bit15 可能携带碰撞标记，不能在解析时清除。
  final int backImage;
  final int midImage;
  final int frontImage;

  final int doorIndex;
  final int doorOffset;
  final int aniFrame;
  final int aniTick;
  final int area;
  final int light;

  /// 图像编号从 1 开始；0 表示该层没有图像。
  int? get backImageIndex => _imageIndex(backImage);
  int? get midImageIndex => _imageIndex(midImage);
  int? get frontImageIndex => _imageIndex(frontImage);

  bool get hasBackCollision => (backImage & 0x8000) != 0;
  bool get hasFrontCollision => (frontImage & 0x8000) != 0;
  bool get hasDoor => (doorIndex & 0x80) != 0;
  bool get isDoorOpen => (doorOffset & 0x80) != 0;
  bool get hasAlphaBlend => (aniFrame & 0x80) != 0;
  int get animationFrames => aniFrame & 0x7f;
  int get doorGroup => doorIndex & 0x7f;
  int get doorFrameOffset => doorOffset & 0x7f;

  static int? _imageIndex(int raw) {
    final oneBased = raw & 0x7fff;
    return oneBased == 0 ? null : oneBased - 1;
  }
}

/// 传奇 MAP 解析器。
///
/// 文件头为 52 字节，Tile 为 12 字节。
/// 磁盘 Tile 顺序严格按列优先：index = x * Height + y。
class MapParser {
  MapParser._({
    required this.header,
    required this.tiles,
  });

  static const int headerSize = 52;
  static const int tileSize = 12;
  static const int maxDimension = 8192;

  final MapHeader header;
  final List<MapTile> tiles;

  int get width => header.width;
  int get height => header.height;
  int get tileCount => tiles.length;
  String get title => header.title;

  factory MapParser.fromBytes(Uint8List bytes) {
    if (bytes.length < headerSize) {
      throw FormatException('MAP 文件头不足 52 字节：${bytes.length}');
    }

    final data = ByteData.sublistView(bytes);
    final width = data.getUint16(0, Endian.little);
    final height = data.getUint16(2, Endian.little);
    final titleLength = bytes[4];
    if (width == 0 ||
        height == 0 ||
        width > maxDimension ||
        height > maxDimension) {
      throw FormatException('MAP 尺寸无效：${width}x$height');
    }
    if (titleLength > 16) {
      throw FormatException('MAP TitleLen 超出 16：$titleLength');
    }

    final count = width * height;
    final expectedLength = headerSize + count * tileSize;
    if (bytes.length != expectedLength) {
      throw FormatException(
        'MAP 文件长度不匹配：期望 $expectedLength，实际 ${bytes.length} '
        '（尺寸 ${width}x$height，Tile=$tileSize 字节）',
      );
    }

    final titleBytes = bytes.sublist(5, 5 + titleLength);
    final title = String.fromCharCodes(titleBytes)
        .replaceAll('\u0000', '')
        .trim();
    final date = data.getFloat64(21, Endian.little);
    final reserved = Uint8List.fromList(bytes.sublist(29, 52));

    final tiles = List<MapTile>.generate(count, (index) {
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
      header: MapHeader(
        width: width,
        height: height,
        titleLength: titleLength,
        title: title,
        updateDate: date,
        reserved: reserved,
        rawBytes: Uint8List.fromList(bytes.sublist(0, headerSize)),
      ),
      tiles: tiles,
    );
  }

  static Future<MapParser> fromFile(String path) async {
    final bytes = await io.File(path).readAsBytes();
    return MapParser.fromBytes(bytes);
  }

  /// 获取 (x,y) 格子。越界直接抛出 RangeError，避免错误坐标读到别的格子。
  MapTile getTile(int x, int y) {
    if (x < 0 || x >= width || y < 0 || y >= height) {
      throw RangeError('MAP 坐标越界：($x,$y)，尺寸：${width}x$height');
    }
    return tiles[x * height + y];
  }

  /// 返回列优先数组中的原始 Tile 索引，供高频地图循环复用。
  int getTileIndex(int x, int y) {
    if (x < 0 || x >= width || y < 0 || y >= height) {
      throw RangeError('MAP 坐标越界：($x,$y)，尺寸：${width}x$height');
    }
    return x * height + y;
  }
}
