import 'dart:io';
import 'package:path/path.dart' as p;
import 'package:permission_handler/permission_handler.dart';
import 'core/config/ini_parser.dart';
import 'core/db/db_repo.dart';
import 'core/engine/game_state.dart';
import 'core/engine/ybmir2_engine.dart';
import 'core/net/gate_client.dart';
import 'core/render/renderer.dart';
import 'core/resource/resource_manager.dart';

class Bootstrap {
  static const root = '/storage/emulated/0/mir2/';

  static Future<List<(String, bool, String)>> initialize() async {
    final result = <(String, bool, String)>[];
    try {
      if (Platform.isAndroid) {
        final permission = await Permission.manageExternalStorage.request();
        if (!permission.isGranted) {
          throw StateError('尚未授予所有文件访问权限');
        }
      }
      for (final name in ['data', 'map', 'wav', 'server']) {
        await Directory(p.join(root, name)).create(recursive: true);
      }
      result.add(('资源目录与存储权限', true, root));
    } catch (error) {
      result.add(('资源目录与存储权限', false, error.toString()));
    }
    try {
      final database = await DbRepo.open();
      final testAccounts = await database.query(
        'accounts',
        columns: ['id'],
        where: 'username = ? AND password = ?',
        whereArgs: ['test', '123456'],
        limit: 1,
      );
      if (testAccounts.isEmpty) {
        throw StateError('本地测试账号 test/123456 不存在或无法读取');
      }
      result.add(('SQLite 本地自检', true, '数据库已打开，测试账号 test/123456 可读'));
    } catch (error) {
      result.add(('SQLite 本地自检', false, error.toString()));
    }
    try {
      IniParser.parse('[client]\nresource_root=$root');
      ResourceManager(root);
      final renderer = Renderer()..setupLayers();
      final engine = YbMir2Engine(GameState(), renderer)..initialize();
      GateClient().initializePlaceholder();
      if (!engine.state.initialized) {
        throw StateError('引擎初始化失败');
      }
      result.add(('模块依赖初始化', true, '配置、资源、引擎、渲染、网络骨架已初始化'));
    } catch (error) {
      result.add(('模块依赖初始化', false, error.toString()));
    }
    return result;
  }
}
