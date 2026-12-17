# Mir2 Android 同机共存框架引擎架构设计

状态：阶段 A 设计草案。此文档不代表代码已实现。

## 1. 目标与边界

构建单 APK Android 工程，客户端与服务端在同一应用中共存。服务端拥有唯一权威游戏状态；客户端负责输入、渲染和状态插值。默认使用进程内服务端线程与 Unix Domain Socket（Android LocalSocket）通信，同时保留 TCP 远端传输适配能力。

本阶段只锁定模块边界、线程职责、接口契约和验收口径，不实现战斗、掉落、交易等业务。

## 2. 六个逻辑服务映射

六个服务是逻辑服务，不要求对应六个 Android 进程。

| 逻辑服务 | 执行上下文 | 职责 | 禁止事项 |
|---|---|---|---|
| LogGate | 网络 I/O 线程中的路由模块 | 握手、版本检查、登录包路由、错误计数 | 等待数据库或 World Tick |
| GameGate | 网络 I/O 线程中的路由模块 | 游戏包切分、序号检查、限频、会话路由 | 直接修改 World 状态 |
| SelGate | 网络 I/O 线程中的路由模块 | 角色列表/选择/进场路由 | 持有权威角色状态 |
| LoginSrv | 认证工作线程 | 账号校验、锁定策略、票据签发 | 在网络 I/O 线程同步访问 DB |
| GameSrv | 独立 World Tick 线程 | 场景、实体、移动与后续玩法权威逻辑 | Tick 内文件 I/O、数据库 I/O、阻塞等待 |
| DBSrv | 数据库工作线程 | SQLite 事务、批量存盘、恢复扫描 | 直接修改 World 内存对象 |

### 2.1 线程清单

1. Android Main：Activity、权限申请、Service 生命周期入口。
2. Client Render：OpenGL ES 渲染循环；只读取不可变状态快照。
3. Network I/O：LocalSocket/TCP 收发、半包/粘包切分、连接状态。
4. World Tick：串行处理权威游戏状态，固定步长；初始建议 100ms，待参考源码核验。
5. Login Worker：认证和票据业务；通过异步请求访问数据库。
6. DB Worker：SQLite 事务和持久化。
7. Resource Workers：图集、地图、配置、音频异步读取与解码。

网络与服务间通信使用有界队列。队列满时按消息语义处理：可丢弃的遥测/冗余状态可丢弃并计数；可靠业务命令必须拒绝并返回明确错误或施加背压。World Tick 不等待队列生产者或数据库。

## 3. 线程时钟与状态同步

- World Tick 使用单调时钟和固定步长；不以客户端帧率驱动。
- 客户端渲染目标 60 FPS，与服务端 Tick 解耦。
- 服务端快照携带 tickSequence 与 serverTime。
- 客户端维护有界快照缓冲，在相邻权威快照之间插值。
- 客户端可做纯视觉预测；服务端校正时平滑回归权威状态。
- 最终位置、碰撞、伤害、掉落归属、物品转移均由服务端决定。

Tick 内部顺序建议：排空入站命令 → 校验并更新权威状态 → 生成待发送事件/快照 → 标记脏数据 → 向 DB 队列提交持久化意图。Tick 内不得执行数据库或文件 I/O。

## 4. 传输架构

### 4.1 默认 LocalSocket

默认使用 Android LocalSocket（Unix Domain Socket），理由：同机通信不依赖网络接口、不占用公开 TCP 端口，且与 Android 平台 API 适配直接。vsock 面向虚拟机边界，不作为普通 Android 应用默认方案；匿名管道不适合本工程需要的可插拔连接模型。

传输抽象只负责连接、发送字节、接收字节、关闭和连接状态。协议编解码位于共享协议层；业务处理不感知底层传输。

### 4.2 远端切换点

客户端通过 TransportFactory 选择 LocalSocketTransport 或 TcpSocketTransport。服务端业务与协议处理不区分本机/远端。远端模式需另行配置 TLS/认证策略；不能将本机票据机制直接视为互联网安全方案。

## 5. 同机鉴权设计

LocalSocket 使用随机化 socket 名称并校验本地连接身份；应用层握手采用一次性票据与 HMAC 证明。建议字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| protocolVersion | UInt16 | 协议版本 |
| clientNonce | 16 bytes | 客户端随机数 |
| sessionTicket | 32 bytes | 一次性短期票据 |
| timestamp | Int64 | Unix 毫秒时间 |
| clientInstanceId | 16 bytes | 客户端实例随机标识 |
| proof | 32 bytes | HMAC-SHA256 证明 |

校验顺序：连接身份/通道检查 → 长度与协议版本检查 → 时间窗口与 nonce 重放检查 → 票据有效性检查 → HMAC 验证 → 原子消费票据 → 建立会话。票据应有短有效期、单次消费和进程重启失效策略。

TCP 回环调试模式应绑定 loopback、使用随机端口并执行相同应用层认证。随机端口不是认证本身。LocalSocket 不使用“随机 TCP 端口”作为安全措施。

## 6. 资源与存储边界

- 主资源根目录固定为设备共享存储根目录下的 mir2：/sdcard/mir2（兼容路径 /storage/emulated/0/mir2）。
- assets 只允许放首次启动兜底资源和配置模板，不得成为正式资源唯一来源。
- 客户端资源访问只读；数据库、账号、角色和存档放应用私有目录。
- Android 11+ 存储访问受分区存储限制；必须实现权限/目录访问能力检查和明确引导，不允许静默黑屏。
- 目录缺失：显示资源引导错误页并阻止进入游戏场景。
- 非关键图集损坏：显示占位资源并记录具体文件/索引；关键索引或地图损坏：阻止对应场景加载。
- 版本不符：资源版本闸门拒绝不兼容组合并显示检测值/要求值。
- 日志导出通过 Android 公共 Downloads 的受支持 API 完成，文件名带时间戳。

具体 WIL/WIX、WZL/WZS、PAK、MAP 等格式和目录命名必须以实际参考仓库及用户资源样本核验后确定。

## 7. 工程分层与目录契约

仓库根目录采用用户指定的 mir2-android 布局；Git 仓库名称仍为 ybmir2。

```text
mir2-android/
  settings.gradle.kts
  build.gradle.kts
  gradle.properties
  app/
    build.gradle.kts
    src/main/
      AndroidManifest.xml
      java/com/mir2/android/
        MainActivity.kt
        client/
          render/       # 渲染循环、场景与快照绘制
          input/        # InputCommand 与输入采集
          net/          # Transport 适配器与连接状态
          ui/           # 设置、服务状态、资源诊断 UI
          settings/     # 客户端配置
        server/
          core/         # Runtime、服务注册、生命周期
          gate/         # LogGate、GameGate、SelGate
          login/        # LoginSrv
          game/         # GameSrv、Scene、Entity
          db/           # DBSrv、DBQueue
      cpp/
        CMakeLists.txt
        native-lib.cpp
        packet/         # 经基准测试确认后才放入 native 的编解码热点
        resource/       # 经验证的资源解析热点
        pathfinding/    # 经验证的寻路热点
      assets/           # 仅最小兜底资源/配置模板
  core/
    build.gradle.kts
    src/main/kotlin/com/mir2/core/
      protocol/         # PacketHeader、Opcode、PacketCodec 契约
      message/          # 服务间消息
      config/
      constants/
      util/
  tools/
    resource_check/
    packet_dump/
    packet_compare/
  docs/
    architecture.md
    protocol.md
    opcode.csv
    milestones.md
```

### 7.1 依赖方向

- app/client → core。
- app/server → core。
- app → Android 平台 API。
- core 不依赖 app、Android UI、数据库实现或渲染实现。
- client 不得直接调用 server 内部类；只能通过 Transport + 协议。
- server 不得依赖 client UI/render/input。
- World 模块不得依赖 SQLite 具体实现；通过持久化端口向 DBSrv 提交命令。
- JNI 仅由资源/协议/算法适配层调用，不允许 JNI 回调直接改 UI 或 World 状态。

### 7.2 模块图

```text
Android Platform
      |
     app
   /     \
client   server
   \     /
     core
```

更严格地说，client 与 server 仅共享 core 中的协议/常量/不可变数据契约，不允许彼此直接依赖。

## 8. 核心接口契约（设计签名）

以下为接口草案，不是已经存在的代码：

- Transport.connect(): Result<Connection>
- Connection.send(bytes: ByteArray): SendResult
- Connection.setReceiver(receiver: (ByteArray) -> Unit)
- Connection.close()
- Connection.state: ConnectionState
- TransportFactory.create(mode: TransportMode, config: TransportConfig): Transport
- PacketCodec.encode(packet: Packet): ByteArray
- PacketCodec.feed(bytes: ByteArray): List<Packet>
- PacketRegistry.register(opcode: UShort, handler: PacketHandler)
- ServerRuntime.start(): Result<Unit>
- ServerRuntime.stop(reason: StopReason)
- WorldCommandQueue.offer(command: WorldCommand): QueueOfferResult
- WorldSnapshotProvider.latest(): WorldSnapshot
- PersistencePort.submit(command: PersistenceCommand): QueueOfferResult
- ResourceCatalog.inspect(root: Path): ResourceInspectionReport

## 9. 初始协议头草案

为便于骨架阶段先定义内部协议，暂拟 7 字节固定头：

| 偏移 | 字节数 | 字段 |
|---:|---:|---|
| 0 | 2 | length |
| 2 | 2 | opcode |
| 4 | 2 | sequence |
| 6 | 1 | checksum |
| 7 | N | payload |

暂定 LE 仅作为新工程内部草案；length 是否包含包头、checksum 算法、sequence 语义、是否需要加密/压缩均未确认。严禁将此草案称为原版 Mir2 协议。

## 10. Android 构建建议

- Kotlin + Gradle Kotlin DSL；C++/JNI 仅用于有性能证据的热点。
- 初始建议 minSdk 26：覆盖较广的现代 Android 设备，同时减少旧版存储/后台行为兼容负担；最终按目标测试机和权限策略确认。
- targetSdk 使用构建时 Android Gradle Plugin 支持的最新稳定 API，不在设计文档中写死未来版本号。
- ABI 首选 arm64-v8a；是否附带其他 ABI 由目标设备决定。
- OpenGL ES 3.0；Vulkan 仅预留，不纳入 M0 验收。
- 前台 Service 提升后台运行期间的可见性与进程重要性，但不保证系统永不回收；必须实现可恢复的生命周期与停服流程。

## 11. 待参考仓库核验

收到 REF-VANILLA、REF-CRYSTAL、REF-JAVA/REF-GO 后，逐项核验服务边界、封包字段、字节序、校验、端口、Tick、资源格式和数值规则。冲突按用户指定优先级处理；无法裁决的冲突列明证据并询问，不自行静默选定。

## 12. 本阶段未实现

本仓库当前仅有设计文档。Transport、Service、Activity、PacketCodec、数据库、资源解析、渲染器、测试和 APK 均尚未实现。进入阶段 B 后逐项创建并执行构建/设备验收。
