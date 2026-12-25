import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/bootstrap.dart';
import 'package:ybmir2/core/resource/resource_directory_validator.dart';

void main() {
  test('batch A resource root is fixed', () {
    expect(Bootstrap.root, '/storage/emulated/0/mir2/');
  });

  test('validates all required resource folders without creating anything', () async {
    final temp = await Directory.systemTemp.createTemp('ybmir2-resources-');
    addTearDown(() => temp.delete(recursive: true));
    for (final name in ResourceDirectoryValidator.requiredDirectories) {
      await Directory('${temp.path}${Platform.pathSeparator}$name').create();
    }

    expect(
      await ResourceDirectoryValidator.missingDirectories(temp),
      isEmpty,
    );
    expect(
      (await temp.list().toList()).map((entity) => entity.path.split(Platform.pathSeparator).last).toSet(),
      ResourceDirectoryValidator.requiredDirectories.toSet(),
    );
  });

  test('reports missing folders and never creates them', () async {
    final temp = await Directory.systemTemp.createTemp('ybmir2-resources-');
    addTearDown(() => temp.delete(recursive: true));

    expect(
      await ResourceDirectoryValidator.missingDirectories(temp),
      ResourceDirectoryValidator.requiredDirectories,
    );
    expect(await temp.list().toList(), isEmpty);
  });
}
