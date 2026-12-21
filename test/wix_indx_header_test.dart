import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/manager/permission_manager.dart';
import 'package:ybmir2/resource/resource_manager.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late Directory gameRoot;
  final permissionManager = PermissionManager.instance;

  setUp(() async {
    gameRoot = await Directory.systemTemp.createTemp('ybmir2_wix_test_');
    await Directory('${gameRoot.path}/data').create(recursive: true);
    permissionManager.gameRootPath = gameRoot.path;
    permissionManager.hasAllFileAccessPermission = true;
  });

  tearDown(() async {
    permissionManager.gameRootPath = null;
    permissionManager.hasAllFileAccessPermission = false;
    await gameRoot.delete(recursive: true);
  });

  test('parses ten-year #ILIB WIL header with matching #INDX WIX', () async {
    final wilPath = '${gameRoot.path}/data/Hum.wil';
    final wixPath = '${gameRoot.path}/data/Hum.wix';
    const frameOffset = 56 + 1024;
    await File(wilPath).writeAsBytes(_makeILibWil());
    await File(wixPath).writeAsBytes(_makeIndxWix(frameOffset));

    final loaded = await ResourceManager().loadWilFile('Hum.wil');

    expect(loaded, isNotNull);
    expect(loaded!.totalFrameCount, 1);
    expect(loaded.version, 0);
    expect(loaded.paletteOffset, 56);
    expect(loaded.frameOffsetTable, <int>[frameOffset]);
    expect(loaded.wixPath, wixPath);
  });

  test('parses #INDX 44-byte title and 4-byte absolute position entries', () async {
    final wilPath = '${gameRoot.path}/data/Hum.wil';
    final wixPath = '${gameRoot.path}/data/Hum.wix';
    const frameOffset = 53 + 1024;
    await File(wilPath).writeAsBytes(_makeWil());
    await File(wixPath).writeAsBytes(_makeIndxWix(frameOffset));

    final loaded = await ResourceManager().loadWilFile('Hum.wil');

    expect(loaded, isNotNull);
    expect(loaded!.totalFrameCount, 1);
    expect(loaded.frameOffsetTable, <int>[frameOffset]);
    expect(loaded.wixPath, wixPath);
  });

  test('rejects unknown WIX signatures instead of guessing a layout', () async {
    final wilPath = '${gameRoot.path}/data/Hum.wil';
    final wixPath = '${gameRoot.path}/data/Hum.wix';
    await File(wilPath).writeAsBytes(_makeWil());
    await File(wixPath).writeAsBytes(Uint8List.fromList(<int>[
      ...ascii.encode('WILI'),
      ...List<int>.filled(60, 0),
    ]));

    final loaded = await ResourceManager().loadWilFile('Hum.wil');

    expect(loaded, isNull);
  });

  test('rejects negative #INDX index counts', () async {
    final wilPath = '${gameRoot.path}/data/Hum.wil';
    final wixPath = '${gameRoot.path}/data/Hum.wix';
    await File(wilPath).writeAsBytes(_makeWil());
    await File(wixPath).writeAsBytes(_makeIndxWix(53 + 1024, count: -1));

    final loaded = await ResourceManager().loadWilFile('Hum.wil');

    expect(loaded, isNull);
  });
}

Uint8List _makeILibWil() {
  const paletteOffset = 56;
  final bytes = Uint8List(paletteOffset + 1024 + 12);
  final title = ascii.encode('#ILIB');
  bytes.setRange(0, title.length, title);
  final header = ByteData.sublistView(bytes);
  header.setInt32(40, 0, Endian.little);
  header.setInt32(44, 1, Endian.little);
  header.setInt32(48, 256, Endian.little);
  header.setInt32(52, 1024, Endian.little);
  header.setInt16(paletteOffset + 1024, 1, Endian.little);
  header.setInt16(paletteOffset + 1026, 1, Endian.little);
  return bytes;
}

Uint8List _makeWil() {
  const paletteOffset = 53;
  final bytes = Uint8List(paletteOffset + 1024 + 8);
  final header = ByteData.sublistView(bytes);
  header.setInt32(41, 1, Endian.little);
  header.setInt32(45, 256, Endian.little);
  header.setInt32(49, 1024, Endian.little);
  // Version flag at offset 53 remains zero (legacy 8-byte frame header).
  // The frame entry is a minimal 8-byte header; pixel decode is not part of
  // this index parser test.
  header.setInt16(paletteOffset + 1024, 1, Endian.little);
  header.setInt16(paletteOffset + 1026, 1, Endian.little);
  return bytes;
}

Uint8List _makeIndxWix(int frameOffset, {int count = 1}) {
  final bytes = Uint8List(48 + (count < 0 ? 0 : count * 4));
  final title = ascii.encode('#INDX v1.0-WEMADE Entertainment inc.');
  bytes.setRange(0, title.length, title);
  final data = ByteData.sublistView(bytes);
  data.setInt32(44, count, Endian.little);
  if (count > 0) data.setInt32(48, frameOffset, Endian.little);
  return bytes;
}
