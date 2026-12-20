import 'dart:io';

import 'package:shared_preferences/shared_preferences.dart';

/// VFS 路径配置：负责默认路径、持久化和 myserver/MirServer 兼容。
class PathManager {
  PathManager._();

  static const String defaultClientAssets = '/storage/emulated/0/mir2';
  static const String defaultServerConfig = '/storage/emulated/0/mir2/myserver';
  static const String _clientKey = 'ybmir2.client_assets_path';
  static const String _serverKey = 'ybmir2.server_config_path';

  /// 读取本地配置；首次启动时返回约定的默认目录。
  static Future<GamePaths> loadPaths() async {
    final prefs = await SharedPreferences.getInstance();
    return GamePaths(
      clientAssets: prefs.getString(_clientKey) ?? defaultClientAssets,
      serverConfig: prefs.getString(_serverKey) ?? defaultServerConfig,
    );
  }

  /// 保存用户设置的绝对路径。
  static Future<void> savePaths({
    required String clientAssets,
    required String serverConfig,
  }) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_clientKey, clientAssets.trim());
    await prefs.setString(_serverKey, serverConfig.trim());
  }

  /// myserver 为默认目录；若它不存在但同级 MirServer 存在，则兼容回退。
  /// 两个目录都不存在时保留用户配置，方便稍后安装资源。
  static Future<String> resolveServerConfigPath(String configuredPath) async {
    if (await Directory(configuredPath).exists()) return configuredPath;
    final normalized = configuredPath.replaceAll('\\', '/');
    final lower = normalized.toLowerCase();
    if (lower.endsWith('/myserver')) {
      final sibling = '${normalized.substring(0, normalized.length - 8)}MirServer';
      if (await Directory(sibling).exists()) return sibling;
    } else if (lower.endsWith('/mirserver')) {
      final sibling = '${normalized.substring(0, normalized.length - 9)}myserver';
      if (await Directory(sibling).exists()) return sibling;
    }
    return configuredPath;
  }
}

/// 两个目录的不可变配置对象。
class GamePaths {
  const GamePaths({required this.clientAssets, required this.serverConfig});
  final String clientAssets;
  final String serverConfig;
}
