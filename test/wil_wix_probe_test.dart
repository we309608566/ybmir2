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
    wil = File(temp.path + '/Hum.wil');
    wix = File(temp.path + '/Hum.wix');
    final bytes = Uint8List(256);
    bytes.setRange(0, 4, [0x57, 0x49, 0x4c, 0x30]);
    await wil.writeAsBytes(bytes);
  });

  tearDown(() async {
    if (await temp.exists()) await temp.delete(recursive: true);
  });

  Future<void> writeIndex(List<List<int>> entries) async {
    final stride = entries.isEmpty ? 4 : entries.first.length * 4;
    final bytes = Uint8List(48 + entries.length * stride);
    final title = '#INDX v1.0-WEMADE Entertainment inc.';
    bytes.setRange(0, title.length, title.codeUnits);
    ByteData.sublistView(bytes).setInt32(44, entries.length, Endian.little);
    final data = ByteData.sublistView(bytes);
    var p = 48;
    for (final entry in entries) {
      data.setInt32(p, entry[0], Endian.little);
      if (entry.length > 1) data.setInt32(p + 4, entry[1], Endian.little);
      p += stride;
    }
    await wix.writeAsBytes(bytes);
  }

  test('detects classic offset-only WIX by exact index length', () async {
    await writeIndex([[64], [128], [0]]);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.ok);
    expect(result.layout, WixIndexLayout.offset32);
    expect(result.entries.map((e) => e.offset), [64, 128, 0]);
    expect(result.entries.first.size, isNull);
  });

  test('detects offset plus size WIX variant by exact index length', () async {
    await writeIndex([[64, 32], [128, 24]]);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.ok);
    expect(result.layout, WixIndexLayout.offsetAndSize64);
    expect(result.entries.first.offset, 64);
    expect(result.entries.first.size, 32);
  });

  test('rejects WILI without guessing its index layout', () async {
    await writeIndex([[64, 32]]);
    final bytes = await wil.readAsBytes();
    bytes.setRange(0, 4, [0x57, 0x49, 0x4c, 0x49]);
    await wil.writeAsBytes(bytes);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.headerUnrecognized);
    expect(result.message, contains('WILI'));
  });

  test('reports corrupt negative size and out-of-range offset', () async {
    await writeIndex([[64, -1]]);
    var result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.indexCorrupt);
    await writeIndex([[999, 2]]);
    result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.indexCorrupt);
  });

  test('reports missing WIX as a degradable missing-file status', () async {
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.fileMissing);
    expect(result.message, contains('WIX'));
  });
}
