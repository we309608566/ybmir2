# 第一阶段：十周年原版资源登录客户端

## 用户验收目标

在 Android 真机安装 APK；首次启动强制横屏并申请共享存储访问权限；从 `/storage/emulated/0/mir2/` 读取用户放置的十周年资源；按固定 Delphi 源码还原进入游戏世界之前的界面和交互。

不把客户端美术资源打包进 APK，不生成替代美术，不使用桌面截图模拟界面。

## 固定资源目录

| 类型 | 唯一搜索目录 |
|---|---|
| UI、人物、怪物、技能等 | `/storage/emulated/0/mir2/data/` |
| 地图 | `/storage/emulated/0/mir2/map/` |
| 音效 | `/storage/emulated/0/mir2/wav/` |
| 服务端配置和资源 | `/storage/emulated/0/mir2/server/` |

任何资源缺失必须报告其所属目录和相对路径；禁止跨目录兜底搜索。服务端目录是否由 MarfaGo 运行时直接读取，必须单独核对，不能把 APK 内置配置描述成已读取用户的 `server/`。

## 原版流程范围

以固定 Delphi 源码 `lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848` 为行为依据：

- `GameOfMir/MirClient/IntroScn.pas`：引导/登录场景、登录状态、注册、修改密码、角色选择场景。
- `GameOfMir/MirClient/ClMain.pas`：客户端启动、资源和场景初始化、消息收发。
- `GameOfMir/MirClient/DWinCtl.pas`：原版控件、图片帧、控件树、输入与命中机制。
- `GameOfMir/MirClient/FState.pas`：登录、选服、角色选择等窗口及控件定义。
- `docs/PHASE1_PROTOCOL_EVIDENCE.md`：登录、选服、查角、选角及网关切换的协议证据。

协议行为顺序必须以 Delphi 证据为准。若当前本地 Go 服务端采用单端口/单连接适配原版分段网关流程，必须明确记录适配映射；不能伪造服务端响应或把本地测试流程冒充原版多网关协议。

## 控件坐标红线

每个控件独立保留：
- `frameRef`：原版资源文件与帧索引。
- `controlBaseAnchor`：Delphi 控件基准锚点。
- `spriteOrigin`：WIL 帧内贴图偏移。
- `hotRect`：独立点击热区。

`spriteOrigin` 只影响绘制；`hotRect` 只影响命中。热区、帧尺寸和锚点必须由 Delphi 源码、实际 INI/DFM 配置及目标设备上的真实资源核对。未知值标记待核验，不得从别的版本猜测。

## 已实现并由仓库/CI确认

- Android Activity 固定横屏；声明并申请管理所有文件权限，检查共享存储资源目录。
- MarfaGo 服务端已抽取为可嵌入同一 Go 进程的运行时；Android 启动本地服务端后连接 loopback TCP 客户端。
- Ebitengine Android View 在本地服务端、客户端连接和登录素材加载成功后挂载。
- 从用户资源目录加载 Delphi 登录场景资源；登录、服务器选择、角色选择、角色创建和源定义消息对话框已有渲染与触摸处理代码。
- 已构建并发布 Debug 签名设备测试 APK：Release `ybmir2-native-android-a08d032`，包名 `com.ybmir2`，资产 `app-debug.apk`。
- 对应 Android CI 全流程成功：AAR 生成、四 ABI 校验、Gradle APK 构建、APK 包名/签名验证、工件上传和 Release 发布均通过；Go 核心测试通过。
- APK 下载地址：`https://github.com/we309608566/ybmir2/releases/download/ybmir2-native-android-a08d032/app-debug.apk`。

以上是源码和 CI 证据，不代表已经在目标手机真机验收。

## 当前明确未完成 / 阻塞项

1. **真机验收未完成**：尚未取得目标手机上的启动、权限、资源解析、横屏、IME 对齐、触摸热区及登录流程结果。不能把 CI 构建成功等同于真机通过。
2. **目标 WIL 变体待核验**：尤其用户报告的 `WILI` 头 `0x494C4957`，需要用目标设备上的实际十周年资源验证解码结果和帧尺寸；不能仅凭普通 WIL/WIX 分支推断兼容。
3. **服务端资源目录存在实现差异**：当前 `internal/marfago/local_server.go` 的 Android 工厂从 APK 私有目录读取转换后的 `server.jsonc`，地图从用户 `Map/` 或 `map/` 读取，并明确不使用用户 `server/`。这与固定目录表中“server 存放服务端资源文件”的目标尚未对齐；在完成资源清单和配置来源核验前，不得宣称已接入用户的 `server/`。
4. **协议不是原版多网关闭环**：当前 Android 客户端与嵌入式 MarfaGo 使用项目内适配流程；Delphi 原版依次经过 LoginGate、SelGate 和 RunGate。固定源码审计中，`CM_SELCHR` 的服务端处理及 `SM_STARTPLAY` 的构造路径仍有证据缺口。不得宣称已完成 Delphi 原版网关协议兼容。
5. **世界场景验收未完成**：角色进入世界后的地图、人物、怪物、技能、音效和操作体验仍需逐项核验；当前 APK 的发布不等于游戏完整可玩。
6. **签名类型**：当前 Release 是 Debug 签名设备测试 APK，不是正式发行签名包。

## 下一步顺序

1. 用户在真实 Android 设备安装当前 APK，提供启动结果及资源诊断信息；先解决能否稳定启动和加载真实素材。
2. 对照目标设备实际 `data/`、`map/`、`wav/`、`server/` 资源清单，确定服务端配置应从何处读取并修正当前目录差异。
3. 继续固定 Delphi 源码审计，补齐 `CM_SELCHR` / `SM_STARTPLAY` 的服务端处理证据，再决定适配层，不猜协议。
4. 按证据补齐原版控件锚点、热区和资源变体验证，再推进进入世界后的场景。

## 发布门槛

当前 APK 是供真机验证的 Debug 测试构建。第一阶段只有在目标设备能启动、授权、读取目标资源、显示真实原版登录画面、触摸热区正确，且登录/选服/角色选择的协议边界符合已核实证据后，才可标记验收通过。若协议或资源解析阻塞，必须报告具体文件、格式或消息证据，不得把占位画面或本地适配流程冒充原版完成。
