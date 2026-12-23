# 第一阶段：十周年原版资源登录客户端

## 用户验收目标

在 Android 真机安装一个 APK；首次启动强制横屏并引导用户授予访问共享存储的权限；从 `/storage/emulated/0/mir2/` 直接读取用户已放置的十周年资源；使用原版资源与原版登录流程，完成进入游戏世界之前的界面和交互，供用户真机测试。

不把资源打包进 APK，不生成替代美术，不使用桌面截图模拟界面。

## 固定资源目录

| 类型 | 唯一搜索目录 |
|---|---|
| UI、人物、怪物、技能等 | `/storage/emulated/0/mir2/data/` |
| 地图 | `/storage/emulated/0/mir2/map/` |
| 音效 | `/storage/emulated/0/mir2/wav/` |
| 服务端配置和资源 | `/storage/emulated/0/mir2/server/` |

任何资源缺失必须报告其所属目录和相对路径；禁止跨目录兜底搜索。

## 原版流程范围

以固定 Delphi 源码 `lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848` 为行为依据：

- `GameOfMir/MirClient/IntroScn.pas`：引导/登录场景、登录状态、注册、修改密码、角色选择场景。
- `GameOfMir/MirClient/ClMain.pas`：客户端启动、资源和场景初始化、消息收发。
- `GameOfMir/MirClient/DWinCtl.pas`：原版控件、图片帧、控件树、输入与命中机制。
- `GameOfMir/MirClient/FState.pas`：登录、服务器选择、角色选择等窗口及控件定义。
- `docs/PHASE1_PROTOCOL_EVIDENCE.md`：已审计的登录、选服、查角、选角消息证据。

协议行为顺序必须以 Delphi 证据为准。若当前本地 Go 服务端使用单端口协议与原版网关分段流程不一致，必须明确适配映射，不能伪造服务端响应或把测试 UI 冒充联网登录。

## 控件坐标红线

每个控件独立保留：
- `frameRef`：原版资源文件与帧索引。
- `controlBaseAnchor`：Delphi 控件基准锚点。
- `spriteOrigin`：WIL 帧内贴图偏移。
- `hotRect`：独立点击热区。

`spriteOrigin` 只影响绘制；`hotRect` 只影响命中。热区、帧尺寸和锚点必须由 Delphi 源码、实际 INI/DFM 配置及目标设备上的真实资源核对。未知值标记待核验，不得从别的版本猜测。

## Android 要求

- Activity 固定横屏。
- 声明 `MANAGE_EXTERNAL_STORAGE`，并通过 Android 系统设置页面申请“管理所有文件”权限。
- 返回应用后检查权限是否实际授予。
- 检查根目录以及 data/map/wav/server 四个目录。
- 权限或资源不满足时显示可诊断错误，不得静默退回 APK 内假素材。
- Ebitengine 的 Android View 在本地 Go 服务端成功启动后才挂载。
- Android 工程目录只在构建时生成；仓库不提交 `android/`。

## 当前已写入内容

- `internal/resources/layout.go`：四个资源子目录严格校验，不跨目录搜索。
- `internal/resources/layout_test.go`：目录缺失和目录类型错误测试。
- `platform/android/AndroidManifest.xml`：横屏、网络和管理所有文件权限声明。
- `platform/android/src/main/kotlin/com/ybmir2/MainActivity.kt`：申请权限并检查真实资源目录。

## 尚未完成（不能宣称第一阶段通过）

- Android Host 尚未接入生成的 Ebitengine `EbitenView`。
- MarfaGo 服务端尚未拆成可嵌入同一 Go 进程的服务包，不能启动本地登录服务器。
- MarfaGo WIL/WIX 解析器只覆盖其已实现的格式分支；目标十周年资源（尤其用户此前报告的 `WILI` 头变体）尚未在用户设备实测。
- 原版登录背景、登录面板、按钮和输入框尚未按目标资源逐帧加载并绘制。
- Delphi 控件四字段模型尚未接入 Android 触摸命中。
- 登录/选服/角色选择网络闭环尚未联调。
- APK 尚未构建、签名、发布；没有真机验收结果。

## 发布门槛

只有当 Android APK 能在目标设备上启动、授权、读取目标资源，显示真实原版登录画面，触摸热区正确，且进入角色选择前的流程符合 Delphi 证据，才发布第一阶段测试 APK。若协议或资源解析阻塞，必须报告具体文件/格式/消息证据，不得发布只有占位画面的 APK 作为阶段成果。
