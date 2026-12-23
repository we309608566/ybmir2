import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';
import 'package:ybmir2/core/db/account_repo.dart';
import 'package:ybmir2/core/db/db_repo.dart';

void main() {
  late Directory temporaryDirectory;

  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  setUp(() async {
    temporaryDirectory = await Directory.systemTemp.createTemp('ybmir2_db_');
    await DbRepo.configureDatabasePathForTesting(
      p.join(temporaryDirectory.path, 'batch_a_test.db'),
    );
  });

  tearDown(() async {
    await DbRepo.resetTestingConfiguration();
    if (await temporaryDirectory.exists()) {
      await temporaryDirectory.delete(recursive: true);
    }
  });

  test('seeds and reads the local test account', () async {
    final database = await DbRepo.open();
    final account = (await database.query(
      'accounts',
      columns: ['username', 'password'],
      where: 'username = ?',
      whereArgs: ['test'],
    )).single;

    expect(account['username'], 'test');
    expect(account['password'], '123456');
    expect(await AccountRepo().count(), 1);
  });

  test('database can close and reopen without reseeding duplicates', () async {
    final database = await DbRepo.open();
    await database.insert(
      'accounts',
      {'username': 'second', 'password': 'second-pass'},
    );

    await DbRepo.close();
    final reopened = await DbRepo.open();
    final accounts = await reopened.query(
      'accounts',
      orderBy: 'username',
    );

    expect(accounts, hasLength(2));
    expect(accounts.map((row) => row['username']),
        containsAll(['test', 'second']));
  });
}
