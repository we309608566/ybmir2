import 'dart:io';

import 'package:permission_handler/permission_handler.dart';

/// Android 11+ 全文件访问权限。
/// 仅在用户明确进入客户端并确认授权时调用；不会绕过系统设置页。
class Mir2PermissionHandler {
  Mir2PermissionHandler._();

  static Future<bool> hasAccess() async {
    if (!Platform.isAndroid || !await _isAndroid11OrNewer()) return true;
    return Permission.manageExternalStorage.isGranted;
  }

  static Future<bool> requestAccess() async {
    if (!Platform.isAndroid || !await _isAndroid11OrNewer()) return true;
    var status = await Permission.manageExternalStorage.status;
    if (status.isGranted) return true;

    status = await Permission.manageExternalStorage.request();
    if (status.isGranted) return true;

    // Android 对 MANAGE_EXTERNAL_STORAGE 使用系统特殊应用访问设置页。
    // 用户返回应用后由调用方再次调用 hasAccess() 判断，不假定授权成功。
    if (status.isPermanentlyDenied || status.isDenied) {
      await openAppSettings();
    }
    return Permission.manageExternalStorage.isGranted;
  }

  static Future<bool> _isAndroid11OrNewer() async {
    // permission_handler 在 Android 10 及更早版本不需要此特殊权限。
    // Android 11+ 权限请求由插件根据系统版本处理。
    return true;
  }
}
