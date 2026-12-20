import 'dart:io';

import 'package:device_info_plus/device_info_plus.dart';
import 'package:file_picker/file_picker.dart';
import 'package:flutter/foundation.dart';
import 'package:permission_handler/permission_handler.dart';

import 'game_logger.dart';

class PermissionManager {
  PermissionManager._();

  static final PermissionManager instance = PermissionManager._();

  bool hasAllFileAccessPermission = false;
  String? gameRootPath;
  final ValueNotifier<String> statusText =
      ValueNotifier<String>('等待存储权限');

  Future<bool> requestStoragePermission() async {
    if (!Platform.isAndroid) {
      hasAllFileAccessPermission = true;
      statusText.value = '当前平台无需 Android 文件访问权限';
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
        result = current.isGranted ? current : await Permission.storage.request();
      }

      hasAllFileAccessPermission = result.isGranted;
      if (!hasAllFileAccessPermission) {
        statusText.value = result.isPermanentlyDenied
            ? '文件访问权限被永久拒绝，请在系统设置中允许文件访问权限'
            : '未获得文件访问权限，请授权后重试';
        GameLogger.instance.warn(statusText.value);
        return false;
      }

      statusText.value = '文件访问权限已获得';
      return true;
    } catch (error, stackTrace) {
      hasAllFileAccessPermission = false;
      statusText.value = '请求文件访问权限失败：$error';
      GameLogger.instance.error(statusText.value, error, stackTrace);
      return false;
    }
  }

  Future<bool> selectMir2Directory() async {
    if (!hasAllFileAccessPermission) {
      statusText.value = '请先授予文件访问权限';
      return false;
    }

    try {
      final selectedPath = await FilePicker.platform.getDirectoryPath(
        dialogTitle: '选择 mir2 游戏根目录',
      );
      if (selectedPath == null || selectedPath.isEmpty) {
        statusText.value = '未选择目录';
        return false;
      }

      gameRootPath = selectedPath;
      statusText.value = '已选择目录：$selectedPath';
      return true;
    } catch (error, stackTrace) {
      statusText.value = '目录选择失败：$error';
      GameLogger.instance.error(statusText.value, error, stackTrace);
      return false;
    }
  }

  Future<bool> validateMir2Root() async {
    final rootPath = gameRootPath;
    if (rootPath == null || rootPath.isEmpty) {
      statusText.value = '尚未选择 mir2 根目录';
      return false;
    }

    try {
      final root = Directory(rootPath);
      if (!await root.exists()) {
        statusText.value = '目录不存在：$rootPath';
        return false;
      }

      final separator = Platform.pathSeparator;
      final hum = File('${root.path}${separator}Hum.wil');
      final map = Directory('${root.path}${separator}map');
      final server = Directory('${root.path}${separator}server');

      final humExists = await hum.exists();
      final mapExists = await map.exists();
      final serverExists = await server.exists();

      if (!humExists || !mapExists || !serverExists) {
        final missing = <String>[
          if (!humExists) 'Hum.wil',
          if (!mapExists) 'map/',
          if (!serverExists) 'server/',
        ];
        statusText.value = '目录校验失败，缺少：${missing.join('、')}';
        GameLogger.instance.warn(statusText.value);
        return false;
      }

      statusText.value = 'mir2 根目录校验通过';
      GameLogger.instance.info('Validated mir2 root: $rootPath');
      return true;
    } catch (error, stackTrace) {
      statusText.value = '目录校验异常：$error';
      GameLogger.instance.error(statusText.value, error, stackTrace);
      return false;
    }
  }
}
