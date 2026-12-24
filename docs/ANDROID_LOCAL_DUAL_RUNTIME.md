# Android 本地双端一体迁移基线

## 目标

单个 Android APK 内同时运行 Go 游戏服务端与 Go + Ebitengine 游戏客户端。服务端在本机启动，客户端通过 loopback TCP 连接；不把远程服务端作为运行前提。

## 当前实现

- `internal/dualruntime`：定义服务端先启动、客户端后启动、客户端退出后关闭服务端的生命周期协调器。
- `Server.Start` 必须在监听器和必要持久化存储准备就绪后返回。
- `Server.Shutdown` 接收独立的限时 context，避免客户端退出后父 context 已取消而导致无法清理。
- `Client.Run` 承载 Ebitengine 主循环。
- 生命周期单元测试覆盖启动顺序、服务端启动失败和客户端退出清理。

## 目标目录边界

- `cmd/androidapp`：Android Go 入口/绑定层，后续由 Ebitengine mobile bind 生成 AAR。
- `internal/dualruntime`：客户端与本地服务端生命周期协调。
- `internal/client`：Ebitengine 游戏客户端。
- `internal/server`：可嵌入同一进程的 Go 服务端业务与监听器。
- `internal/shared`：经 Delphi 源码核验的共享协议和数据模型。
- `android/`：仅构建时生成的 Android 工程，不提交到仓库。
- 资源根目录：`/storage/emulated/0/mir2/`，按既定规则使用 `data/`、`map/`、`wav/`、`server/`。

## MarfaGo 来源与迁移策略

参考来源：<https://github.com/guozi9999/marfa-go>，当前审计基准为 master tree `914b569f3e43cbc902b4e6676d86526ad04d93c4`。该仓库声明 MIT License，迁移时保留原版权与许可声明，并在实际复制/改写代码前逐文件记录来源。

- 优先迁移与平台无关的地图、资源解析、协议和服务端业务逻辑。
- OpenGL/GLFW、桌面窗口、鼠标和平台 IME 不直接移入 Android 客户端；按 Ebitengine 与 Android 宿主能力重写。
- 不将 MarfaGo 的 `#...!` / 6-bit 协议视为 Delphi 原版协议的最终依据。协议以仓库中的固定 Delphi commit 证据为准；不确定字段标记待核验。
- 服务端不得依赖 Ebitengine。客户端和服务端只共享经过核验的公共模块。
- 不包含或分发第三方游戏资源、地图、美术文件或服务端配置；运行时从用户合法准备的资源目录读取。

## 当前阻塞与未验收项

1. MarfaGo 服务端目前位于 `cmd/server` 的 `package main`，需要拆分成可导入的服务包，才能在同一 Go 进程内启动；直接执行子进程不是本架构的目标。
2. MarfaGo 使用 Go 1.26、CGO 和 SQLite 驱动；需验证 Android NDK/交叉编译及 SQLite 在目标 ABI 的构建。
3. MarfaGo 客户端目前依赖 GLFW/OpenGL；需要迁移到 Ebitengine，不能直接复用桌面入口。
4. Android AAR 绑定、Kotlin 宿主、横屏、资源权限、后台/前台生命周期和真机启动尚未验证。
5. 当前只完成生命周期协调器骨架，不代表服务端、客户端或 APK 已移植完成。
