import 'dart:io';

import '../core/config/ini_config.dart';

/// Configuration snapshot loaded from the selected mir2 root directory.
/// Both files are read from that root; resource subdirectories are handled by
/// ResourceManager and are not searched as fallbacks.
class ClientBootstrapConfig {
  const ClientBootstrapConfig({
    required this.rootPath,
    required this.app,
    required this.servers,
    required this.warnings,
  });

  final String rootPath;
  final AppConfig app;
  final ServerListConfig servers;
  final List<String> warnings;

  static Future<ClientBootstrapConfig> load(String rootPath) async {
    final normalizedRoot = rootPath.replaceAll(RegExp(r'[/\\]+$'), '');
    if (normalizedRoot.isEmpty) {
      throw ArgumentError.value(rootPath, 'rootPath', 'Resource root is empty.');
    }

    final warnings = <String>[];
    final appFile = File('$normalizedRoot/mir2.ini');
    final serverFile = File('$normalizedRoot/servers.ini');

    IniDocument appIni;
    if (await appFile.exists()) {
      appIni = IniDocument.parse(await appFile.readAsString());
    } else {
      warnings.add('CONFIG_MISSING path=${appFile.path}; built-in defaults applied.');
      appIni = IniDocument.parse('');
    }

    IniDocument serverIni;
    if (await serverFile.exists()) {
      serverIni = IniDocument.parse(await serverFile.readAsString());
    } else {
      warnings.add('CONFIG_MISSING path=${serverFile.path}; no server endpoints loaded.');
      serverIni = IniDocument.parse('');
    }

    final app = AppConfig.fromIni(appIni);
    final servers = ServerListConfig.fromIni(serverIni);
    warnings
      ..addAll(app.warnings)
      ..addAll(servers.warnings);

    return ClientBootstrapConfig(
      rootPath: normalizedRoot,
      app: app,
      servers: servers,
      warnings: List.unmodifiable(warnings),
    );
  }
}
