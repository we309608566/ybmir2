# Mir2 Android 同机共存框架引擎

本仓库构建 Android 单 APK 内共存的 Mir2 客户端与服务端框架。

## 当前代码状态（按已提交实现）

- `:app` Android 应用模块与 `:core` 平台无关 Kotlin 模块。
- Android 前台 Service 宿主及六个逻辑服务生命周期注册。
- LocalSocket 使用随机 abstract socket 名称、同 UID 检查和一次性票据认证。
- 已认证连接进入有界队列；队列满时关闭连接。
- 字节流层、Packet 编解码/流解码、限流和 Packet 会话注册表已有实现及部分 JVM 单元测试。
- Packet 会话注册表支持容量限制、主动关闭、连接断开清理。
- 服务启动读取 `/sdcard/mir2/app.json` 中的 `packetSession` 配置；缺少配置或参数无效时不会启动 LocalSocket 监听。
- 服务端收到数据包目前只记录未接入业务处理器的日志，不代表登录或游戏协议可用。

## 尚未完成

- app.json 全局配置覆盖服务器、客户端、DB、资源、TCP 等所有模块；当前仅接入 packetSession 五项参数。
- TCP 局域网服务端、远端安全认证/TLS。
- 原版 Mir2 协议字段、校验算法、opcode、加密/压缩和 Gate 差异核验。
- LoginSrv 账号认证、角色管理、World Tick、地图/移动/战斗、DB 持久化等业务。
- OpenGL ES 场景渲染、WIL/WIX 素材解析、登录/选角界面和游戏内输入。
- 六个逻辑服务当前仍是生命周期骨架，不代表六套业务已实现。
- M0—M8、T1—T12 全量验收及最终 APK 交付。

## 配置

配置字段与类型见 [app.json 运行配置](docs/app-json.md)。所有数值均须由确认的协议/部署参数提供，代码不提供未经核实的默认值。

## 文档

- [架构设计](docs/architecture.md)
- [协议与服务消息草案](docs/protocol.md)
- [Opcode 分配表](docs/opcode.csv)
- [里程碑与验收计划](docs/milestones.md)
- [app.json 运行配置](docs/app-json.md)

原版协议、端口、数值与资源格式细节须待参考仓库、抓包和用户资源样本核验后才能冻结。临时 Opcode 与 7 字节包头仅为内部草案，不代表原版 Mir2 协议。
