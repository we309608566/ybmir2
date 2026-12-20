import 'dart:convert';
import 'dart:typed_data';

/// Delphi 原版 MapUnit.pas 中 TMapHeader = packed record 的逐字节映射。
///
/// Delphi 固定提交：lzxsz/MIR2
/// 98711dad31567d9a7e272956f6c5a2487000848b
/// 源文件：GameOfMir/MirClient/MapUnit.pas
///
/// 注意：Delphi 的 String[16] 是 ShortString，内存占 17 字节：
/// 1 字节长度 + 最多 16 字节内容。不能误写成固定 16 字节 C 字符串。
class MapHeader {
  const MapHeader({
    required this.wWidth,
    required this.wHeight,
    required this.titleLength,
    required this.titleBytes,
    required this.updateDate,
    required this.reserved,
  });

  /// 偏移 0..1：Delphi Word，2 字节，小端序。
  final int wWidth;

  /// 偏移 2..3：Delphi Word，2 字节，小端序。
  final int wHeight;

  /// 偏移 4：Delphi ShortString[16] 的长度前缀。
  final int titleLength;

  /// 偏移 5..20：标题内容区，固定 16 字节；保留原始字节。
  final Uint8List titleBytes;

  /// 偏移 21..28：Delphi TDateTime，本质为 8 字节 Double，小端序。
  final double updateDate;

  /// 偏移 29..51：array[0..22] of Char，23 字节。
  final Uint8List reserved;

  /// 仅作日志展示。Delphi Char 字节依赖 Windows 系统代码页；
  /// 这里保留原始 titleBytes，Latin-1 展示不作为编码正确性的依据。
  String get titleForDiagnostics {
    final length = titleLength.clamp(0, 16).toInt();
    return latin1.decode(titleBytes.sublist(0, length), allowInvalid: true);
  }

  /// SizeOf(TMapHeader) = 2 + 2 + 17 + 8 + 23 = 52。
  static const int byteLength = 52;

  /// 手动模拟 Delphi packed record 的连续字段布局。
  factory MapHeader.fromByteData(ByteData data, int offset) {
    if (offset < 0 || offset + byteLength > data.lengthInBytes) {
      throw RangeError('TMapHeader 数据越界：offset=$offset');
    }
    var cursor = offset;

    final width = data.getUint16(cursor, Endian.little);
    cursor += 2;

    final height = data.getUint16(cursor, Endian.little);
    cursor += 2;

    // String[16] = 1 字节长度前缀 + 16 字节字符存储区。
    final titleLength = data.getUint8(cursor);
    cursor += 1;

    final titleBytes = Uint8List(cursor + 16 <= data.lengthInBytes ? 16 : 0);
    if (titleBytes.length != 16) {
      throw RangeError('TMapHeader 标题区越界，offset=$offset');
    }
    for (var i = 0; i < 16; i++) {
      titleBytes[i] = data.getUint8(cursor);
      cursor += 1;
    }

    final updateDate = data.getFloat64(cursor, Endian.little);
    cursor += 8;

    final reserved = Uint8List(23);
    for (var i = 0; i < 23; i++) {
      reserved[i] = data.getUint8(cursor);
      cursor += 1;
    }

    if (cursor - offset != byteLength) {
      throw StateError('TMapHeader packed size 错误：${cursor - offset}');
    }

    return MapHeader(
      wWidth: width,
      wHeight: height,
      titleLength: titleLength,
      titleBytes: titleBytes,
      updateDate: updateDate,
      reserved: reserved,
    );
  }
}

/// Delphi 原版 MapUnit.pas 中 TMapInfo = packed record。
///
/// 三个 Word + 六个 Byte，SizeOf(TMapInfo) 精确等于 12 字节。
/// 不使用 Dart 自动对齐，也不根据文件大小猜测其他 Tile 版本。
class Tile {
  const Tile({
    required this.wBkImg,
    required this.wMidImg,
    required this.wFrImg,
    required this.btDoorIndex,
    required this.btDoorOffset,
    required this.btAniFrame,
    required this.btAniTick,
    required this.btArea,
    required this.btLight,
  });

  /// 偏移 0..1：Word，背景地表图像 ID。
  final int wBkImg;

  /// 偏移 2..3：Word，中间层图像 ID。
  final int wMidImg;

  /// 偏移 4..5：Word，前景图像 ID。
  final int wFrImg;

  /// 偏移 6：Byte，$80 表示门标记，低 7 位为门编号。
  final int btDoorIndex;

  /// 偏移 7：Byte，$80 表示门开状态，低 7 位为偏移。
  final int btDoorOffset;

  /// 偏移 8：Byte，$80 表示 Alpha 绘制，低 7 位为动画帧数。
  final int btAniFrame;

  /// 偏移 9：Byte，动画 Tick。
  final int btAniTick;

  /// 偏移 10：Byte，Objects 资源区域编号。
  final int btArea;

  /// 偏移 11：Byte，光照等级。
  final int btLight;

  /// Delphi TMapInfo packed record 的 SizeOf。
  static const int byteLength = 12;

  /// 对应 Delphi DrawTileMap/CanMove 等代码的高位掩码。
  int get backImageId => wBkImg & 0x7fff;
  int get midImageId => wMidImg;
  int get frontImageId => wFrImg & 0x7fff;
  bool get backBlocked => (wBkImg & 0x8000) != 0;
  bool get frontBlocked => (wFrImg & 0x8000) != 0;
  bool get hasDoor => (btDoorIndex & 0x80) != 0;
  int get doorId => btDoorIndex & 0x7f;
  bool get doorOpen => (btDoorOffset & 0x80) != 0;
  bool get alphaBlend => (btAniFrame & 0x80) != 0;
  int get animationFrameCount => btAniFrame & 0x7f;

  /// 手动模拟 Delphi TMapInfo packed record。
  factory Tile.fromByteData(ByteData data, int offset) {
    var cursor = offset;

    final back = data.getUint16(cursor, Endian.little);
    cursor += 2;

    final middle = data.getUint16(cursor, Endian.little);
    cursor += 2;

    final front = data.getUint16(cursor, Endian.little);
    cursor += 2;

    final doorIndex = data.getUint8(cursor);
    cursor += 1;

    final doorOffset = data.getUint8(cursor);
    cursor += 1;

    final aniFrame = data.getUint8(cursor);
    cursor += 1;

    final aniTick = data.getUint8(cursor);
    cursor += 1;

    final area = data.getUint8(cursor);
    cursor += 1;

    final light = data.getUint8(cursor);
    cursor += 1;

    if (cursor - offset != byteLength) {
      throw StateError('TMapInfo packed size 错误：${cursor - offset}');
    }

    return Tile(
      wBkImg: back,
      wMidImg: middle,
      wFrImg: front,
      btDoorIndex: doorIndex,
      btDoorOffset: doorOffset,
      btAniFrame: aniFrame,
      btAniTick: aniTick,
      btArea: area,
      btLight: light,
    );
  }
}
