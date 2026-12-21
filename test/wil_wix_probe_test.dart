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
    await writePair(versioned: true, offsets: [1100, 1200, 0]);
  });

  tearDown(() async {
    if (await temp.exists()) await temp.delete(recursive: true);
  });

  Future<void> writePair({required bool versioned, required List<int> offsets}) async {
    const wilLength = 4096;
    final wilBytes = Uint8List(wilLength);
    _writeShortString(wilBytes, 0, 'WEMADE Entertainment inc.');
    final wilData = ByteData.sublistView(wilBytes);
    wilData.setInt32(41, offsets.length, Endian.little);
    wilData.setInt32(45, 256, Endian.little);
    wilData.setInt32(49, 256, Endian.little);
    wilData.setInt32(53, versioned ? 1 : 0, Endian.little);
    final paletteOffset = versioned ? 57 : 53;
    // Each non-empty fixture frame has enough bytes for the Delphi frame header.
    for (final offset in offsets.where((value) => value != 0)) {
      if (offset >= 0 && offset + 12 <= wilBytes.length) {
        ByteData.sublistView(wilBytes).setInt16(offset, 1, Endian.little);
        ByteData.sublistView(wilBytes).setInt16(offset + 2, 1, Endian.little);
      }
    }
    await wil.writeAsBytes(wilBytes);

    final wixHeaderLength = versioned ? 49 : 45;
    final wixBytes = Uint8List(wixHeaderLength + offsets.length * 4);
    _writeShortString(wixBytes, 0, '#INDX v1.0-WEMADE Entertainment inc.');
    final wixData = ByteData.sublistView(wixBytes);
    wixData.setInt32(41, offsets.length, Endian.little);
    if (versioned) wixData.setInt32(45, 1, Endian.little);
    for (var i = 0; i < offsets.length; i++) {
      wixData.setInt32(wixHeaderLength + i * 4, offsets[i], Endian.little);
    }
    await wix.writeAsBytes(wixBytes);
  }

  test('reads Delphi versioned WIL/WIX header and little-endian Int32 offsets', () async {
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.ok);
    expect(result.version, 0);
    expect(result.wilImageCount, 3);
    expect(result.wixIndexCount, 3);
    expect(result.offsets, [1100, 1200, 0]);
  });

  test('reads Delphi legacy 53-byte WIL and 45-byte WIX headers', () async {
    await writePair(versioned: false, offsets: [1080, 1200, 0]);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.ok);
    expect(result.version, 1);
    expect(result.offsets, [1080, 1200, 0]);
  });

  test('rejects WILI without guessing a layout', () async {
    final bytes = await wil.readAsBytes();
    bytes.setRange(0, 4, [0x57, 0x49, 0x4c, 0x49]);
    await wil.writeAsBytes(bytes);
    final result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.headerUnrecognized);
    expect(result.message, contains('WILI'));
  });

  test('rejects truncated indexes and offsets outside the paired WIL', () async {
    await wix.writeAsBytes([...await wix.readAsBytes(), 0x01]);
    var result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.indexCorrupt);
    await writePair(versioned: true, offsets: [0x7000, 1200, 0]);
    result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.indexCorrupt);
  });

  test('distinguishes missing WIL and missing WIX', () async {
    await wix.delete();
    var result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.wixMissing);
    await wil.delete();
    result = await probeWilWix(wilPath: wil.path, wixPath: wix.path);
    expect(result.status, ProbeStatus.fileMissing);
  });
}

void _writeShortString(Uint8List bytes, int offset, String value) {
  final encoded = value.codeUnits;
  if (encoded.length > 40) throw ArgumentError('Delphi ShortString[40] overflow');
  bytes[offset] = encoded.length;
  bytes.setRange(offset + 1, offset + 1 + encoded.length, encoded);
}
