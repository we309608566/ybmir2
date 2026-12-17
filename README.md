# Mir2 Android 同机共存框架引擎

本仓库构建 Android 单 APK 内共存的 Mir2 客户端与服务端框架。

## 当前代码状态（按已提交实现）

- `:app` Android 应用模块与 `:core` 平台无关 Kotlin 模块。
- Android 前台 Service 宿主及六个逻辑服务生命周期注册。
- LocalSocket 使用随机 abstract socket 名称、同 UID 检查和一次性票据认证。
- 已认证连接进入有界队列；队列满时关闭连接。
- 字节流层、内部 Packet 编解码/流解码、限流和 Packet 会话注册表已有实现及 JVM 单元测试。
- SQLiteOpenHelper 已建立 app-private accounts/characters/character_items schema，并有账号、角色 CRUD/选角事务 repository；Mir2DatabaseWriter 已接入 ServerHostService 生命周期，所有公开操作串行交给有界单写线程。该 schema 参考公开 Go 实现，不代表已验证兼容官方旧 DB；业务 handler 尚未接入。
- 320×200 热区几何已加入有限数值、正尺寸/非零多边形面积校验，热区表采用深拷贝快照；视口拒绝非有限触点。
- 热区配置仓库已管理自有 reload executor 的关闭生命周期；服务销毁不再在主线程等待工作线程。
- 经典 Mir2 legacy 协议已实现独立 6-bit 编解码、12 字节 TDefaultMessage、`#...!` 流式切帧、LegacyStreamSession/Registry，以及分段编码/解码 TUserEntry/TUserEntryAdd、已核实登录 body/raw login 解析及登录流程状态机；raw body 保留以支持两个独立 6-bit 注册段。不能与内部 7 字节 PacketFrame 混用。
- Packet 会话注册表支持容量限制、主动关闭、连接断开清理。
- 服务启动读取 `/sdcard/mir2/app.json` 中的 `packetSession` 配置；缺少配置或参数无效时不会启动 LocalSocket 监听。
- `Mir2PathResolver` 已实现外部 `/sdcard/mir2` 只读、APK `assets/mir2` 成对兜底和应用私有数据路径。
- WIX/WIL 解析与 Bitmap 仓库已有代码：WIX 44 字节固定头、小端 count/offset、WIL 256 BGRA 调色板及行内 RLE；真实十周年素材抽样验收仍未执行。
- 服务端收到数据包目前只记录未接入业务处理器的日志，不代表登录或游戏协议可用。

## 尚未完成

- app.json 全局配置覆盖服务器、客户端、DB、资源、TCP 等所有模块；当前接入 packetSession 五项参数与 database.writerQueueCapacity。
- TCP 局域网服务端、远端安全认证/TLS。
- 原版 Mir2 协议已核实外层 `#...!` 帧、6-bit 编码和部分登录 opcode；各 Gate 的完整握手、所有 opcode/body schema、加密/压缩及目标十周年版本差异仍待核验。
- LoginSrv 账号认证、角色管理、World Tick、地图/移动/战斗、DB 持久化等业务。
- OpenGL ES 场景渲染、真实素材抽样与地图接入、登录/选角界面和游戏内输入。
- 六个逻辑服务当前仍是生命周期骨架，不代表六套业务已实现。
- M0—M8、T1—T12 全量验收及最终 APK 交付。

## 配置

配置字段与类型见 [app.json 运行配置](docs/app-json.md)。所有数值均须由确认的协议/部署参数提供，代码不提供未经核实的默认值。

## 文档

- [架构设计](docs/architecture.md)
- [协议与服务消息草案](docs/protocol.md)
- [经典登录与选角流程核验](docs/legacy-login-flow.md)
- [数据库 schema 与持久化范围](docs/database.md)
- [Opcode 分配表](docs/opcode.csv)
- [里程碑与验收计划](docs/milestones.md)
- [app.json 运行配置](docs/app-json.md)

原版协议、端口、数值与资源格式细节须待参考仓库、抓包和用户资源样本核验后才能冻结。临时 Opcode 与 7 字节包头仅为内部草案，不代表原版 Mir2 协议。
