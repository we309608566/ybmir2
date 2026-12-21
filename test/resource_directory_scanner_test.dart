import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/resource/resource_directory_scanner.dart';

void main() {
  late Directory temporaryRoot;

  setUp(() async {
    temporaryRoot = await Directory.systemTemp.createTemp('ybmir2-resources-');
  });

  tearDown(() async {
    if (await temporaryRoot.exists()) {
      await temporaryRoot.delete(recursive: true);
    }
  });

  test('reports missing required resource directories', () async {
    final report = await ResourceDirectoryScanner(
      rootPath: temporaryRoot.path,
    ).scan();

    expect(report.rootExists, isTrue);
    expect(report.isReady, isFalse);
    expect(report.missingDirectories, ['data', 'map', 'wav', 'server']);
  });

  test('scans only within each designated resource directory', () async {
    for (final name in ['data', 'map', 'wav', 'server']) {
      await Directory(temporaryRoot.path + '/' + name).create();
    }
    await File(temporaryRoot.path + '/data/Hum.wil').writeAsBytes([1, 2, 3]);
    await File(temporaryRoot.path + '/map/0.map').writeAsBytes([4]);
    await File(temporaryRoot.path + '/wav/login.wav').writeAsBytes([5]);
    await File(temporaryRoot.path + '/server/setup.txt').writeAsString('x');
    await File(temporaryRoot.path + '/ignored.wil').writeAsBytes([6]);

    final report = await ResourceDirectoryScanner(
      rootPath: temporaryRoot.path,
    ).scan();

    expect(report.isReady, isTrue);
    expect(report.totalFiles, 4);
    expect(report.filesByDirectory['data'], ['Hum.wil']);
    expect(report.filesByDirectory['map'], ['0.map']);
    expect(report.extensionCounts['data:wil'], 1);
    expect(report.extensionCounts['server:txt'], 1);
  });

  test('missing root is reported without throwing', () async {
    final report = await ResourceDirectoryScanner(
      rootPath: temporaryRoot.path + '/not-created',
    ).scan();

    expect(report.rootExists, isFalse);
    expect(report.isReady, isFalse);
  });
}
