import 'package:sqflite/sqflite.dart';
class DbRepo {
  static Database? _database;
  static Future<Database> open() async {
    if (_database != null) return _database!;
    final dir = await getDatabasesPath();
    _database = await openDatabase('$dir/ybmir2_batch_a.db', version: 1, onCreate: (db, version) async {
      await db.execute('CREATE TABLE accounts (id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE, password TEXT NOT NULL)');
      await db.execute('CREATE TABLE characters (id INTEGER PRIMARY KEY, account_id INTEGER NOT NULL, name TEXT NOT NULL)');
      await db.execute('CREATE TABLE servers (id INTEGER PRIMARY KEY, name TEXT NOT NULL, host TEXT NOT NULL, port INTEGER NOT NULL)');
      await db.execute('CREATE TABLE sessions (id INTEGER PRIMARY KEY, account_id INTEGER NOT NULL, token TEXT)');
      await db.execute('CREATE TABLE announcements (id INTEGER PRIMARY KEY, content TEXT NOT NULL)');
      await db.execute('CREATE TABLE packet_logs (id INTEGER PRIMARY KEY, message_id INTEGER, created_at TEXT)');
      await db.insert('accounts', {'username': 'test', 'password': '123456'});
      await db.execute('CREATE INDEX idx_char_account ON characters(account_id)');
      await db.execute('CREATE INDEX idx_session_account ON sessions(account_id)');
    });
    return _database!;
  }
}
