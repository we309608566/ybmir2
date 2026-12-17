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
| WIX/WIL Kotlin 解析 | 部分实现 | 显式小端、44 字节头、256 BGRA、行内 RLE 与边界校验已有；真实素材抽样未执行；WIX count 偏移需核对 |
| .zl 分支 | 已禁用 | 只走 WIX + WIL |
| LocalSocket | 部分实现 | 随机 abstract name、UID、一次性票据、有限握手线程；还没有 Packet/opcode dispatcher |
| TCP | 未实现 | 无随机端口监听、来源校验与 TCP ticket handshake |
| Transport 抽象 | 部分实现 | 当前是 byte-stream transport/connect；尚无统一 send/onRecv/close 消息接口 |
| Packet/LE framing | 未实现 | 需要长度前缀、校验和、opcode 与 origin；协议字段不可凭空声称原版兼容 |
| Token bucket | 部分实现 | 核心限流器存在；尚未挂到 LocalSocket/TCP ingress |
| Service 生命周期 | 部分实现 | HandlerThread 和清理等待已加；持久化事务回滚、数据库尚未实现 |
| PathResolver | 未实现 | 资源代码仍有硬编码路径 |
| 配置热更 | 部分实现 | 热区 JSON reload 有骨架；统一 app.json、版本广播和缓存失效未闭环 |
| Compose 三页 | 未实现 | 当前 MainActivity 仍为原生 View 设置页 |
| Choreographer/IRenderer | 未实现 | 尚无游戏场景渲染后端 |
| SQLite 单写线程 | 部分实现 | core 已有有界 FIFO SerialDatabaseExecutor（单 worker、队列满拒绝、异常隔离、优雅 drain）；SQLiteOpenHelper/schema/迁移和业务 repository 尚未接入。 |
| JNI | 未实现 | 当前只有 Kotlin 资源解析；没有 CMake/so 导出实现 |

## 4. 下一步严格顺序
1. 冻结 WIX count offset，并用真实 WIX/WIL 样本建立解析回归夹具。
2. 实现统一 Packet codec（LE 长度、opcode、origin、checksum；校验算法必须先冻结）。
3. 完成 Transport 接口及 LocalSocket/TCP 双实现；限流与来源校验在 ingress 生效。
4. PathResolver + 私有数据目录 + 单一 app.json 配置快照。
5. Service/World tick、数据库单写线程、事务恢复。
6. ViewModel/SavedState 与 Compose 三页框架 UI。
7. Choreographer/IRenderer、素材异步解码、320×200 热区。
8. 登录、场景、移动，再逐模块补业务。
