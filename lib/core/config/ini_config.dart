/// Small, dependency-free INI parser for the original client's configuration files.
///
/// Supported syntax: sections, key/value pairs, blank lines, and ';' comments.
/// Keys and section names are case-insensitive. Quoted values are unwrapped.
/// Duplicate keys use the last value, matching common Windows INI behavior.
class IniDocument {
  IniDocument._(this._sections);

  final Map<String, Map<String, String>> _sections;

  static IniDocument parse(String source) {
    final sections = <String, Map<String, String>>{'': <String, String>{}};
    var currentSection = '';
    final lines = source.replaceAll('\r\n', '\n').replaceAll('\r', '\n').split('\n');

    for (var index = 0; index < lines.length; index++) {
      final raw = lines[index];
      final line = raw.trim();
      if (line.isEmpty || line.startsWith(';') || line.startsWith('#')) continue;

      if (line.startsWith('[') && line.endsWith(']')) {
        final name = line.substring(1, line.length - 1).trim().toLowerCase();
        if (name.isEmpty) {
          throw FormatException('Empty INI section name at line ${index + 1}.');
        }
        currentSection = name;
        sections.putIfAbsent(currentSection, () => <String, String>{});
        continue;
      }

      final separator = line.indexOf('=');
      if (separator <= 0) {
        throw FormatException('Expected key=value at line ${index + 1}.');
      }
      final key = line.substring(0, separator).trim().toLowerCase();
      if (key.isEmpty) {
        throw FormatException('Empty INI key at line ${index + 1}.');
      }
      var value = line.substring(separator + 1).trim();
      if (value.length >= 2 &&
          ((value.startsWith('"') && value.endsWith('"')) ||
              (value.startsWith("'") && value.endsWith("'")))) {
        value = value.substring(1, value.length - 1);
      }
      sections[currentSection]![key] = value;
    }
    return IniDocument._(sections);
  }

  String? get(String section, String key) =>
      _sections[section.toLowerCase()]?[key.toLowerCase()];

  String getString(String section, String key, {required String fallback}) =>
      get(section, key) ?? fallback;

  int getInt(String section, String key, {required int fallback}) =>
      int.tryParse(get(section, key) ?? '') ?? fallback;

  bool getBool(String section, String key, {required bool fallback}) {
    final value = get(section, key)?.trim().toLowerCase();
    if (value == null) return fallback;
    if (const {'1', 'true', 'yes', 'on'}.contains(value)) return true;
    if (const {'0', 'false', 'no', 'off'}.contains(value)) return false;
    return fallback;
  }

  Map<String, String> section(String name) =>
      Map.unmodifiable(_sections[name.toLowerCase()] ?? const {});

  List<String> get sectionNames => List.unmodifiable(_sections.keys);
}

/// Immutable settings snapshot loaded once during application bootstrap.
class AppConfig {
  const AppConfig({
    required this.dataPath,
    required this.enableIntro,
    required this.introFps,
    required this.bgmEnabled,
    required this.soundEffectEnabled,
    required this.clientVersion,
    required this.loginServerAddress,
    required this.loginServerPort,
    required this.clientVersionNumber,
    required this.runLoginCode,
    required this.windowsAnsiCodePage,
    required this.dialogBaseWidth,
    required this.dialogBaseHeight,
    required this.warnings,
  });

  final String dataPath;
  final bool enableIntro;
  final int introFps;
  final bool bgmEnabled;
  final bool soundEffectEnabled;
  final String clientVersion;
  final String loginServerAddress;
  final int loginServerPort;
  final int clientVersionNumber;
  final int runLoginCode;
  final String windowsAnsiCodePage;
  final int dialogBaseWidth;
  final int dialogBaseHeight;
  final List<String> warnings;

  factory AppConfig.fromIni(IniDocument ini) {
    final warnings = <String>[];
    String stringValue(String section, String key, String fallback) {
      final value = ini.get(section, key);
      if (value == null) warnings.add('Missing [$section].$key; using default.');
      return value ?? fallback;
    }

    int intValue(String section, String key, int fallback) {
      final raw = ini.get(section, key);
      final parsed = int.tryParse(raw ?? '');
      if (raw == null || parsed == null) {
        warnings.add('Missing or invalid [$section].$key; using $fallback.');
        return fallback;
      }
      return parsed;
    }

    bool boolValue(String section, String key, bool fallback) {
      final raw = ini.get(section, key);
      if (raw == null) {
        warnings.add('Missing [$section].$key; using default.');
        return fallback;
      }
      final normalized = raw.toLowerCase();
      if (const {'1', 'true', 'yes', 'on'}.contains(normalized)) return true;
      if (const {'0', 'false', 'no', 'off'}.contains(normalized)) return false;
      warnings.add('Invalid [$section].$key="$raw"; using default.');
      return fallback;
    }

    final fps = intValue('Video', 'IntroFps', 15);
    final width = intValue('UI', 'DialogBaseWidth', 320);
    final height = intValue('UI', 'DialogBaseHeight', 240);
    final loginServerAddress = stringValue('Setup', 'ServerAddr', '').trim();
    final loginServerPort = intValue('Setup', 'ServerPort', 0);
    if (loginServerAddress.isEmpty ||
        loginServerPort < 1 ||
        loginServerPort > 65535) {
      warnings.add('LOGIN_GATE_ENDPOINT_INVALID; configure [Setup].ServerAddr and [Setup].ServerPort.');
    }
    return AppConfig(
      dataPath: stringValue('Data', 'DataPath', 'data/'),
      enableIntro: boolValue('Video', 'EnableIntro', true),
      introFps: fps > 0 ? fps : 15,
      bgmEnabled: boolValue('Sound', 'BGM', true),
      soundEffectEnabled: boolValue('Sound', 'SoundEffect', true),
      clientVersion: stringValue('Version', 'ClientVersion', '2.0.1.1'),
      loginServerAddress: loginServerAddress,
      loginServerPort: loginServerPort,
      clientVersionNumber: 120040918,
      runLoginCode: 9,
      windowsAnsiCodePage: stringValue('Encoding', 'WindowsAnsiCodePage', 'GBK'),
      dialogBaseWidth: width > 0 ? width : 320,
      dialogBaseHeight: height > 0 ? height : 240,
      warnings: List.unmodifiable(warnings),
    );
  }
}

/// A configured game gateway. Invalid endpoints are discarded by the parser.
class ServerEndpoint {
  const ServerEndpoint({
    required this.name,
    required this.host,
    required this.port,
    required this.version,
    required this.recommended,
  });

  final String name;
  final String host;
  final int port;
  final String version;
  final bool recommended;
}

class ServerListConfig {
  const ServerListConfig({required this.servers, required this.warnings});

  final List<ServerEndpoint> servers;
  final List<String> warnings;

  factory ServerListConfig.fromIni(IniDocument ini) {
    final warnings = <String>[];
    final servers = <ServerEndpoint>[];
    for (final sectionName in ini.sectionNames) {
      if (!sectionName.startsWith('server')) continue;
      final values = ini.section(sectionName);
      final name = values['name']?.trim() ?? '';
      final host = values['ip']?.trim() ?? '';
      final port = int.tryParse(values['port'] ?? '');
      final validHost = host.isNotEmpty && !host.contains(RegExp(r'\s'));
      if (name.isEmpty || !validHost || port == null || port < 1 || port > 65535) {
        warnings.add('Skipped invalid server section [$sectionName].');
        continue;
      }
      final recommendedValue = (values['recommended'] ?? '0').toLowerCase();
      servers.add(ServerEndpoint(
        name: name,
        host: host,
        port: port,
        version: values['version'] ?? '',
        recommended: const {'1', 'true', 'yes', 'on'}.contains(recommendedValue),
      ));
    }
    return ServerListConfig(
      servers: List.unmodifiable(servers),
      warnings: List.unmodifiable(warnings),
    );
  }
}
