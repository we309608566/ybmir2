import 'dart:io' as io;
import 'dart:typed_data';

/// Mir2 MAP 固定 52 字节文件头。头部只保留一份，不为每个 Tile 创建对象。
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

/// MAP 的 SoA 数据容器。
///
/// 所有格子字段按列优先连续存储：index = x * height + y。
/// 图像字段使用 Uint16List，保留原始 Word 的 bit15 碰撞标记；
/// flags 将常用标志压入一个字节，其他原始字段也分别存储，避免丢失信息。
class MapData {
  MapData._({
    required this.header,
    required this.backImages,
    required this.midImages,
    required this.frontImages,
    required this.flags,
    required this.doorIndices,
    required this.doorOffsets,
    required this.animationFrames,
    required this.animationTicks,
    required this.areas,
    required this.lights,
  });

  static const int headerSize = 52;
  static const int tileSize = 12;
  static const int maxDimension = 8192;

  static const int flagBackCollision = 1 << 0;
  static const int flagFrontCollision = 1 << 1;
  static const int flagHasDoor = 1 << 2;
  static const int flagDoorOpen = 1 << 3;
  static const int flagAlphaBlend = 1 << 4;

  final MapHeader header;

  /// 原始 16-bit 图像字段，包含 bit15 标记。
  final Uint16List backImages;
  final Uint16List midImages;
  final Uint16List frontImages;

  /// bit0 Back 碰撞，bit1 Front 碰撞，bit2 门，bit3 门开启，bit4 Alpha。
  final Uint8List flags;

  /// MAP Tile 剩余字段，逐字段 SoA 存储。
  final Uint8List doorIndices;
  final Uint8List doorOffsets;
  final Uint8List animationFrames;
  final Uint8List animationTicks;
  final Uint8List areas;
  final Uint8List lights;

  int get width => header.width;
  int get height => header.height;
  int get tileCount => backImages.length;
  String get title => header.title;

  factory MapData.fromBytes(Uint8List bytes) {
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

    final back = Uint16List(count);
    final mid = Uint16List(count);
    final front = Uint16List(count);
    final flags = Uint8List(count);
    final doorIndex = Uint8List(count);
    final doorOffset = Uint8List(count);
    final aniFrame = Uint8List(count);
    final aniTick = Uint8List(count);
    final area = Uint8List(count);
    final light = Uint8List(count);

    for (var index = 0; index < count; index++) {
      final offset = headerSize + index * tileSize;
      final backValue = data.getUint16(offset, Endian.little);
      final frontValue = data.getUint16(offset + 4, Endian.little);
      final doorValue = bytes[offset + 6];
      final doorOffsetValue = bytes[offset + 7];
      final animationValue = bytes[offset + 8];

      back[index] = backValue;
      mid[index] = data.getUint16(offset + 2, Endian.little);
      front[index] = frontValue;
      doorIndex[index] = doorValue;
      doorOffset[index] = doorOffsetValue;
      aniFrame[index] = animationValue;
      aniTick[index] = bytes[offset + 9];
      area[index] = bytes[offset + 10];
      light[index] = bytes[offset + 11];

      var tileFlags = 0;
      if ((backValue & 0x8000) != 0) tileFlags |= flagBackCollision;
      if ((frontValue & 0x8000) != 0) tileFlags |= flagFrontCollision;
      if ((doorValue & 0x80) != 0) tileFlags |= flagHasDoor;
      if ((doorOffsetValue & 0x80) != 0) tileFlags |= flagDoorOpen;
      if ((animationValue & 0x80) != 0) tileFlags |= flagAlphaBlend;
      flags[index] = tileFlags;
    }

    return MapData._(
      header: MapHeader(
        width: width,
        height: height,
        titleLength: titleLength,
        title: title,
        updateDate: date,
        reserved: Uint8List.fromList(bytes.sublist(29, 52)),
        rawBytes: Uint8List.fromList(bytes.sublist(0, headerSize)),
      ),
      backImages: back,
      midImages: mid,
      frontImages: front,
      flags: flags,
      doorIndices: doorIndex,
      doorOffsets: doorOffset,
      animationFrames: aniFrame,
      animationTicks: aniTick,
      areas: area,
      lights: light,
    );
  }

  static Future<MapData> fromFile(String path) async {
    final bytes = await io.File(path).readAsBytes();
    return MapData.fromBytes(bytes);
  }

  /// 列优先索引。越界立即报错，避免错误坐标读到相邻列。
  int getTileIndex(int x, int y) {
    if (x < 0 || x >= width || y < 0 || y >= height) {
      throw RangeError('MAP 坐标越界：($x,$y)，尺寸：${width}x$height');
    }
    return x * height + y;
  }

  /// 返回原始 16-bit 图像 ID（包含 bit15 标记）。
  int getBackImageRaw(int x, int y) => backImages[getTileIndex(x, y)];
  int getMidImageRaw(int x, int y) => midImages[getTileIndex(x, y)];
  int getFrontImageRaw(int x, int y) => frontImages[getTileIndex(x, y)];

  /// 返回 0-based WIL 图片索引；0 表示空图，碰撞 bit 不作为索引部分。
  int? getBackImage(int x, int y) => _toImageIndex(getBackImageRaw(x, y));
  int? getMidImage(int x, int y) => _toImageIndex(getMidImageRaw(x, y));
  int? getFrontImage(int x, int y) => _toImageIndex(getFrontImageRaw(x, y));

  /// 高频渲染接口：返回 -1 表示空图，避免 nullable 分支。
  int backImageAt(int index) => _toImageIndex(backImages[index]) ?? -1;
  int midImageAt(int index) => _toImageIndex(midImages[index]) ?? -1;
  int frontImageAt(int index) => _toImageIndex(frontImages[index]) ?? -1;

  int getFlags(int x, int y) => flags[getTileIndex(x, y)];
  bool hasBackCollision(int x, int y) =>
      (getFlags(x, y) & flagBackCollision) != 0;
  bool hasFrontCollision(int x, int y) =>
      (getFlags(x, y) & flagFrontCollision) != 0;
  bool hasDoor(int x, int y) => (getFlags(x, y) & flagHasDoor) != 0;
  bool isDoorOpen(int x, int y) => (getFlags(x, y) & flagDoorOpen) != 0;
  bool hasAlphaBlend(int x, int y) =>
      (getFlags(x, y) & flagAlphaBlend) != 0;

  int getDoorGroup(int x, int y) =>
      doorIndices[getTileIndex(x, y)] & 0x7f;
  int getDoorFrameOffset(int x, int y) =>
      doorOffsets[getTileIndex(x, y)] & 0x7f;
  int getAnimationFrameCount(int x, int y) =>
      animationFrames[getTileIndex(x, y)] & 0x7f;
  int getAnimationTick(int x, int y) => animationTicks[getTileIndex(x, y)];
  int getArea(int x, int y) => areas[getTileIndex(x, y)];
  int getLight(int x, int y) => lights[getTileIndex(x, y)];

  static int? _toImageIndex(int raw) {
    final oneBased = raw & 0x7fff;
    return oneBased == 0 ? null : oneBased - 1;
  }
}

/// 兼容现有调用点：MapParser.fromFile/fromBytes 仍指向 SoA MapData，
/// 不再存在 List<MapTile> 或逐格对象。
typedef MapParser = MapData;
