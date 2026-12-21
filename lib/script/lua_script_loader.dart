import 'dart:io';

import '../manager/game_logger.dart';
import '../manager/permission_manager.dart';

class LoadedLuaScript {
  const LoadedLuaScript({required this.name, required this.source, required this.dependencies, required this.protocolVersion});
  final String name;
  final String source;
  final List<String> dependencies;
  final int protocolVersion;
}

class LuaScriptLoader {
  LuaScriptLoader({PermissionManager? permissionManager, GameLogger? logger})
      : _permissionManager = permissionManager ?? PermissionManager.instance,
        _logger = logger ?? GameLogger.instance;

  final PermissionManager _permissionManager;
  final GameLogger _logger;
  final Map<String, String> _sourceCache = <String, String>{};
  final Map<String, List<String>> scriptDep = <String, List<String>>{};
  final Map<String, int> _protocolVersions = <String, int>{};

  Future<List<LoadedLuaScript>> loadTree(String scriptName) async {
    final ordered = <LoadedLuaScript>[];
    final visiting = <String>{};
    final visited = <String>{};
    Future<void> visit(String name) async {
      final normalized = _normalizeName(name);
      if (visited.contains(normalized)) return;
      if (!visiting.add(normalized)) throw FormatException('Lua dependency cycle: $normalized');
      final source = await _readSource(normalized);
      final dependencies = _parseDependencies(source);
      scriptDep[normalized] = dependencies;
      final version = _parseProtocolVersion(source);
      if (version == null) {
        throw FormatException('Missing @protocol-version in $normalized.lua');
      }
      _protocolVersions[normalized] = version;
      for (final dependency in dependencies) {
        await visit(dependency);
      }
      visiting.remove(normalized);
      visited.add(normalized);
      ordered.add(LoadedLuaScript(name: normalized, source: source, dependencies: List<String>.unmodifiable(dependencies), protocolVersion: version));
    }
    try {
      await visit(scriptName);
      return ordered;
    } catch (error, stackTrace) {
      _logger.error('Lua script load failed: $scriptName', error, stackTrace);
      rethrow;
    }
  }

  void invalidate(String scriptName) {
    final invalid = <String>{_normalizeName(scriptName)};
    var changed = true;
    while (changed) {
      changed = false;
      for (final entry in scriptDep.entries) {
        if (!invalid.contains(entry.key) && entry.value.any(invalid.contains)) {
          invalid.add(entry.key);
          changed = true;
        }
      }
    }
    for (final name in invalid) {
      _sourceCache.remove(name);
      _protocolVersions.remove(name);
      scriptDep.remove(name);
    }
    _logger.info('Lua cache invalidated: ' + invalid.join(', '));
  }

  void clear() {
    _sourceCache.clear();
    _protocolVersions.clear();
    scriptDep.clear();
  }

  String _normalizeName(String name) {
    var normalized = name.trim().replaceAll(r'\', '/');
    if (normalized.endsWith('.lua')) normalized = normalized.substring(0, normalized.length - 4);
    final parts = normalized.split('/');
    if (normalized.isEmpty || normalized.startsWith('/') ||
        parts.any((part) => part.isEmpty || part == '.' || part == '..')) {
      throw ArgumentError.value(name, 'scriptName', 'invalid script path');
    }
    return normalized;
  }

  Future<String> _readSource(String name) async {
    final cached = _sourceCache[name];
    if (cached != null) return cached;
    final path = await _permissionManager.findResourceFile(
      '$name.lua',
      searchDirectories: const <String>['server', 'data'],
    );
    if (path == null) {
      throw FileSystemException(
        'Lua script $name.lua not found; searched server/ and data/',
      );
    }
    try {
      final source = await File(path).readAsString();
      _sourceCache[name] = source;
      return source;
    } on FileSystemException catch (error, stackTrace) {
      _logger.error('Lua script file not found or unreadable: $path', error, stackTrace);
      rethrow;
    }
  }

  List<String> _parseDependencies(String source) {
    final result = <String>[];
    final pattern = RegExp(r'^\s*--\s*@depends\s+([A-Za-z0-9_./-]+)\s*$', multiLine: true);
    for (final match in pattern.allMatches(source)) {
      final dependency = _normalizeName(match.group(1)!);
      if (!result.contains(dependency)) result.add(dependency);
    }
    return result;
  }

  int? _parseProtocolVersion(String source) {
    final match = RegExp(r'^\s*--\s*@protocol-version\s+(\d+)\s*$', multiLine: true).firstMatch(source);
    return match == null ? null : int.tryParse(match.group(1)!);
  }
}
