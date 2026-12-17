# Mir2 Android 同机共存框架引擎

本仓库从零构建 Android 单 APK 内共存的 Mir2 客户端与服务端框架。

## 当前阶段

- [x] 阶段 A：架构设计、模块边界、协议与 Opcode 草案
- [x] 阶段 B / M0 初始骨架：Android 应用、共享 Kotlin 模块、前台 Service 宿主、六个逻辑服务生命周期注册
- [ ] M0 完整验收：LocalSocket 握手、设置/服务管理 UI、资源目录诊断、设备冒烟测试
- [ ] 阶段 C：M1—M8 业务里程碑
- [ ] 阶段 D：全量测试、性能基线与最终 APK

## 当前已实现（按代码）

- `:app` Android 应用模块，minSdk 26 / targetSdk 35。
- `:core` 平台无关 Kotlin 模块。
- 原生 Android 设置页，应用启动时自动请求启动本地服务宿主。
- `ServerHostService` 前台服务及单独 `HandlerThread` 宿主线程。
- `LogicalServiceRegistry`：六个逻辑服务按声明顺序进入 READY，停服时逆序退出；重复启动不会重复注册。
- 两项 JVM 单元测试覆盖服务启动顺序、幂等启动、逆序停止与重新启动。
- GitHub Actions：Debug APK 编译、单元测试和 Android Emulator 冒烟测试。

## 尚未实现

- 六个逻辑服务目前只有生命周期注册，不代表 Gate、登录、World 或 DB 业务已运行。
- LocalSocket/TCP Transport、鉴权握手、PacketCodec、队列与 Tick 尚未实现。
- `/sdcard/mir2` 资源权限/诊断、WIL/WIX/WZL/WZS/PAK/MAP 解析尚未实现。
- OpenGL ES 场景渲染、登录/选角、地图与移动尚未实现。
- 当前没有可交付 APK；必须以 CI 构建成功并完成设备验收为准。

## 文档

- [架构设计](docs/architecture.md)
- [协议与服务消息草案](docs/protocol.md)
- [Opcode 分配表](docs/opcode.csv)
- [里程碑与验收计划](docs/milestones.md)

原版协议、端口、数值与资源格式细节须待参考仓库/抓包/用户资源样本核验后才能冻结。临时 Opcode 仅为工程内部编号，不代表原版协议。
