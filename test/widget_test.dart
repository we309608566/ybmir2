import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/bootstrap.dart';
import 'package:ybmir2/main.dart';

void main() {
  test('resource validation accepts existing folders without creating files', () async {
    final root = await Directory.systemTemp.createTemp('ybmir2-resource-');
    addTearDown(() => root.delete(recursive: true));
    for (final name in ['data', 'map', 'wav', 'server']) {
      await Directory('${root.path}/$name').create();
    }

    await Bootstrap.validateResourceDirectories(root);
    expect(await root.list().length, 4);
  });

  test('resource validation rejects a missing folder and does not create it', () async {
    final root = await Directory.systemTemp.createTemp('ybmir2-resource-');
    addTearDown(() => root.delete(recursive: true));
    await Directory('${root.path}/data').create();

    await expectLater(
      Bootstrap.validateResourceDirectories(root),
      throwsA(isA<StateError>()),
    );
    expect(await Directory('${root.path}/map').exists(), isFalse);
  });

  test('batch A resource root is fixed', () {
    expect(Bootstrap.root, '/storage/emulated/0/mir2/');
  });

  testWidgets('batch A status page is scrollable and shows checks', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(800, 360));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    await tester.pumpWidget(
      const MaterialApp(
        home: BatchAHomePage(
          results: [
            ('资源目录与存储权限', true, '/storage/emulated/0/mir2/'),
            ('SQLite 本地自检', true, '数据库已打开'),
            ('模块依赖初始化', false, '待检查'),
          ],
        ),
      ),
    );

    expect(find.text('YBMir2 批次 A 框架自检'), findsOneWidget);
    expect(find.text('SQLite 本地自检'), findsOneWidget);
    expect(find.text('待检查'), findsOneWidget);
    expect(find.byType(SingleChildScrollView), findsOneWidget);
  });
}
