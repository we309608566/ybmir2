import 'dart:async';
import 'dart:isolate';

/// ybmir2 后台 M2 服务端 Isolate。
///
/// Phase 0.1 只模拟服务端主循环：接收主线程的 SendPort，
/// 每秒执行一次 Game Tick，并把日志发送回 UI 主 Isolate。
/// 后台 Isolate 不得直接操作 Flutter Widget 或调用 setState。
void serverEntry(SendPort mainSendPort) {
  var tickCount = 0;

  // 主 Isolate 将 ReceivePort.sendPort 作为 spawn 参数传入。
  // 后台持有这个 SendPort，就能向主线程发送消息。
  mainSendPort.send('[M2-Server] 服务端 Isolate 已启动');

  // 模拟 M2 核心循环。计时器运行在后台 Isolate，不阻塞 UI。
  Timer.periodic(const Duration(seconds: 1), (timer) {
    tickCount++;
    const onlinePlayers = 0; // 当前阶段尚未接入真实玩家管理。

    mainSendPort.send(
      '[M2-Server] Tick $tickCount: 世界状态正常, 在线人数: $onlinePlayers',
    );
  });
}
