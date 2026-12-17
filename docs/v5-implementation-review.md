# v5 方案审查与实现记录

日期：2026-12-17  
仓库：we309608566/ybmir2  
状态：按模块推进；本文只记录已审查事实，不把计划写成已实现。

## 1. 本轮已落地

### LocalSocket 握手与资源限制
- 抽象命名空间使用每次启动随机 socket name；LocalSocket 不使用 TCP 端口号，因此“回环随机端口”应理解为“随机抽象 socket 名称”。真正随机 TCP 端口只用于 TCP listener。
- 握手票据长度字段由 DataOutputStream.writeInt/readInt 改成单字节长度，消除 Java DataOutputStream 默认大端与项目小端协议规范之间的歧义。票据本身仍为 ASCII URL-safe 字符串。
- 握手工作线程改为固定 2 个线程、容量 16 的有界队列；队列满时关闭新连接并记录 LOCAL_SOCKET_HANDSHAKE_QUEUE_FULL，避免 accept loop 为每个连接无限创建线程。
- 保留 peer UID 检查与一次性票据消费；LocalSocket 不承载跨设备流量。
- 代码提交：521de3b159043c1a4ed76a328a16d0bd82d0ffd5
- CI：50047191737，提交时状态 queued；未取得测试结果前不得标记通过。

## 2. v5 规范中需要冻结的歧义

### WIX 固定头 count 偏移冲突
仓库当前解析器按“前 40 字节标题/头字段 + offset 40 的 uint32 count + offset 44 开始偏移表”解析。此前工程口径也一直是 count 位于偏移 40。v5 文本写“第 4 字节起为 uint32 图片数量”，按字面是 offset 4，与现有格式冲突。两者不能同时成立。
- 在取得真实 WIX 样本并核对十六进制头之前，不擅自改动解析器偏移。
- 需要以实际文件头或你确认的 offset 为最终依据。
- 当前实现：offset 40；这是代码事实，不等于已由真实素材抽样验收。

### LocalSocket 名称与 TCP 端口
- Android LocalSocket abstract namespace 使用随机名称，不是端口。
- TCP 才有随机端口；端口号应由 ServerSocket(0) 分配，再通过受保护的本地配置/会话发现信息传递。
- “同机优先，失败退 TCP”只适用于明确配置了可访问的 TCP listener；不应在 LocalSocket 失败时自动开放无鉴权监听。

### UI 入口的范围变更
v5 规定 Compose 三页（客户端设置、M2 服务器设置、服务运行状态）。此前工程指令强调无启动壳、直接进入账号登录。两种产品入口不同。本轮先按 v5 将三页列为框架控制台范围；真正游戏登录仍作为独立客户端流程，不把控制台页误称为登录页。

## 3. 模块状态（代码审查）

| 模块 | 状态 | 说明 |
|---|---|---|
| WIX/WIL Kotlin 解析 | 部分实现 | WIX 小端索引、44 字节固定头、count/offset 表、256 BGRA 调色板、行内 RLE 与边界校验已实现；真实素材抽样/帧图比对未执行，count 偏移冲突仍待按用户最终口径冻结 |
| .zl 分支 | 已禁用 | 只走 WIX + WIL |
| LocalSocket | 部分实现 | 随机 abstract name、UID、一次性票据、有限握手线程、认证连接队列及 PacketSessionRegistry 分发已实现；业务 opcode handler 未接入 |
| TCP | 未实现 | 无随机端口监听、来源校验与 TCP ticket handshake |
| Transport 抽象 | 部分实现 | 当前是 byte-stream transport/connect；尚无统一 send/onRecv/close 消息接口 |
| Packet/LE framing | 部分实现 | 内部 7 字节 PacketFrame 编解码/流解码已实现但 checksum 未验证；另有独立 legacy 6-bit、TDefaultMessage、`#...!` 帧、LegacyStreamSession/Registry、原始 body 保留和分段 TUserEntry/TUserEntryAdd 编解码和已核实登录 body parser，均未接入业务 handler |
| Token bucket | 部分实现 | PacketStreamSession 与 LegacyStreamSession 已按完整入站包/帧挂限流；TCP listener 尚未实现 |
| Service 生命周期 | 部分实现 | 启动/销毁在同一生命周期锁下串行化；LocalSocket accept loop 异常退出自动关闭；onDestroy 先关闭描述符并异步自然收尾，不在主线程 join/等待；业务服务和数据库仍未实现 |
| PathResolver | 已实现 | Mir2PathResolver 统一外部只读 `/sdcard/mir2`、APK assets 兜底和应用私有数据路径；Bitmap 仓库已有成对 WIL/WIX 读取 |
| 配置热更 | 部分实现 | 热区 JSON 优先级 reload、last-good 保留、文件观察、自有 executor 生命周期已实现；统一 app.json、版本广播和资源缓存失效未闭环 |
| Compose 三页 | 未实现 | 当前 MainActivity 仍为原生 View 设置页 |
| Choreographer/IRenderer | 未实现 | 尚无游戏场景渲染后端 |
| SQLite 单写线程 | 部分实现 | core 有界 FIFO SerialDatabaseExecutor；app 已有 SQLiteOpenHelper 的 accounts/characters/character_items schema、账号/角色 repository 和 Mir2DatabaseWriter；database.writerQueueCapacity 已接入 app.json，ServerHostService 创建/关闭 writer；业务 handler、版本迁移与 guild/castle/NPC 等表未实现，schema 兼容性仍待官方 DB 样本验证。 |
| JNI | 未实现 | 当前只有 Kotlin 资源解析；没有 CMake/so 导出实现 |

## 4. 下一步严格顺序
1. 按用户最终确认口径冻结 WIX count 偏移，并用真实 WIX/WIL 样本建立解析回归夹具。
2. 冻结内部 Packet checksum/length 语义；legacy codec 与内部 PacketFrame 必须保持双轨隔离。
3. 实现 TCP listener、远端认证/TLS 和统一 TransportFactory；LocalSocket 已有认证会话分发。
4. 将 app.json 扩展为服务器、客户端、DB、资源、TCP 的单一版本化配置快照；当前 packetSession 与 database.writerQueueCapacity 已接入。
5. 在 SerialDatabaseExecutor 上接入 SQLite schema/迁移/repository 与事务恢复；实现 World Tick 和服务业务线程。
6. ViewModel/SavedState 与 Compose 三页框架 UI。
7. Choreographer/IRenderer、真实素材抽样、场景渲染与 320×200 热区。
8. LoginSrv/SelGate/GameGate 登录选角业务、进地图和移动，再逐模块补齐玩法。
