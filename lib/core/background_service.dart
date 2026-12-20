import 'dart:io';
import 'dart:isolate';

import 'package:flutter_foreground_task/flutter_foreground_task.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

/// Android 后台保活封装。
///
/// 原版传奇机制对应：客户端保持与 M2 服务端的网络会话。
/// Android 前台服务让进程拥有更高的存活优先级；allowWakeLock 申请 CPU
/// 部分唤醒锁，使屏幕关闭时后台任务仍有机会继续运行。
///
/// 注意：Wakelock 插件本身是“屏幕常亮锁”，不是 CPU 部分唤醒锁。
/// 它只在游戏页面位于前台时开启；切后台时关闭屏幕常亮，
/// CPU 唤醒锁由前台服务的 allowWakeLock 管理。
class YbMir2BackgroundService {
  YbMir2BackgroundService._();

  static final YbMir2BackgroundService instance =
      YbMir2BackgroundService._();

  static bool _initialized = false;

  /// 初始化并启动 Android 前台服务。
  Future<void> start() async {
    if (!Platform.isAndroid) {
      // 本阶段的 Android 前台服务只针对 Android；其他平台不启动。
      return;
    }

    if (!_initialized) {
      FlutterForegroundTask.init(
        androidNotificationOptions: AndroidNotificationOptions(
          channelId: 'ybmir2_m2_service',
          channelName: 'ybmir2 后台服务',
          channelDescription: '保持 ybmir2 M2 世界服务运行',
        ),
        iosNotificationOptions: const IOSNotificationOptions(
          showNotification: false,
          playSound: false,
        ),
        foregroundTaskOptions: const ForegroundTaskOptions(
          interval: 5000,
          isOnceEvent: false,
          autoRunOnBoot: false,
          allowWakeLock: true,
          allowWifiLock: true,
        ),
      );
      _initialized = true;
    }

    // Android 13+ 通知权限需要运行时申请。拒绝通知权限不等于授予保活保证。
    final permission = await FlutterForegroundTask.checkNotificationPermission();
    if (permission != NotificationPermission.granted) {
      await FlutterForegroundTask.requestNotificationPermission();
    }

    if (!await FlutterForegroundTask.isRunningService) {
      await FlutterForegroundTask.startService(
        notificationTitle: 'ybmir2 服务端运行中',
        notificationText: 'M2 世界服务正在后台保持运行',
        callback: ybMir2ForegroundStart,
      );
    }

    // 屏幕常亮仅用于前台游戏体验；切后台会关闭。
    await setScreenAwake(true);
  }

  /// 前台/后台切换时控制屏幕常亮锁。
  Future<void> setScreenAwake(bool enabled) async {
    if (!Platform.isAndroid) return;
    if (enabled) {
      await WakelockPlus.enable();
    } else {
      await WakelockPlus.disable();
    }
  }

  /// 用户主动退出游戏页面时停止前台服务。
  Future<void> stop() async {
    if (Platform.isAndroid) {
      if (await FlutterForegroundTask.isRunningService) {
        await FlutterForegroundTask.stopService();
      }
      await WakelockPlus.disable();
    }
  }
}

/// 必须是顶层入口，供 Android 前台服务在独立后台 Isolate 中启动。
@pragma('vm:entry-point')
void ybMir2ForegroundStart() {
  FlutterForegroundTask.setTaskHandler(YbMir2ForegroundTaskHandler());
}

/// 前台服务任务处理器。
///
/// 此任务处理器运行在插件创建的后台 Isolate 中，负责维持前台服务任务
/// 和更新常驻通知。当前 NPC 模拟仍由 GamePage 的 Isolate.spawn 执行；
/// 后续接入真实 TCP/WebSocket 会话时，应将真实网络 socket 生命周期迁入
/// 此前台服务任务，不能只依赖 UI 页面中的临时模拟循环。
class YbMir2ForegroundTaskHandler extends TaskHandler {
  int _serviceTicks = 0;

  @override
  void onStart(DateTime timestamp, SendPort? sendPort) {
    _serviceTicks = 0;
  }

  @override
  void onRepeatEvent(DateTime timestamp, SendPort? sendPort) {
    _serviceTicks++;
    FlutterForegroundTask.updateService(
      notificationTitle: 'ybmir2 服务端运行中',
      notificationText: '后台服务心跳：$_serviceTicks',
    );
  }

  @override
  void onDestroy(DateTime timestamp, SendPort? sendPort) {
    // Android 销毁服务时不操作 Flutter UI；系统仍可能因用户强停而终止进程。
  }
}
