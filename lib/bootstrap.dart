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

  static Future<void> validateResourceDirectories(Directory resourceRoot) async {
    for (final name in ['data', 'map', 'wav', 'server']) {
      final directory = Directory(p.join(resourceRoot.path, name));
      if (!await directory.exists()) {
        throw StateError('资源目录不存在（只读，不自动创建）: ${directory.path}');
      }
    }
  }

  static Future<List<(String, bool, String)>> initialize() async {
    final result = <(String, bool, String)>[];
    try {
      if (Platform.isAndroid) {
        final permission = await Permission.manageExternalStorage.request();
        if (!permission.isGranted) {
          throw StateError('尚未授予所有文件访问权限');
        }
      }
      await validateResourceDirectories(Directory(root));
      result.add(('资源目录只读检查', true, root));
    } catch (error) {
      result.add(('资源目录与存储权限', false, error.toString()));
    }
    try {
      await DbRepo.open();
      result.add(('SQLite 本地自检', true, '数据库已打开'));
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
