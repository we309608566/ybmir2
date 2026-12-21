import 'dart:io';

import 'package:device_info_plus/device_info_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:permission_handler/permission_handler.dart';

import 'game_logger.dart';

/// Android game data is pinned to one root; server/ is a child of that root.
class PermissionManager {
  PermissionManager._();
  static final PermissionManager instance = PermissionManager._();

  static const String defaultGameRootPath = '/storage/emulated/0/mir2';
  static const String serverDirectoryName = 'server';
  static const List<String> resourceDirectories = <String>['data', 'map', 'wav', 'server'];

  bool hasAllFileAccessPermission = false;
  String? gameRootPath;
  final ValueNotifier<String> statusText =
      ValueNotifier<String>('等待存储权限');

  String get serverRootPath {
    final root = gameRootPath;
    if (root == null || root.isEmpty) {
      throw StateError('mir2 game root is not initialized');
    }
    return '$root/$serverDirectoryName';
  }

  Future<bool> requestStoragePermission() async {
    if (!Platform.isAndroid) {
      hasAllFileAccessPermission = true;
      gameRootPath = defaultGameRootPath;
      statusText.value = '非 Android 平台：使用固定游戏目录 $defaultGameRootPath';
      return true;
    }
    try {
      final androidInfo = await DeviceInfoPlugin().androidInfo;
      final PermissionStatus result;
      if (androidInfo.version.sdkInt >= 30) {
        final current = await Permission.manageExternalStorage.status;
        result = current.isGranted
            ? current
            : await Permission.manageExternalStorage.request();
      } else {
        final current = await Permission.storage.status;
        result = current.isGranted
            ? current
            : await Permission.storage.request();
      }
      hasAllFileAccessPermission = result.isGranted;
      if (!hasAllFileAccessPermission) {
        gameRootPath = null;
        statusText.value = result.isPermanentlyDenied
            ? '文件访问权限被永久拒绝，请在系统设置中允许文件访问权限'
            : '未获得文件访问权限，请授权后重试';
        GameLogger.instance.warn(statusText.value);
        return false;
      }
      gameRootPath = defaultGameRootPath;
      statusText.value = '文件访问权限已获得，游戏目录固定为 $defaultGameRootPath';
      GameLogger.instance.info('Game root fixed: $defaultGameRootPath');
      return true;
    } catch (error, stackTrace) {
      hasAllFileAccessPermission = false;
      gameRootPath = null;
      statusText.value = '请求文件访问权限失败：$error';
      GameLogger.instance.error(statusText.value, error, stackTrace);
      return false;
    }
  }

  /// Keeps the old screen entry point but no longer opens a directory picker.
  Future<bool> selectMir2Directory() async {
    if (!hasAllFileAccessPermission) {
      statusText.value = '请先授予文件访问权限';
      return false;
    }
    gameRootPath = defaultGameRootPath;
    statusText.value = '资源搜索目录：$defaultGameRootPath（包含 data/map/wav/server）';
    return true;
  }

  /// Resolve all relative resources under mir2/. Absolute paths outside the
  /// root and parent-directory traversal are rejected.
  String resolveGamePath(String path) {
    final root = gameRootPath;
    if (root == null || root.isEmpty) {
      throw StateError('gameRootPath is not configured; grant file permission first');
    }
    if (path.trim().isEmpty) {
      throw ArgumentError.value(path, 'path', 'must not be empty');
    }
    final normalizedRoot = _normalizeAbsolute(root);
    final candidate = _isAbsolutePath(path)
        ? _normalizeAbsolute(path)
        : _normalizeAbsolute('$normalizedRoot/$path');
    if (candidate != normalizedRoot &&
        !candidate.startsWith('$normalizedRoot/')) {
      throw ArgumentError.value(
        path,
        'path',
        'resource path must stay inside $normalizedRoot',
      );
    }
    return candidate;
  }

  Future<bool> validateMir2Root() async {
    if (!hasAllFileAccessPermission) {
      statusText.value = '尚未获得文件访问权限';
      return false;
    }
    gameRootPath = defaultGameRootPath;
    try {
      final root = Directory(defaultGameRootPath);
      if (!await root.exists()) {
        statusText.value = '游戏目录不存在：$defaultGameRootPath';
        GameLogger.instance.warn(statusText.value);
        return false;
      }
      // Stage 10 contract: all four typed resource directories are mandatory.
      final requiredDirectories = resourceDirectories;
      final missing = <String>[];
      for (final name in requiredDirectories) {
        if (!await Directory('$defaultGameRootPath/$name').exists()) {
          missing.add('$name/');
        }
      }
      if (missing.isNotEmpty) {
        statusText.value =
            '$defaultGameRootPath 校验失败，缺少必要目录：${missing.join('、')}';
        GameLogger.instance.warn(statusText.value);
        return false;
      }
      statusText.value =
          '游戏目录校验通过：$defaultGameRootPath（data/map/wav/server 四类目录均存在）';
      GameLogger.instance.info(statusText.value);
      return true;
    } catch (error, stackTrace) {
      statusText.value = '目录校验异常：$error';
      GameLogger.instance.error(statusText.value, error, stackTrace);
      return false;
    }
  }

  /// Searches only the explicitly selected resource folders. The game root
  /// itself is intentionally never a search location.
  Future<String?> findResourceFile(
    String requestedName, {
    required List<String> searchDirectories,
  }) async {
    final root = gameRootPath;
    if (root == null || root.isEmpty) {
      throw StateError('gameRootPath is not configured');
    }
    final allowed = <String>{'data', 'map', 'wav', 'server'};
    final dirs = searchDirectories.toSet().toList(growable: false);
    if (dirs.isEmpty || dirs.any((dir) => !allowed.contains(dir))) {
      throw ArgumentError.value(searchDirectories, 'searchDirectories',
          'only data/map/wav/server are allowed');
    }
    final normalized = requestedName.replaceAll(r'\\', '/');
    if (normalized.startsWith('/') ||
        normalized.split('/').any((part) => part == '..')) {
      throw ArgumentError.value(requestedName, 'requestedName',
          'absolute paths and parent traversal are not allowed');
    }
    final requestedBase = normalized.split('/').last.toLowerCase();
    final requestedRelative = normalized.contains('/')
        ? normalized.substring(normalized.indexOf('/') + 1).toLowerCase()
        : null;
    final searched = <String>[];
    for (final dirName in dirs) {
      final directory = Directory('$root/$dirName');
      searched.add(directory.path);
      if (!await directory.exists()) continue;
      try {
        await for (final entity in directory.list(recursive: true, followLinks: false)) {
          if (entity is! File) continue;
          final path = entity.path.replaceAll(r'\\', '/');
          final lower = path.toLowerCase();
          final matches = requestedRelative == null
              ? lower.split('/').last == requestedBase
              : lower.endsWith('/$requestedRelative');
          if (matches) {
            GameLogger.instance.info(
                'Resource found: $requestedName -> $path (searched: ${searched.join(', ')})');
            return path;
          }
        }
      } catch (error, stackTrace) {
        GameLogger.instance.warn('Resource directory search failed: ${directory.path}: $error');
        GameLogger.instance.error('Resource search stack', error, stackTrace);
      }
    }
    GameLogger.instance.warn(
        'Resource not found: $requestedName; searched subdirectories: ${searched.join(', ')}');
    return null;
  }

  Future<String?> findAudioFile(String fileName) =>
      findResourceFile(fileName, searchDirectories: const <String>['wav']);

  static bool _isAbsolutePath(String path) =>
      path.startsWith('/') || RegExp(r'^[A-Za-z]:[\\\\/]').hasMatch(path);

  static String _normalizeAbsolute(String path) {
    final slashPath = path.replaceAll('\\\\', '/');
    final driveMatch = RegExp(r'^[A-Za-z]:').firstMatch(slashPath);
    final prefix = driveMatch?.group(0) ??
        (slashPath.startsWith('/') ? '/' : '');
    final remainder = driveMatch == null
        ? slashPath
        : slashPath.substring(driveMatch.end);
    final segments = <String>[];
    for (final segment in remainder.split('/')) {
      if (segment.isEmpty || segment == '.') continue;
      if (segment == '..') {
        if (segments.isNotEmpty) segments.removeLast();
      } else {
        segments.add(segment);
      }
    }
    final joined = segments.join('/');
    if (prefix == '/') return joined.isEmpty ? '/' : '/$joined';
    if (prefix.isNotEmpty) return joined.isEmpty ? '$prefix/' : '$prefix/$joined';
    return joined;
  }
}
