import 'dart:io';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/map_format.dart';
import 'package:ybmir2/core/map_parser.dart';

void main() {
  late Directory tempDirectory;

  setUp(() async {
    tempDirectory = await Directory.systemTemp.createTemp('ybmir2-map-parser-');
  });

  tearDown(() async {
    if (await tempDirectory.exists()) {
      await tempDirectory.delete(recursive: true);
    }
  });

  test('parses MirGo header and column-major cells into row-major indexes', () async {
    final file = await _writeMap(
      directory: tempDirectory,
      width: 2,
      height: 3,
      stride: 14,
    );

    final result = await MapParser.parse(file.path);

    expect(result.header.width, 2);
    expect(result.header.height, 3);
    expect(result.header.titleLength, 2);
    // 标题保留原始字节，不在解析层猜测 GBK/UTF-8 等编码。
    expect(result.header.titleBytes.take(2).toList(), <int>[0xc4, 0xe3]);
    expect(result.header.updateDate, 1234.5);
    expect(result.header.reserved.length, 23);
    expect(result.fileSize, 52 + 2 * 3 * 14);
    expect(result.detectedTileSize, 14);
    expect(result.tiles, hasLength(6));
    expect(result.cellInfos, hasLength(6));

    // 文件按列优先存储，转换后通过 y * width + x 访问。
    final x0y1 = result.tiles[1 * 2];
    expect(x0y1.backImage, 1);
    expect(x0y1.midImage, 11);
    expect(x0y1.frontImage, -1);
    expect(result.cellInfos[2].backLib, CellInfo.libTiles);
    expect(result.cellInfos[2].backImage, 1);
    expect(result.cellInfos[2].middleLib, CellInfo.libSmTiles);
    expect(result.cellInfos[2].middleImage, 11);
    expect(result.cellInfos[2].frontLib, CellInfo.noLibrary);

    final x1y2 = result.tiles[2 * 2 + 1];
    expect(x1y2.backImage, 5);
    expect(x1y2.midImage, 15);
    expect(x1y2.frontImage, 5);
    expect(x1y2.collision, isTrue);
    expect(result.cellInfos[5].frontLib, CellInfo.libObjects);
    expect(result.cellInfos[5].frontImage, 5);
    expect(result.cellInfos[5].collision, isTrue);

    final doorTile = result.tiles[1 * 2 + 1];
    expect(doorTile.hasDoor, isTrue);
    expect(doorTile.doorGroupId, 7);
    expect(doorTile.doorOpen, isTrue);
    expect(doorTile.doorPositionOffset, 3);

    expect(result.objects, hasLength(4));
    expect(result.objects.first.x, 0);
    expect(result.objects.first.y, 0);
    expect(result.objects.first.imageIndex, 0);

    expect(result.logs.any((line) => line.contains('[SIZE]')), isTrue);
    expect(result.logs.any((line) => line.contains('[TILE#0]')), isTrue);
    expect(result.logs.any((line) => line.contains('[OBJECT#0]')), isTrue);
    expect(
      result.logs.any((line) => line.contains('独立对象数据区=0 bytes')),
      isTrue,
    );
  });

  test('accepts MirGo-supported 12, 14, 20 and generic extended strides', () async {
    for (final stride in <int>[12, 14, 20, 16]) {
      final file = await _writeMap(
        directory: tempDirectory,
        width: 2,
        height: 2,
        stride: stride,
        fileName: 'stride-$stride.map',
      );

      final result = await MapParser.parse(file.path);
      expect(result.detectedTileSize, stride);
      expect(result.fileSize, 52 + 4 * stride);
    }
  });

  test('rejects a truncated header', () async {
    final file = File('${tempDirectory.path}/short.map');
    await file.writeAsBytes(Uint8List(51));

    await expectLater(
      MapParser.parse(file.path),
      throwsFormatException,
    );
  });

  test('rejects zero dimensions and an unknown cell layout', () async {
    final zeroWidth = await _writeMap(
      directory: tempDirectory,
      width: 0,
      height: 2,
      stride: 12,
      fileName: 'zero-width.map',
    );
    await expectLater(
      MapParser.parse(zeroWidth.path),
      throwsFormatException,
    );

    final malformed = await _writeMap(
      directory: tempDirectory,
      width: 2,
      height: 2,
      stride: 12,
      extraBytes: 1,
      fileName: 'malformed.map',
    );
    await expectLater(
      MapParser.parse(malformed.path),
      throwsFormatException,
    );
  });
}

/// 构造仅供单元测试使用的 MirGo 布局样本；不是游戏资源或真实地图。
Future<File> _writeMap({
  required Directory directory,
  required int width,
  required int height,
  required int stride,
  int extraBytes = 0,
  String fileName = 'fixture.map',
}) async {
  final cellCount = width * height;
  final bytes = Uint8List(52 + cellCount * stride + extraBytes);
  final header = ByteData.sublistView(bytes);

  header.setUint16(0, width, Endian.little);
  header.setUint16(2, height, Endian.little);
  header.setUint8(4, 2);
  bytes[5] = 0xc4;
  bytes[6] = 0xe3;
  header.setFloat64(21, 1234.5, Endian.little);

  for (var x = 0; x < width; x++) {
    for (var y = 0; y < height; y++) {
      final cellNumber = x * height + y;
      final offset = 52 + cellNumber * stride;
      final cell = ByteData.sublistView(bytes, offset, offset + stride);

      var backRaw = cellNumber + 1;
      if (x == 1 && y == 2) {
        backRaw |= 0x8000;
      }

      var frontRaw = (x + y).isEven || (x == 1 && y == 2)
          ? cellNumber + 1
          : 0;
      if (x == 1 && y == 2) {
        frontRaw |= 0x8000;
      }
      cell.setUint16(0, backRaw, Endian.little);
      cell.setUint16(2, cellNumber + 11, Endian.little);
      cell.setUint16(4, frontRaw, Endian.little);
      cell.setUint8(6, x == 1 && y == 1 ? 0x87 : 0);
      cell.setUint8(7, x == 1 && y == 1 ? 0x83 : 0);
      cell.setUint8(8, x == 0 && y == 0 ? 0x85 : 0);
      cell.setUint8(9, 9);
      cell.setUint8(10, 4);
      cell.setUint8(11, 2);
    }
  }

  final file = File('${directory.path}/$fileName');
  await file.writeAsBytes(bytes, flush: true);
  return file;
}
