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
      expect(result.title, 'WEMADE');
      expect(result.imageCount, 120);
      expect(result.colorCount, 256);
      expect(result.paletteSize, 1024);
      expect(result.headerBytes, 57);
    });

    test('refuses unverified WILI variant', () {
      final bytes = Uint8List(64)..setRange(0, 4, 'WILI'.codeUnits);
      final result = WilWixHeaderProbe.inspectWil(bytes);
      expect(result.supportedLayout, isFalse);
      expect(result.diagnostic, contains('WILI'));
    });

    test('reads Delphi WIX index header', () {
      final bytes = Uint8List(49);
      bytes[0] = 3;
      bytes.setRange(1, 4, 'IDX'.codeUnits);
      final data = ByteData.sublistView(bytes);
      data.setInt32(41, 120, Endian.little);
      data.setInt32(45, 0, Endian.little);

      final result = WilWixHeaderProbe.inspectWix(bytes);
      expect(result.supportedLayout, isTrue);
      expect(result.indexCount, 120);
      expect(result.headerBytes, 49);
    });

    test('rejects truncated and unsafe headers', () {
      expect(WilWixHeaderProbe.inspectWil(Uint8List(10)).supportedLayout, isFalse);
      final bytes = Uint8List(57);
      ByteData.sublistView(bytes).setInt32(41, -1, Endian.little);
      expect(WilWixHeaderProbe.inspectWil(bytes).supportedLayout, isFalse);
    });
  });
}
