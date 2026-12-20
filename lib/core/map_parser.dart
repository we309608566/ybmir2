import 'dart:io';
import 'dart:typed_data';
import 'map_format.dart';

/// 对 pyq0109/mirgo internal/mapformat/map.go 的 Dart 映射。
class MapParser {
  MapParser._();
  static const int _headerSize = MapHeader.byteLength;
  static const int _tileCoreSize = Tile.coreByteLength;

  static Future<MapParseResult> parse(String path, {
    void Function(String message)? onLog,
  }) async {
    final logs = <String>[];
    void log(String message) { logs.add(message); onLog?.call(message); }

    final file = File(path);
    if (!await file.exists()) throw FileSystemException('地图文件不存在', path);
    final bytes = await file.readAsBytes();
    final data = ByteData.sublistView(bytes);
    log('[MAP] 文件：$path');
    log('[MAP] 实际大小：${bytes.length} bytes');
    if (bytes.length < _headerSize) {
      throw FormatException('文件不足 $_headerSize 字节，无法读取 MirGo 地图头');
    }

    // MirGo Go struct：uint16、uint16、uint8、[16]byte、float64、[23]byte。
    final width = data.getUint16(0, Endian.little);
    final height = data.getUint16(2, Endian.little);
    final titleLength = data.getUint8(4);
    final titleBytes = Uint8List.fromList(bytes.sublist(5, 21));
    final updateDate = data.getFloat64(21, Endian.little);
    final reserved = Uint8List.fromList(bytes.sublist(29, 52));
    final header = MapHeader(width: width, height: height, titleLength: titleLength,
      titleBytes: titleBytes, updateDate: updateDate, reserved: reserved);
    log('[HEADER] 长度=52, Width=$width, Height=$height');
    log('[HEADER] TitleLen=$titleLength, Title="${header.title}"');
    log('[HEADER] UpdateDate(float64)=$updateDate, Reserved=${reserved.length} bytes');

    if (width == 0 || height == 0) throw FormatException('地图宽高不能为 0：${width}x$height');
    final totalCells = width * height;
    final remaining = bytes.length - _headerSize;
    // 按 MirGo map.go 原样检测 12/14/20；否则接受整除且 stride>=12 的情况。
    final int stride;
    if (remaining == totalCells * 12) {
      stride = 12;
    } else if (remaining == totalCells * 14) {
      stride = 14;
    } else if (remaining == totalCells * 20) {
      stride = 20;
    } else if (remaining % totalCells == 0 && remaining ~/ totalCells >= _tileCoreSize) {
      stride = remaining ~/ totalCells;
    } else {
      throw FormatException('无法按 MirGo 规则推导 Tile 步长：remaining=$remaining, cells=$totalCells');
    }

    final expectedSize = _headerSize + totalCells * stride;
    log('[LAYOUT] Tile 核心字段=12 bytes，文件记录步长=$stride bytes，数量=$totalCells');
    log('[LAYOUT] 独立对象数据区=0 bytes（MirGo map.go 未定义该区域）');
    log('[SIZE] 理论大小=$expectedSize bytes；实际大小=${bytes.length} bytes；匹配=${expectedSize == bytes.length}');

    final empty = const Tile(backImageRaw: 0, midImageRaw: 0, frontImageRaw: 0,
      doorIndex: 0, doorOffset: 0, aniFrame: 0, aniTick: 0, area: 0, light: 0);
    final tiles = List<Tile>.filled(totalCells, empty);
    // 文件列优先，内存数组转为 row-major：index = y*width+x。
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

    for (var i = 0; i < tiles.length && i < 3; i++) {
      final t = tiles[i];
      log('[TILE#$i] BackImage=${t.backImage}, MidImage=${t.midImage}, FrontImage=${t.frontImage}');
    }

    // 只为诊断输出前景引用；不是 .map 中的额外 MapObject 数组。
    final objects = <MapObject>[];
    for (var y = 0; y < height; y++) {
      for (var x = 0; x < width; x++) {
        final t = tiles[y * width + x];
        if (t.frontImage >= 0) {
          objects.add(MapObject(x: x, y: y, imageIndex: t.frontImage,
            area: t.area, aniFrame: t.aniFrame, aniTick: t.aniTick));
        }
      }
    }
    log('[OBJECT] FrImg 派生引用数=${objects.length}；非独立对象数据区');
    for (var i = 0; i < objects.length && i < 3; i++) {
      final o = objects[i];
      log('[OBJECT#$i] X=${o.x}, Y=${o.y}, ImageIndex=${o.imageIndex}, Area=${o.area}');
    }
    log('[DONE] 结构解析结束；尚未验证 WIL 图片映射或实际渲染。');

    return MapParseResult(path: path, fileSize: bytes.length, detectedTileSize: stride,
      header: header, tiles: tiles, objects: objects, logs: List.unmodifiable(logs));
  }
}

class MapParseResult {
  const MapParseResult({required this.path, required this.fileSize, required this.detectedTileSize,
    required this.header, required this.tiles, required this.objects, required this.logs});
  final String path;
  final int fileSize;
  final int detectedTileSize;
  final MapHeader header;
  final List<Tile> tiles;
  /// 从 FrImg 推导的诊断引用，并非文件中的对象表。
  final List<MapObject> objects;
  final List<String> logs;
}
