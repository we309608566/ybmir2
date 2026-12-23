import 'dart:typed_data';

/// MirGo internal/mapformat/map.go 的 52 字节 Header。
class MapHeader {
  const MapHeader({
    required this.width,
    required this.height,
    required this.titleLength,
    required this.titleBytes,
    required this.updateDate,
    required this.reserved,
  });

  /// 0..1：uint16 little-endian。
  final int width;

  /// 2..3：uint16 little-endian。
  final int height;

  /// 4：标题有效字节数。
  final int titleLength;

  /// 5..20：固定 16 字节标题原始字节；不猜测字符编码。
  final Uint8List titleBytes;

  /// 21..28：float64 little-endian。
  final double updateDate;

  /// 29..51：23 字节保留区。
  final Uint8List reserved;

  /// 与 MirGo Go struct 一致，保留标题原始字节供上层按明确编码处理。
  String get titleBytesHex => titleBytes
      .map((value) => value.toRadixString(16).padLeft(2, '0'))
      .join(' ');

  static const int byteLength = 52;
}

/// MirGo TMapUnitInfo 的 12 字节核心字段。更大的记录步长只跳过扩展尾字节。
class Tile {
  const Tile({
    required this.backImageRaw,
    required this.midImageRaw,
    required this.frontImageRaw,
    required this.doorIndex,
    required this.doorOffset,
    required this.aniFrame,
    required this.aniTick,
    required this.area,
    required this.light,
  });

  /// 0..1：BkImg，bit15 碰撞，低 15 位 1-based 图像号。
  final int backImageRaw;

  /// 2..3：MidImg，低 15 位 1-based 图像号。
  final int midImageRaw;

  /// 4..5：FrImg，bit15 碰撞，低 15 位 1-based 图像号。
  final int frontImageRaw;

  /// 6：bit7 有门，低 7 位门组 ID。
  final int doorIndex;

  /// 7：bit7 门开启，低 7 位偏移。
  final int doorOffset;

  /// 8：bit7 Alpha 混合，低 7 位动画帧数。
  final int aniFrame;

  /// 9：动画间隔。
  final int aniTick;

  /// 10：Objects 区域号。
  final int area;

  /// 11：光照等级。
  final int light;

  int get backImage => (backImageRaw & 0x7fff) - 1;
  int get midImage => (midImageRaw & 0x7fff) - 1;
  int get frontImage => (frontImageRaw & 0x7fff) - 1;

  bool get collision =>
      (backImageRaw & 0x8000) != 0 || (frontImageRaw & 0x8000) != 0;

  bool get hasDoor => (doorIndex & 0x80) != 0;
  int get doorGroupId => doorIndex & 0x7f;
  bool get doorOpen => (doorOffset & 0x80) != 0;
  int get doorPositionOffset => doorOffset & 0x7f;
  bool get alphaBlend => (aniFrame & 0x80) != 0;
  int get animationFrames => aniFrame & 0x7f;

  static const int coreByteLength = 12;
}

/// 诊断投影而非文件内独立对象结构：坐标来自 Tile，图片来自 FrImg。
/// MirGo map.go 没有 MapObject struct、对象区或 Z 高度字段。
class MapObject {
  const MapObject({
    required this.x,
    required this.y,
    required this.imageIndex,
    required this.area,
    required this.aniFrame,
    required this.aniTick,
  });

  final int x;
  final int y;
  final int imageIndex;
  final int area;
  final int aniFrame;
  final int aniTick;
}

/// MirGo CellInfo：将 Cell 原始索引拆分为资源库和 0-based 帧索引。
class CellInfo {
  const CellInfo({
    required this.backLib,
    required this.backImage,
    required this.collision,
    required this.middleLib,
    required this.middleImage,
    required this.frontLib,
    required this.frontImage,
    required this.frontArea,
    required this.frontAniFrame,
    required this.frontAniTick,
    required this.frontDoorOffset,
    required this.frontDoorIndex,
    required this.door,
    required this.light,
  });

  static const int noLibrary = -1;
  static const int libTiles = 0;
  static const int libSmTiles = 1;
  static const int libObjects = 2;

  final int backLib;
  final int backImage;
  final bool collision;
  final int middleLib;
  final int middleImage;
  final int frontLib;
  final int frontImage;
  final int frontArea;
  final int frontAniFrame;
  final int frontAniTick;
  final int frontDoorOffset;
  final int frontDoorIndex;
  final int door;
  final int light;

  factory CellInfo.fromTile(Tile raw) {
    final backImage = (raw.backImageRaw & 0x7fff) - 1;
    final middleImage = (raw.midImageRaw & 0x7fff) - 1;
    final frontImage = (raw.frontImageRaw & 0x7fff) - 1;
    final hasFront = frontImage >= 0;

    return CellInfo(
      backLib: backImage >= 0 ? libTiles : noLibrary,
      backImage: backImage,
      collision: (raw.backImageRaw & 0x8000) != 0 ||
          (raw.frontImageRaw & 0x8000) != 0,
      middleLib: middleImage >= 0 ? libSmTiles : noLibrary,
      middleImage: middleImage,
      frontLib: hasFront ? libObjects : noLibrary,
      frontImage: frontImage,
      frontArea: hasFront ? raw.area : 0,
      frontAniFrame: hasFront ? raw.aniFrame : 0,
      frontAniTick: hasFront ? raw.aniTick : 0,
      frontDoorOffset: hasFront ? raw.doorOffset : 0,
      frontDoorIndex: hasFront ? raw.doorIndex : 0,
      door: raw.doorIndex,
      light: raw.light,
    );
  }
}
