import 'dart:io';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/resource/anniversary_wil_library.dart';

void main() {
  late Directory dir;
  late File wil;
  late File wix;

  setUp(() async {
    dir = await Directory.systemTemp.createTemp('anniversary-wil-');
    wil = File('${dir.path}/Prguse.wil');
    wix = File('${dir.path}/Prguse.wix');
  });

  tearDown(() async {
    if (await dir.exists()) await dir.delete(recursive: true);
  });

  Future<void> writePair({int count = 1, int versionFlag = 1}) async {
    const offset = 1088;
    final data = Uint8List(offset + 16);
    data.setRange(0, 5, '#ILIB'.codeUnits);
    final d = ByteData.sublistView(data);
    d.setInt32(40, versionFlag, Endian.little);
    d.setInt32(44, count, Endian.little);
    d.setInt32(48, 256, Endian.little);
    d.setInt32(52, 1024, Endian.little);
    // Palette index 1 = RGB(10,20,30), palette index 2 = RGB(40,50,60).
    data[56 + 4] = 30;
    data[56 + 5] = 20;
    data[56 + 6] = 10;
    data[56 + 8] = 60;
    data[56 + 9] = 50;
    data[56 + 10] = 40;
    d.setInt16(offset, 3, Endian.little);
    d.setInt16(offset + 2, 2, Endian.little);
    d.setInt16(offset + 4, -7, Endian.little);
    d.setInt16(offset + 6, 11, Endian.little);
    // Stored bottom row first; each 3-pixel row is 4-byte aligned.
    data.setRange(offset + 8, offset + 12, [2, 2, 2, 0]);
    data.setRange(offset + 12, offset + 16, [1, 1, 1, 0]);
    await wil.writeAsBytes(data);

    final index = Uint8List(52);
    index.setRange(0, 5, '#INDX'.codeUnits);
    final ix = ByteData.sublistView(index);
    ix.setInt32(44, count, Endian.little);
    if (count == 1) {
      final one = Uint8List(52);
      one.setRange(0, 48, index.sublist(0, 48));
      ByteData.sublistView(one).setInt32(44, 1, Endian.little);
      ByteData.sublistView(one).setUint32(48, offset, Endian.little);
      await wix.writeAsBytes(one);
    } else {
      await wix.writeAsBytes(index);
    }
  }

  test('loads #ILIB/#INDX pair and decodes dimensions, hot point and bottom-up rows', () async {
    await writePair();
    final library = await AnniversaryWilLibrary.open(wilFile: wil, wixFile: wix);
    expect(library.imageCount, 1);
    expect(library.btVersion, 1);
    final frame = await library.decodeFrame(0);
    expect(frame, isNotNull);
    expect(frame!.width, 3);
    expect(frame.height, 2);
    expect(frame.hotX, -7);
    expect(frame.hotY, 11);
    // Top output row is palette index 1, bottom output row is index 2.
    expect(frame.rgba.sublist(0, 4), [10, 20, 30, 255]);
    expect(frame.rgba.sublist(12, 16), [40, 50, 60, 255]);
  });


  test('matches anniversary reader RGB565 expansion and 12-byte frame header', () async {
    const offset = 1088;
    final data = Uint8List(offset + 16);
    data.setRange(0, 5, '#ILIB'.codeUnits);
    final d = ByteData.sublistView(data);
    d.setInt32(40, 0, Endian.little); // btVersion 0 uses a 12-byte record header.
    d.setInt32(44, 1, Endian.little);
    d.setInt32(48, 257, Endian.little); // 16-bit pixel branch.
    d.setInt32(52, 1024, Endian.little);
    d.setInt16(offset, 1, Endian.little);
    d.setInt16(offset + 2, 1, Endian.little);
    d.setInt16(offset + 4, -2, Endian.little);
    d.setInt16(offset + 6, 3, Endian.little);
    // Two reserved bytes complete the 12-byte frame header; green RGB565 follows.
    data[offset + 12] = 0xe0;
    data[offset + 13] = 0x07;
    await wil.writeAsBytes(data);

    final index = Uint8List(52);
    index.setRange(0, 5, '#INDX'.codeUnits);
    final ix = ByteData.sublistView(index);
    ix.setInt32(44, 1, Endian.little);
    ix.setUint32(48, offset, Endian.little);
    await wix.writeAsBytes(index);

    final library = await AnniversaryWilLibrary.open(wilFile: wil, wixFile: wix);
    expect(library.btVersion, 0);
    final frame = await library.decodeFrame(0);
    expect(frame, isNotNull);
    expect(frame!.hotX, -2);
    expect(frame.hotY, 3);
    expect(frame.rgba, [0, 255, 0, 255]);
  });

  test('rejects WIX/WIL count mismatch', () async {
    await writePair();
    final bytes = await wix.readAsBytes();
    ByteData.sublistView(bytes).setInt32(44, 2, Endian.little);
    await wix.writeAsBytes(bytes);
    await expectLater(
      AnniversaryWilLibrary.open(wilFile: wil, wixFile: wix),
      throwsFormatException,
    );
  });

  test('rejects wrong format branch and truncated frame payload', () async {
    await writePair();
    final bytes = await wil.readAsBytes();
    bytes.setRange(0, 5, 'WILI!'.codeUnits);
    await wil.writeAsBytes(bytes);
    await expectLater(
      AnniversaryWilLibrary.open(wilFile: wil, wixFile: wix),
      throwsFormatException,
    );
  });
}
