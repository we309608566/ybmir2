import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/resource/wil_wix_header_probe.dart';

void main() {
  group('WilWixHeaderProbe', () {
    test('reads Delphi WIL ShortString header without decoding image data', () {
      final bytes = Uint8List(57);
      bytes[0] = 6;
      bytes.setRange(1, 7, 'WEMADE'.codeUnits);
      final data = ByteData.sublistView(bytes);
      data.setInt32(41, 120, Endian.little);
      data.setInt32(45, 256, Endian.little);
      data.setInt32(49, 1024, Endian.little);
      data.setInt32(53, 0, Endian.little);

      final result = WilWixHeaderProbe.inspectWil(bytes);
      expect(result.supportedLayout, isTrue);
      expect(result.formatBranch, WilFormatBranch.delphiClassic);
      expect(result.title, 'WEMADE');
      expect(result.imageCount, 120);
      expect(result.colorCount, 256);
      expect(result.paletteSize, 1024);
      expect(result.headerBytes, 57);
    });

    test('recognizes anniversary #ILIB WIL header independently', () {
      final bytes = Uint8List(1080);
      bytes.setRange(0, 5, '#ILIB'.codeUnits);
      bytes.setRange(5, 40, 'WEMADE 10th Anniversary Client'.padRight(35).codeUnits);
      final data = ByteData.sublistView(bytes);
      data.setInt32(40, 1, Endian.little);
      data.setInt32(44, 14400, Endian.little);
      data.setInt32(48, 256, Endian.little);
      data.setInt32(52, 1024, Endian.little);

      final result = WilWixHeaderProbe.inspectWil(bytes);
      expect(result.supportedLayout, isTrue);
      expect(result.formatBranch, WilFormatBranch.anniversaryIlIb);
      expect(result.imageCount, 14400);
      expect(result.colorCount, 256);
      expect(result.paletteOffset, 56);
      expect(result.headerBytes, 1080);
    });

    test('recognizes anniversary #INDX WIX and validates complete offset table', () {
      const count = 14400;
      final bytes = Uint8List(48 + count * 4);
      bytes.setRange(0, 36, '#INDX v1.0-WEMADE Entertainment inc.'.codeUnits);
      final data = ByteData.sublistView(bytes);
      data.setInt32(44, count, Endian.little);

      final result = WilWixHeaderProbe.inspectWix(bytes);
      expect(result.supportedLayout, isTrue);
      expect(result.formatBranch, WixFormatBranch.anniversaryIndx);
      expect(result.indexCount, count);
      expect(result.indexTableOffset, 48);
      expect(result.headerBytes, 48);
    });

    test('refuses unverified WILI variant without treating it as anniversary', () {
      final wil = Uint8List(1080)..setRange(0, 4, 'WILI'.codeUnits);
      final wix = Uint8List(64)..setRange(0, 4, 'WILI'.codeUnits);
      expect(WilWixHeaderProbe.inspectWil(wil).formatBranch,
          WilFormatBranch.unverifiedWili);
      expect(WilWixHeaderProbe.inspectWix(wix).formatBranch,
          WixFormatBranch.unverifiedWili);
      expect(WilWixHeaderProbe.inspectWil(wil).supportedLayout, isFalse);
    });

    test('rejects truncated and unsafe headers', () {
      expect(WilWixHeaderProbe.inspectWil(Uint8List(10)).supportedLayout, isFalse);
      expect(WilWixHeaderProbe.inspectWix(Uint8List(10)).supportedLayout, isFalse);

      final bytes = Uint8List(57);
      ByteData.sublistView(bytes).setInt32(41, -1, Endian.little);
      expect(WilWixHeaderProbe.inspectWil(bytes).supportedLayout, isFalse);

      final truncated = Uint8List(48);
      truncated.setRange(0, 5, '#INDX'.codeUnits);
      ByteData.sublistView(truncated).setInt32(44, 1, Endian.little);
      expect(WilWixHeaderProbe.inspectWix(truncated).supportedLayout, isFalse);
    });
  });
}
