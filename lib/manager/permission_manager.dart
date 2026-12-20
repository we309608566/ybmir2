import 'dart:io';
import 'package:file_picker/file_picker.dart';
import 'package:flutter/foundation.dart';
import 'package:permission_handler/permission_handler.dart';
import 'game_logger.dart';

class PermissionManager {
  PermissionManager._();
  static final PermissionManager instance = PermissionManager._();
  bool hasAllFileAccessPermission = false;
  String? gameRootPath;
  final ValueNotifier<String> statusText = ValueNotifier<String>('等待授予文件访问权限。');

  Future<bool> requestStoragePermission() async {
    if (!Platform.isAndroid) {
      hasAllFileAccessPermission = true;
      statusText.value = '当前平台无需 Android 全文件访问权限。';
      return true;
    }
    try {
      final current = await Permission.manageExternalStorage.status;
      final result = current.isGranted
          ? current
          : await Permission.manageExternalStorage.request();
      hasAllFileAccessPermission = result.isGranted;
      if (!hasAllFileAccessPermission) {
        statusText.value = result.isPermanentlyDenied
            ? '未获得文件访问权限，请在系统设置中允许“所有文件访问权限”。'
            : '文件访问权限被拒绝，无法继续加载游戏资源。';
        GameLogger.warn(statusText.value, tag: 'permission');
        return false;
      }
      statusText.value = '文件访问权限已获得。';
      return true;
    } catch (error, stackTrace) {
      hasAllFileAccessPermission = false;
      statusText.value = '请求文件访问权限失败：$error';
      GameLogger.error(statusText.value, tag: 'permission',
          exception: error, stackTrace: stackTrace);
      return false;
    }
  }

  Future<String?> selectMir2Directory() async {
    if (!hasAllFileAccessPermission) {
      statusText.value = '请先授予文件访问权限。';
      return null;
    }
    try {
      final selected = await FilePicker.platform.getDirectoryPath(
        dialogTitle: '选择传奇 mir2 游戏根目录',
      );
      if (selected == null || selected.isEmpty) {
        statusText.value = '未选择目录。';
        return null;
      }
      gameRootPath = selected;
      statusText.value = '已选择目录：$selected';
      return selected;
    } catch (error, stackTrace) {
      statusText.value = '选择目录失败：$error';
      GameLogger.error(statusText.value, tag: 'directory',
          exception: error, stackTrace: stackTrace);
      return null;
    }
  }

  Future<bool> validateMir2Root() async {
    final root = gameRootPath;
    if (root == null || root.isEmpty) {
      statusText.value = '请先选择 mir2 根目录。';
      return false;
    }
    final result = await validateMir2RootAt(root);
    statusText.value = result ?? '目录结构校验通过。';
    return result == null;
  }

  static Future<String?> validateMir2RootAt(String rootPath) async {
    try {
      final root = Directory(rootPath);
      if (!await root.exists()) return '所选目录不存在：$rootPath';
      final sep = Platform.pathSeparator;
      final humFile = File('${root.path}$sep' 'Hum.wil');
      final mapDirectory = Directory('${root.path}$sep' 'map');
      final serverDirectory = Directory('${root.path}$sep' 'server');
      final missing = <String>[];
      if (!await humFile.exists()) missing.add('Hum.wil');
      if (!await mapDirectory.exists()) missing.add('map/');
      if (!await serverDirectory.exists()) missing.add('server/');
      if (missing.isNotEmpty) return '目录缺少必要内容：${missing.join('、')}';
      return null;
    } on FileSystemException catch (error, stackTrace) {
      GameLogger.error('目录校验发生文件系统错误。', tag: 'directory',
          exception: error, stackTrace: stackTrace);
      return '无法读取所选目录：${error.message}';
    }
  }
}
