import 'dart:io';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import '../tool/wil_wix_probe.dart';

void main() {
  late Directory temp;
  late File wil;
  late File wix;

  setUp(() async {
    temp = await Directory.systemTemp.createTemp('wil_wix_probe_');
    wil = File('${temp.path}/Hum.wil');
    wix = File('${temp.path}/Hum.wix');
    final bytes = Uint8List(256);
    bytes.setRange(0, 4, [0x57, 0x49, 0x4c, 0x30]);
    await wil.writeAsBytes(bytes);
  });

  tearDown(() async {
    if (await temp.exists()) await temp.delete(recursive: true);
  });

  Future<void> writeIndex(List<int> offsets) async {
    final title = '#INDX v1.0-WEMADE Entertainment inc.';
    final bytes = Uint8List(44 + offsets.length * 4);
    bytes.setRange(0, title.length, title.codeUnits);
    final data = ByteData.sublistView(bytes);
    for (var i = 0; i < offsets.length; i++) {
      data.setUint32(44 + i * 4, offsets[i], Endian.little);
    }
    await wix.writeAsBytes(bytes);
  }

  test('reads little-endian uint32 offsets beginning exactly at byte 44', () async {
    await writeIndex([64, 128, 0]);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.ok);
    expect(result.indexCount, 3);
    expect(result.offsets, [64, 128, 0]);
    expect(result.toJson()['layout'], 'uint32-offset-table-at-byte-44');
  });

  test('rejects WILI without guessing a layout', () async {
    await writeIndex([64]);
    final bytes = await wil.readAsBytes();
    bytes.setRange(0, 4, [0x57, 0x49, 0x4c, 0x49]);
    await wil.writeAsBytes(bytes);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.headerUnrecognized);
    expect(result.message, contains('WILI'));
  });

  test('rejects partial uint32 entries and offsets outside WIL', () async {
    await writeIndex([64]);
    await wix.writeAsBytes([...await wix.readAsBytes(), 0x01]);
    var result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.indexCorrupt);
    await writeIndex([0x1000]);
    result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.indexCorrupt);
  });

  test('reports missing WIX as a missing-pair status', () async {
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.fileMissing);
    expect(result.message, contains('WIX'));
  });
}
