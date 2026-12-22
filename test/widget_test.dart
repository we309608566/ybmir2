import 'package:flutter_test/flutter_test.dart';
import 'package:flutter/material.dart';
import 'package:ybmir2/bootstrap.dart';
import 'package:ybmir2/main.dart';

void main() {
  test('batch A resource root is fixed', () {
    expect(Bootstrap.root, '/storage/emulated/0/mir2/');
  });

  testWidgets('batch A status page is scrollable and shows checks', (tester) async {
    await tester.view.setPhysicalSize(const Size(800, 360));
    await tester.view.setDevicePixelRatio(1);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      MaterialApp(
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
