import 'dart:io';
import 'dart:typed_data';

import 'map_format.dart';

/// 严格复刻 Delphi MapUnit.pas 的 .MAP 文件读取布局。
///
/// Delphi LoadMapArr：
///   FileRead(Header, SizeOf(TMapHeader));
///   nAline := SizeOf(TMapInfo) * Header.wHeight;
///   FileSeek(SizeOf(TMapHeader) + nAline * I +
///            SizeOf(TMapInfo) * nTy, 0);
///
/// 因此文件按列优先存储：fileIndex = x * Height + y。
/// Delphi 的 TMapInfo 固定 12 字节；本解析器不猜测 14/16/20 字节版本。
class MapParser {
  MapParser._();

  static const int headerSize = MapHeader.byteLength;
  static const int tileSize = Tile.byteLength;

  static Future<MapParseResult> parse(
    String path, {
    void Function(String message)? onLog,
  }) async {
    final logs = <String>[];

    void log(String message) {
      logs.add(message);
      onLog?.call(message);
    }

    final file = File(path);
    if (!await file.exists()) {
      throw FileSystemException('地图文件不存在', path);
    }

    final bytes = await file.readAsBytes();
    final data = ByteData.sublistView(bytes);

    log('[SOURCE] Delphi MapUnit.pas / TMapHeader + TMapInfo');
    log('[SOURCE] 固定提交：98711dad31567d9a7e272956f6c5a2487000848b');
    log('[FILE] $path');
    log('[FILE] 实际大小：${bytes.length} bytes');

    if (bytes.length < headerSize) {
      throw const FormatException('文件小于 Delphi TMapHeader 的 52 字节');
    }

    // Delphi TMapHeader packed record，起始偏移 0。
    final header = MapHeader.fromByteData(data, 0);
    log('[HEADER] SizeOf(TMapHeader)=${MapHeader.byteLength}');
    log('[HEADER] wWidth=${header.wWidth}, wHeight=${header.wHeight}');
    log('[HEADER] sTitle 长度前缀=${header.titleLength}');
    log('[HEADER] sTitle 原始字节=${_hex(header.titleBytes)}');
    log('[HEADER] sTitle Latin-1 诊断显示="${header.titleForDiagnostics}"');
    log('[HEADER] UpdateDate(TDateTime Double)=${header.updateDate}');
    log('[HEADER] Reserved[0..22]=${header.reserved.length} bytes');

    if (header.wWidth == 0 || header.wHeight == 0) {
      throw FormatException(
        'Delphi Word 地图尺寸无效：${header.wWidth}x${header.wHeight}',
      );
    }

    final cellCount = header.wWidth * header.wHeight;
    final tileDataSize = cellCount * tileSize;
    final expectedSize = headerSize + tileDataSize;
    final sizeDifference = bytes.length - expectedSize;

    log('[LAYOUT] SizeOf(TMapInfo)=${Tile.byteLength} bytes（Delphi packed record）');
    log('[LAYOUT] Tile 数量=$cellCount');
    log('[LAYOUT] Tile 数据大小=$tileDataSize bytes');
    log('[SIZE] Delphi 理论文件大小=52 + (${header.wWidth} * ${header.wHeight} * 12)');
    log('[SIZE] 理论大小=$expectedSize bytes；实际大小=${bytes.length} bytes');

    if (sizeDifference == 0) {
      log('[SIZE][PASS] 文件大小与 Delphi TMapHeader + TMapInfo 数组完全一致。');
    } else if (sizeDifference > 0) {
      log('[SIZE][ERROR] 文件比 Delphi 理论布局多出 $sizeDifference bytes。');
      log('[SIZE][NOTE] Delphi MapUnit.pas 未定义 Tile 后的 TMapObject/Object 区；'
          '不会把尾随数据擅自解释成对象表。');
    } else {
      log('[SIZE][ERROR] 文件比 Delphi 理论布局少 ${-sizeDifference} bytes，'
          'Tile 数组被截断，不能完整解析。');
      throw FormatException(
        '地图文件截断：需要至少 $expectedSize bytes，实际 ${bytes.length} bytes',
      );
    }

    // Delphi TMapInfo 从偏移 52 紧接排列，每条固定 12 字节。
    // 保持文件列优先顺序，以便与 Delphi m_MArr[x,y] 对照。
    const emptyTile = Tile(
      wBkImg: 0,
      wMidImg: 0,
      wFrImg: 0,
      btDoorIndex: 0,
      btDoorOffset: 0,
      btAniFrame: 0,
      btAniTick: 0,
      btArea: 0,
      btLight: 0,
    );
    final tiles = List<Tile>.filled(cellCount, emptyTile);

    for (var x = 0; x < header.wWidth; x++) {
      for (var y = 0; y < header.wHeight; y++) {
        final fileIndex = x * header.wHeight + y;
        final offset = headerSize + fileIndex * tileSize;
        tiles[fileIndex] = Tile.fromByteData(data, offset);
      }
    }

    // 前三个记录按 Delphi 文件读取顺序输出，即第一列的 y=0、1、2。
    for (var i = 0; i < tiles.length && i < 3; i++) {
      final x = i ~/ header.wHeight;
      final y = i % header.wHeight;
      final tile = tiles[i];
      log('[TILE#$i] 坐标=($x,$y) '
          'wBkImg=0x${_hexWord(tile.wBkImg)} '
          'wMidImg=0x${_hexWord(tile.wMidImg)} '
          'wFrImg=0x${_hexWord(tile.wFrImg)} '
          'DoorIndex=0x${_hexByte(tile.btDoorIndex)} '
          'DoorOffset=0x${_hexByte(tile.btDoorOffset)} '
          'AniFrame=0x${_hexByte(tile.btAniFrame)} '
          'AniTick=${tile.btAniTick} Area=${tile.btArea} Light=${tile.btLight}');
    }

    log('[ORDER] 文件索引=fileIndex=x*Height+y（列优先），与 Delphi LoadMapArr 的 FileSeek 公式一致。');
    log('[OBJECT] Delphi MapUnit.pas 未定义独立 TMapObject 记录或对象区。');
    log('[DONE] 已按 Delphi 固定 52 字节 Header + 12 字节 TMapInfo 解析。'
        '文件大小匹配不等于已验证每张地图的素材索引含义。');

    return MapParseResult(
      path: path,
      fileSize: bytes.length,
      expectedFileSize: expectedSize,
      sizeMatches: sizeDifference == 0,
      header: header,
      tiles: List<Tile>.unmodifiable(tiles),
      logs: List<String>.unmodifiable(logs),
    );
  }

  static String _hex(Uint8List bytes) =>
      bytes.map(_hexByte).join(' ');

  static String _hexByte(int value) =>
      value.toRadixString(16).padLeft(2, '0').toUpperCase();

  static String _hexWord(int value) =>
      value.toRadixString(16).padLeft(4, '0').toUpperCase();
}

class MapParseResult {
  const MapParseResult({
    required this.path,
    required this.fileSize,
    required this.expectedFileSize,
    required this.sizeMatches,
    required this.header,
    required this.tiles,
    required this.logs,
  });

  final String path;
  final int fileSize;
  final int expectedFileSize;
  final bool sizeMatches;
  final MapHeader header;

  /// 文件原始列优先顺序：tiles[x * height + y]。
  final List<Tile> tiles;

  /// 获取与 Delphi m_MArr[x,y] 对应的瓦片。
  Tile tileAt(int x, int y) {
    if (x < 0 || x >= header.wWidth || y < 0 || y >= header.wHeight) {
      throw RangeError('地图坐标越界：($x,$y)');
    }
    return tiles[x * header.wHeight + y];
  }

  final List<String> logs;
}
