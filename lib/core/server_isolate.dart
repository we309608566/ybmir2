import 'dart:async';
import 'dart:isolate';

/// ybmir2 的后台世界逻辑 Isolate。
///
/// 对应原版传奇机制：
/// - HEARTBEAT：模拟 M2 服务端世界循环心跳。
/// - NPC_POS：模拟服务端向客户端广播 NPC 实体坐标。
///
/// Isolate 之间只传递 Map、String、int、double 等可传输基础数据，
/// 不传递 Flame Component、Widget 或其他 UI 对象。
@pragma('vm:entry-point')
void serverEntry(SendPort mainSendPort) {
  var heartbeatCount = 0;
  var npcX = 100.0;
  var patrolDirection = 1.0;
  const npcY = 200.0;
  const patrolSpeed = 50.0; // 每秒移动 50 个逻辑像素。

  mainSendPort.send(<String, Object>{
    'type': 'LOG',
    'message': '[M2-Server] 世界 Isolate 已启动',
  });

  // 后台 Isolate 的模拟 M2 Tick。真实服务端接入后，这里替换为世界逻辑。
  Timer.periodic(const Duration(seconds: 1), (timer) {
    heartbeatCount++;

    npcX += patrolSpeed * patrolDirection;
    if (npcX >= 300.0) {
      npcX = 300.0;
      patrolDirection = -1.0;
    } else if (npcX <= 100.0) {
      npcX = 100.0;
      patrolDirection = 1.0;
    }

    // 消息一：心跳计数。
    mainSendPort.send(<String, Object>{
      'type': 'HEARTBEAT',
      'count': heartbeatCount,
      'online': 0,
    });

    // 消息二：NPC 坐标广播。主线程收到后再更新 Flame 组件。
    mainSendPort.send(<String, Object>{
      'type': 'NPC_POS',
      'x': npcX,
      'y': npcY,
    });
  });
}
