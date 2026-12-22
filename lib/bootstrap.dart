import 'dart:io';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

class Bootstrap {
  static const root = '/storage/emulated/0/mir2/';
  static Future<List<(String,bool,String)>> initialize() async {
    final result = <(String,bool,String)>[];
    try { for (final name in ['data','map','wav','server']) { await Directory(p.join(root,name)).create(recursive:true); } result.add(('资源目录',true,root)); }
    catch (e) { result.add(('资源目录',false,e.toString())); }
    try { final dir = await getDatabasesPath(); await openDatabase(p.join(dir,'ybmir2_batch_a.db'),version:1,onCreate:(db,v) async { await db.execute('CREATE TABLE accounts(id INTEGER PRIMARY KEY, username TEXT UNIQUE, password TEXT)'); await db.execute('CREATE TABLE characters(id INTEGER PRIMARY KEY, account_id INTEGER, name TEXT)'); await db.execute('CREATE TABLE servers(id INTEGER PRIMARY KEY, name TEXT, host TEXT, port INTEGER)'); await db.execute('CREATE TABLE sessions(id INTEGER PRIMARY KEY, account_id INTEGER, token TEXT)'); await db.execute('CREATE TABLE announcements(id INTEGER PRIMARY KEY, content TEXT)'); await db.execute('CREATE TABLE packet_logs(id INTEGER PRIMARY KEY, message_id INTEGER, created_at TEXT)'); await db.insert('accounts', {'username':'test','password':'123456'}); }); result.add(('SQLite 本地自检',true,'数据库已创建或打开')); }
    catch(e) { result.add(('SQLite 本地自检',false,e.toString())); }
    result.add(('模块初始化',true,'Flutter 启动骨架已运行；网络和资源解码暂不连接真实服务端'));
    return result;
  }
}
