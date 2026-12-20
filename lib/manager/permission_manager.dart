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
  final ValueNotifier<String> statusText = ValueNotifier<String>('等待存储权限');
  Future<bool> requestStoragePermission() async {
    if (!Platform.isAndroid) { hasAllFileAccessPermission = true; statusText.value = '当前平台无需 Android 文件访问权限'; return true; }
    try {
      final current = await Permission.manageExternalStorage.status;
      final result = current.isGranted ? current : await Permission.manageExternalStorage.request();
      hasAllFileAccessPermission = result.isGranted;
      if (!hasAllFileAccessPermission) {
        statusText.value = result.isPermanentlyDenied ? '文件访问权限被永久拒绝，请在系统设置中允许“所有文件访问权限”' : '未获得所有文件访问权限，请授权后重试';
        GameLogger.instance.warn(statusText.value); return false;
      }
      statusText.value = '文件访问权限已获得'; return true;
    } catch (e, st) {
      hasAllFileAccessPermission = false; statusText.value = '请求文件访问权限失败：$e';
      GameLogger.instance.error(statusText.value, e, st); return false;
    }
  }
  Future<bool> selectMir2Directory() async {
    if (!hasAllFileAccessPermission) { statusText.value = '请先授予所有文件访问权限'; return false; }
    try {
      final selected = await FilePicker.platform.getDirectoryPath(dialogTitle: '选择 mir2 游戏根目录');
      if (selected == null || selected.isEmpty) { statusText.value = '未选择目录'; return false; }
      gameRootPath = selected; statusText.value = '已选择目录：$selected'; return true;
    } catch (e, st) {
      statusText.value = '目录选择失败：$e'; GameLogger.instance.error(statusText.value, e, st); return false;
    }
  }
  Future<bool> validateMir2Root() async {
    final path = gameRootPath;
    if (path == null || path.isEmpty) { statusText.value = '尚未选择 mir2 根目录'; return false; }
    try {
      final root = Directory(path);
      if (!await root.exists()) { statusText.value = '目录不存在：$path'; return false; }
      final hum = File('${root.path}/Hum.wil');
      final map = Directory('${root.path}/map');
      final server = Directory('${root.path}/server');
      final humOk = await hum.exists(), mapOk = await map.exists(), serverOk = await server.exists();
      if (!humOk || !mapOk || !serverOk) {
        final missing = <String>[if (!humOk) 'Hum.wil', if (!mapOk) 'map/', if (!serverOk) 'server/'];
        statusText.value = '目录校验失败，缺少：${missing.join('、')}';
        GameLogger.instance.warn(statusText.value); return false;
      }
      statusText.value = 'mir2 根目录校验通过';
      GameLogger.instance.info('Validated mir2 root: $path'); return true;
    } catch (e, st) {
      statusText.value = '目录校验异常：$e'; GameLogger.instance.error(statusText.value, e, st); return false;
    }
  }
}
