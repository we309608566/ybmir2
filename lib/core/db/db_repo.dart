import 'package:sqflite/sqflite.dart';

class DbRepo {
  static Database? _database;
  static String? _databasePathOverride;

  static Future<Database> open() async {
    if (_database != null) return _database!;

    final path = _databasePathOverride ??
        '${await getDatabasesPath()}/ybmir2_batch_a.db';
    _database = await openDatabase(
      path,
      version: 1,
      onCreate: (db, version) async {
        await db.execute(
          'CREATE TABLE accounts (id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE, password TEXT NOT NULL)',
        );
        await db.execute(
          'CREATE TABLE characters (id INTEGER PRIMARY KEY, account_id INTEGER NOT NULL, name TEXT NOT NULL)',
        );
        await db.execute(
          'CREATE TABLE servers (id INTEGER PRIMARY KEY, name TEXT NOT NULL, host TEXT NOT NULL, port INTEGER NOT NULL)',
        );
        await db.execute(
          'CREATE TABLE sessions (id INTEGER PRIMARY KEY, account_id INTEGER NOT NULL, token TEXT)',
        );
        await db.execute(
          'CREATE TABLE announcements (id INTEGER PRIMARY KEY, content TEXT NOT NULL)',
        );
        await db.execute(
          'CREATE TABLE packet_logs (id INTEGER PRIMARY KEY, message_id INTEGER, created_at TEXT)',
        );
        await db.insert(
          'accounts',
          {'username': 'test', 'password': '123456'},
        );
        await db.execute(
          'CREATE INDEX idx_char_account ON characters(account_id)',
        );
        await db.execute(
          'CREATE INDEX idx_session_account ON sessions(account_id)',
        );
      },
    );
    return _database!;
  }

  static Future<void> close() async {
    final database = _database;
    _database = null;
    if (database != null && database.isOpen) {
      await database.close();
    }
  }

  static Future<void> configureDatabasePathForTesting(String path) async {
    await close();
    _databasePathOverride = path;
  }

  static Future<void> resetTestingConfiguration() async {
    await close();
    _databasePathOverride = null;
  }
}
