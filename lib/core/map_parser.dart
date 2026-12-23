import 'dart:io';
import 'dart:typed_data';

import 'map_format.dart';

/// 对 pyq0109/mirgo internal/mapformat/map.go 的 Dart 映射。
class MapParser {
  MapParser._();

  static const int _headerSize = MapHeader.byteLength;
  static const int _tileCoreSize = Tile.coreByteLength;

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

    log('[MAP] 文件：$path');
    log('[MAP] 实际大小：${bytes.length} bytes');
    if (bytes.length < _headerSize) {
      throw FormatException('文件不足 $_headerSize 字节，无法读取 MirGo 地图头');
    }

    // Go encoding/binary 按字段顺序读取，不存在 C struct 内存对齐填充。
    final width = data.getUint16(0, Endian.little);
    final height = data.getUint16(2, Endian.little);
    final titleLength = data.getUint8(4);
    final titleBytes = Uint8List.fromList(bytes.sublist(5, 21));
    final updateDate = data.getFloat64(21, Endian.little);
    final reserved = Uint8List.fromList(bytes.sublist(29, 52));

    final header = MapHeader(
      width: width,
      height: height,
      titleLength: titleLength,
      titleBytes: titleBytes,
      updateDate: updateDate,
      reserved: reserved,
    );

    log('[HEADER] 长度=52, Width=$width, Height=$height');
    log('[HEADER] TitleLen=$titleLength, TitleBytes(hex)=${header.titleBytesHex}');
    log('[HEADER] UpdateDate(float64)=$updateDate, Reserved=${reserved.length} bytes');

    if (width == 0 || height == 0) {
      throw FormatException('地图宽高不能为 0：${width}x$height');
    }

    final totalCells = width * height;
    final remaining = bytes.length - _headerSize;

    // 与 MirGo map.go 相同：优先匹配 12/14/20，否则接受整除且步长 >= 12。
    final int stride;
    if (remaining == totalCells * 12) {
      stride = 12;
    } else if (remaining == totalCells * 14) {
      stride = 14;
    } else if (remaining == totalCells * 20) {
      stride = 20;
    } else if (remaining % totalCells == 0 &&
        remaining ~/ totalCells >= _tileCoreSize) {
      stride = remaining ~/ totalCells;
    } else {
      throw FormatException(
        '无法按 MirGo 规则推导 Tile 步长：remaining=$remaining, cells=$totalCells',
      );
    }

    final expectedSize = _headerSize + totalCells * stride;
    log('[LAYOUT] Tile 核心字段=12 bytes，文件记录步长=$stride bytes，数量=$totalCells');
    log('[LAYOUT] 独立对象数据区=0 bytes（MirGo map.go 未定义该区域）');
    log(
      '[SIZE] 理论大小=$expectedSize bytes；实际大小=${bytes.length} bytes；匹配=${expectedSize == bytes.length}',
    );

    const empty = Tile(
      backImageRaw: 0,
      midImageRaw: 0,
      frontImageRaw: 0,
      doorIndex: 0,
      doorOffset: 0,
      aniFrame: 0,
      aniTick: 0,
      area: 0,
      light: 0,
    );
    final tiles = List<Tile>.filled(totalCells, empty);

    // MirGo 文件列优先，内存数组转为 row-major：index = y * width + x。
    for (var x = 0; x < width; x++) {
      for (var y = 0; y < height; y++) {
        final offset = _headerSize + (x * height + y) * stride;
        final index = y * width + x;

        tiles[index] = Tile(
          backImageRaw: data.getUint16(offset, Endian.little),
          midImageRaw: data.getUint16(offset + 2, Endian.little),
          frontImageRaw: data.getUint16(offset + 4, Endian.little),
          doorIndex: data.getUint8(offset + 6),
          doorOffset: data.getUint8(offset + 7),
          aniFrame: data.getUint8(offset + 8),
          aniTick: data.getUint8(offset + 9),
          area: data.getUint8(offset + 10),
          light: data.getUint8(offset + 11),
        );
      }
    }

    // MirGo parseCells：将原始 Tile 转换为资源库/帧索引信息。
    final cellInfos = tiles.map(CellInfo.fromTile).toList(growable: false);

    // 输出前 3 个 row-major Tile，并同时标出坐标。
    for (var i = 0; i < tiles.length && i < 3; i++) {
      final tile = tiles[i];
      final x = i % width;
      final y = i ~/ width;
      log(
        '[TILE#$i] X=$x, Y=$y, BackImage=${tile.backImage}, '
        'MidImage=${tile.midImage}, FrontImage=${tile.frontImage}',
      );
    }

    // 仅从 FrImg 派生诊断引用；不是 .map 文件中的独立 MapObject 数组。
    final objects = <MapObject>[];
    for (var y = 0; y < height; y++) {
      for (var x = 0; x < width; x++) {
        final tile = tiles[y * width + x];
        if (tile.frontImage >= 0) {
          objects.add(
            MapObject(
              x: x,
              y: y,
              imageIndex: tile.frontImage,
              area: tile.area,
              aniFrame: tile.aniFrame,
              aniTick: tile.aniTick,
            ),
          );
        }
      }
    }

    log('[OBJECT] FrImg 派生引用数=${objects.length}；非独立对象数据区');
    for (var i = 0; i < objects.length && i < 3; i++) {
      final object = objects[i];
      log(
        '[OBJECT#$i] X=${object.x}, Y=${object.y}, '
        'ImageIndex=${object.imageIndex}, Area=${object.area}, '
        'AniFrame=${object.aniFrame}, AniTick=${object.aniTick}',
      );
    }

    log('[DONE] 结构解析结束；尚未验证真实地图文件或 WIL 图片映射。');

    return MapParseResult(
      path: path,
      fileSize: bytes.length,
      detectedTileSize: stride,
      header: header,
      tiles: tiles,
      cellInfos: cellInfos,
      objects: objects,
      logs: List<String>.unmodifiable(logs),
    );
  }
}

class MapParseResult {
  const MapParseResult({
    required this.path,
    required this.fileSize,
    required this.detectedTileSize,
    required this.header,
    required this.tiles,
    required this.cellInfos,
    required this.objects,
    required this.logs,
  });

  final String path;
  final int fileSize;
  final int detectedTileSize;
  final MapHeader header;
  final List<Tile> tiles;
  final List<CellInfo> cellInfos;

  /// 从 FrImg 推导的诊断引用，并非文件中的对象表。
  final List<MapObject> objects;

  final List<String> logs;
}
