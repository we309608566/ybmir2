# 阶段 0：Delphi 源码映射

## 基线与证据规则

- Android/JVM 新实现仓库：`we309608566/ybmir2`，本次以已清空的 `main` 文件树为起点。
- Delphi 只读参考：`lzxsz/MIR2`，固定核验提交 `98711dad31567d9a7e272956f6c5a2487000848b`。
- HTML5 辅助参考仅限 `we309608566/mir2-client-js`，只用于核对本地服务端集成方式及十周年素材组织/加载方式；不得用其替代 Delphi 协议、业务行为或地图逻辑。
- 本文件中的行号对应上述固定 Delphi 提交；后续若更换提交，必须重新核验行号。
- 本阶段只建立证据映射，不写游戏玩法代码，不复制 Delphi 源文件或游戏素材到新仓库。参考仓库严格限定为上述 Delphi 原版仓库与指定 HTML5 仓库，不引用其他实现仓库。

## 入口工程与模块映射

| Delphi 原版单元/工程 | 新模块目标 | 输入 | 处理职责 | 输出 | Delphi 证据（固定提交路径:行） | 状态 |
|---|---|---|---|---|---|---|
| Client `mir2.dpr` | `android` 启动入口、客户端组合根 | Windows 应用启动 | 创建主窗体、场景窗体、初始化对象并进入消息循环 | 客户端生命周期 | [Client/mir2.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/mir2.dpr) | 已确认入口 uses 清单和启动顺序 |
| Client `ClMain.pas` / `TfrmMain` | `android:client-runtime`、`client/net`、`client/state` | Socket 字节、输入、定时器 | 客户端主控制、发包、拆包、消息分派、登录/选角回调 | 客户端状态事件和命令 | [ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas): 2805-2813（发送封装）、2827-2903（登录/选服/选角发送）、3606 起（消息解析）、5014-5132（登录响应） | 已确认主要入口；需逐消息补齐处理器映射 |
| Client `IntroScn.pas` / `TIntroScene,TLoginScene,TSelectChrScene` | `android:ui` + `client/state` | 登录状态、角色列表 | 登录、注册、选服、选角/创角等场景表现 | UI 操作与状态转换 | [IntroScn.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/IntroScn.pas): 18-19（场景枚举）、52-122（场景类声明） | 已确认场景类型；转换条件待逐函数映射 |
| Client `DrawScrn.pas` | `client/scene` | 当前场景 | 场景切换、统一绘制入口 | 场景帧 | 由 `mir2.dpr` uses 证实依赖；具体调用链待仓库正文确认 | 待仓库正文确认 |
| Client `PlayScn.pas` / `TPlayScene` | `android/render`、`client/scene` | 地图、对象、帧和相机状态 | 地图绘制、对象绘制、场景合成 | SurfaceView 画面 | [PlayScn.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/PlayScn.pas): 145 起（类声明）、537 起（DrawTileMap） | 已确认场景类和地图绘制入口；层序/脏区完整链路待核 |
| Client `MapUnit.pas` / `TMap` | `client/assets/map`、`client/world/collision` | MAP 数据、地图坐标 | 地图块装载、地图窗口更新、门和行走判定 | 地图格、可行走状态 | [MapUnit.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MapUnit.pas): 31-47（TMapHeader/TMapInfo）、248 起（UpdateMapPos）、约 320 起（CanMove，需以当前固定提交的完整行号再核） | 已确认结构与碰撞规则；MAP 文件头/整图读取待核 |
| Client `WIL.pas` / `TWMImages` | `client/assets/wil`、`FrameCache` | WIL/WIX 文件与帧索引 | 初始化、索引加载、按偏移读取图像帧、缓存 | Bitmap/Surface | [WIL.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/WIL.pas): 29-78（类/接口）、137 起（Initialize）、317 起（LoadIndex）、379 起（LoadDxImage）、447 起（LoadBmpImage） | 已确认 WIL/WIX 加载职责；二进制字段需逐读函数核验 |
| Common `Grobal2.pas` | `shared/protocol` | 消息号、记录结构、常量 | 客户端/服务端共享协议定义 | 共享 Kotlin 常量与模型 | [Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas): 114-118（角色命令）、266-274（登录/选角响应）、497-504（TDefaultMessage）、1014-1020（GM 命令）、1035-1043（TMsgHeader） | 已确认核心结构/命令编号；完整消息目录待提取 |
| Common `EDcode.pas` | `shared/protocol` / `WireCodec` | 原始消息与字节流 | 6-bit 编码/解码、消息和字符串封装 | 线上字节 | [EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/EDcode.pas): 17-25（API）、实现约 100 行以后 | 已确认算法入口；编译条件分支和全部边界条件待冻结 |
| LoginGate `LoginGate.dpr` / `Main.pas` | `server/gate-login` | 客户端登录连接 | 会话接入、与 LoginSrv 转发、心跳/断线 | 登录响应 | [LoginGate.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginGate/LoginGate.dpr): 1-25；[Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginGate/Main.pas): 30、73 起（窗体/Socket 事件声明） | 已确认工程入口；转发状态机待逐过程核验 |
| LoginSrv `LoginSrv.dpr` / `LMain.pas` | `server/login` | LoginGate 内部消息、账号凭据 | 账号认证、网关状态/会话管理 | 登录认证结果、选服信息 | [LoginSrv.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginSrv/LoginSrv.dpr): 1-30；[LMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginSrv/LMain.pas): 62 起（TFrmMain）、312 起（GSocketClientRead） | 已确认工程和通信入口；密码验证具体实现待核 |
| SelGate `SelGate.dpr` / `Main.pas` | `server/gate-select` | 选服后客户端连接、角色请求 | 选角会话转发、DBServer 连接和响应 | 角色列表/进入游戏结果 | [SelGate.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/SelGate/SelGate.dpr): 1-20；[Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/SelGate/Main.pas): 30、73 起 | 已确认工程入口；完整选角路由待核 |
| DBServer `DBServer.dpr` / `IDSocCli.pas` / `HumDB.pas` | `server/db` | 账号/角色请求、会话票据 | 角色数据查询/创建/删除/选择、会话检查与存档 | 角色摘要/角色数据/结果消息 | [DBServer.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/DBServer/DBServer.dpr): 1-42；[IDSocCli.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/DBServer/IDSocCli.pas): 125-133（内部消息发送）、137 起（CheckSession） | 已确认工程/会话函数；各命令处理过程待核 |
| RunGate `RunGate.dpr` / `Main.pas` | `server/gate-run` | 客户端游戏帧 | 接入、包边界恢复、序列检查、转发 GM_DATA、流控 | M2Server 游戏消息 | [RunGate.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/RunGate.dpr): 1-22；[Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas): 129-136（处理接口）、约 430 起（ProcessUserPacket，待最终行号核验） | 已确认工程和包处理函数；完整 GM 消息处理待核 |
| M2Server `M2Server.dpr` / `UsrEngn.pas` / `ObjBase.pas` / `RunSock.pas` | `server/game`、`server/world` | RunGate 转发的玩家命令 | 世界 tick、玩家/怪物/NPC、地图、规则裁决和广播 | 世界状态增量、DB 操作 | [M2Server.dpr](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/M2Server/M2Server.dpr): 1-91；[UsrEngn.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/M2Server/UsrEngn.pas): 57-64（处理阶段声明）、3043 起（PrcocessData） | 已确认入口和 tick 责任；ObjBase/Envir/RunSock 深层调用链待逐项核对 |

## 当前阶段确认的关键链路

1. 客户端主程序 `mir2.dpr` 创建 `TfrmMain`、对话框和配置窗体，调用 `InitObj()`，随后进入 `Application.Run`。
2. 客户端 `TfrmMain.SendSocket` 负责把消息包成 `#...!` 并发送；登录、选服、查询角色、创建角色、选择角色的发送方法位于 ClMain。
3. 客户端 `DecodeMessagePacket` 是接收消息的解析/分发入口；登录和选角响应处理方法集中在 ClMain。
4. 角色/登录命令和消息记录由 Common/Grobal2.pas 共享定义；6-bit API 由 Common/EDcode.pas 提供。
5. 服务端不是单个 Delphi 进程：LoginGate、LoginSrv、SelGate、DBServer、RunGate、M2Server 各有独立工程入口。Kotlin 可按固定技术栈整合部署形态，但必须先保留每个原版职责边界和线协议。
6. M2Server 的 `TUserEngine.PrcocessData` 显示世界驱动按 Humans、Monsters、Merchants、NPCs 等阶段处理；精确调度顺序以函数体为准。

## 尚未冻结的项目

- LoginSrv 密码校验、账号持久化和重复登录策略的完整调用链。
- DBServer 各角色命令的请求字段、响应字段、数据库记录布局。
- LoginGate/SelGate/RunGate 与后端服务之间所有内部帧、心跳和超时常量。
- 客户端 DecodeMessagePacket 中每个 SM 消息 ID 到 handler 的完整映射。
- WIL/WIX 所有版本分支、索引字段、图像头和透明像素解码的逐字节 Kotlin 兼容。
- MAP 文件头、列/行顺序、区域/动画/门字段与加载器完整读取链。
- 资源文件在用户本地 `mir2/` 中的实际清单、大小和哈希。

以上项目在证据补齐前均不得在 Kotlin 代码中按猜测实现。


## 参考仓库范围（按项目负责人确认）

后续只允许使用以下两个源码参考仓库，不再引入其他游戏仓库：

1. **Delphi 原版源码：** `lzxsz/MIR2`，固定 commit `98711dad31567d9a7e272956f6c5a2487000848b`。用于确认原版协议、客户端流程、游戏逻辑、地图/资源格式和服务端行为；遇到代码证据冲突时以该固定版本为准。
2. **HTML5 项目：** `we309608566/mir2-client-js`（Egret/JavaScript）。只研究两项：本地化/离线运行时的服务端集成思路，以及该项目所锁定的十周年客户端素材与资源组织/加载方式。不得把它的游戏逻辑或协议替代 Delphi 原版。

### HTML5 仓库当前可见证据（GitHub master 快照）

- 仓库 README 将项目描述为 H5(JavaScript)+Java 的传奇 MMORPG；客户端为 Egret(JavaScript)，服务端标注为独立的 `umsp` Java 项目，并链接到 Gitee。README 另列出“离线体验”入口 WebAppLauncher。
- 当前 GitHub 仓库目录树主要包含 `Basic` 客户端工程、`res` 资源目录及其 Egret 配置；当前可见快照未包含 Java 服务端源码。故不能仅凭此 GitHub 镜像宣称服务端已经嵌入客户端进程。后续只把它作为本地/离线集成方案的参考入口，需进一步核对其 README 指向的服务端项目与离线启动器实现。
- 当前 GitHub 树可见 `Basic/resource/mir2/ui/ChrSel/` 下角色选择界面资源，使用 Egret 的 `.png` 纹理和 `.json` 动画/图集描述文件。它提供的是已整理的图像/动画资源组织实例；不能据此推断 Delphi 原版 WIL/WIX 的二进制索引结构，也不能把这些 PNG/JSON 当成原版资源格式。
- 该 GitHub 树中已检索到 278 个常见图片/JSON/MAP 等资源文件路径；该统计只针对当前公开树中的匹配扩展名，不等同于十周年原始客户端完整资源清单，也不等同于用户本地 `mir2/` 文件清单。

**严格边界：** HTML5 仓库只供“本地服务端集成思路”和“十周年素材组织/加载”两项参考。最终资源格式仍需由 Delphi 源码与用户指定的十周年客户端实际文件交叉验证；本阶段没有扫描用户设备上的 `mir2/` 目录。


## 游戏服认证与地图初始化补充映射

| Delphi 原版单元/函数 | 新模块目标 | 已核实职责 | 证据（固定提交路径:行） | 状态 |
|---|---|---|---|---|
| Client `ClMain.pas` / `SendRunLogin` | `shared-protocol` + `client/net` | 选角成功连接运行服后，发送编码文本 `**账号/角色名/Certification/客户端版本/RUNLOGINCODE`；这是独立认证文本，不是普通 `TDefaultMessage` 业务包 | [ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas): 2907-2924 | 源码已核实 |
| M2Server `RunSock.pas` / `DoClientCertification` | `server/session` + `server/gate-run` | 解码认证文本、校验账号/角色/SessionID/客户端版本/标志，通过 DB 会话准入检查后将角色交给 FrontEngine 加载 | [RunSock.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/M2Server/RunSock.pas): 396-480 | 源码已核实 |
| M2Server `RunSock.pas` / `ExecGateMsg` | `server/gate-run` → `server/game` | GM_OPEN/GM_CLOSE/GM_DATA/流控控制分派；认证前 GM_DATA 走认证，认证后将 DefaultMessage 与附加体交给 UserEngine | [RunSock.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/M2Server/RunSock.pas): 788-882 | 源码已核实 |
| Client `ClMain.pas` / `DecodeMessagePacket` | `client/net` + `client/state` | SM_NEWMAP 解码地图名并转发地图坐标/暗度；SM_LOGON 解码 TMessageBodyWL、通知场景建立自身角色并切入游戏场景、请求背包 | [ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas): 3835-3870 | 源码已核实 |
| Client `PlayScn.pas` / `TPlayScene.SendMsg` | `client/scene` + `client/world` | SM_NEWMAP/SM_CHANGEMAP 调用 Map.LoadMap；SM_LOGON 创建/定位自身 Actor | [PlayScn.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/PlayScn.pas): 2260-2310 | 源码已核实 |
| Client `MapUnit.pas` / `LoadMapArr` | `client/assets/map` | MAP 头后按 X 列读取，每列长度为 TMapInfo 大小乘地图高度；围绕玩家坐标加载局部窗口 | [MapUnit.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MapUnit.pas): 31-47、139-187、约 278 起（LoadMap/CanMove，需按完整源码行号复核） | 源码已核实；真实 MAP 样本验证待完成 |

**参考仓库纪律修正：**此前文件中曾残留 `pyq0109/mirgo` 的辅助索引说明。该仓库不属于当前允许的两个参考仓库，已从本文件的参考依据中移除；后续研究不再使用。

## WIL/WIX 原版读取器职责映射（新增）

| Delphi 单元/函数 | 新模块目标 | 已核实职责 | 证据（固定 commit 行号） | 状态 |
|---|---|---|---|---|
| Client `wmUtil.pas` / `TWMImageHeader`、`TWMImageInfo`、`TWMIndexHeader` | `client-assets-wil` | 定义 WIL 主头、帧头和 WIX 索引头；普通 Delphi record，含 ShortString 与 Win32 指针字段 | [wmUtil.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/wmUtil.pas): 8-43 | 源码已核实；结构尺寸按 Win32 Delphi 对齐推导，样本待验 |
| Client `WIL.pas` / `TWMImages.Initialize` | `client-assets-wil` | 打开 WIL，读图像头；VerFlag=0 回退 4 bytes 进入旧版头长分支；派生同名 WIX 路径，加载调色板和索引/全量数据 | [WIL.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/WIL.pas): 137-201 | 源码已核实 |
| Client `WIL.pas` / `LoadPalette`、`LoadIndex` | `client-assets-wil` | 按版本读取 256×TRgbQuad 调色板；WIX 头后按 IndexCount 读取 4-byte 文件偏移表，运行时代码未使用声明的 Size 字段 | [WIL.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/WIL.pas): 280-346 | 源码已核实 |
| Client `WIL.pas` / `LoadDxImage`、`LoadBmpImage` | `client-assets-wil` | 按 WIX 偏移 Seek WIL；读取帧宽高/绘制偏移；解码 8-bit 调色板像素；缓存 Surface/Bitmap；透明色键 0 | [WIL.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/WIL.pas): 379-470、546-665 | 源码已核实；两条像素 stride 分支待样本验证 |
| Client `ClMain.pas` / `LoadWMImagesLib`、`InitWMImagesLib` | `client-assets-catalog` | 先注册/配置图像库，再在 DXDraw 初始化阶段赋 DDraw 并调用各库 Initialize；图像库实例生命周期由客户端主窗体管理 | [ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas): 484-488、850-980 | 源码已核实 |

**资源格式口径更新：**指定 Delphi commit 的实际 WIL.pas 读取器明确打开 `.WIL` 并派生同名 `.WIX`。因此当前 ybmir2 资源格式实现口径固定为 WIL/WIX；不得引入 WZL/WZX 或格式 auto 探测。十周年本地样本是否完全符合该读取器的版本分支、索引数量与像素步长，仍须实际扫描验证。

## 资源库注册、固定文件与动态分库职责映射（新增）

| Delphi 单元/函数 | 新模块目标 | 职责 | 源码证据 | 状态 |
|---|---|---|---|---|
| `Share.pas` 文件常量 | `client-assets-catalog` | 固定 UI、地图、角色、人物、物品、武器、NPC、魔法等 WIL 路径；主 UI 路径受 `CUSTOMLIBFILE` 条件编译控制 | [Share.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/Share.pas): 30-72 | 源码已核实；实际构建宏与本地文件待核 |
| `MShare.pas` / `LoadWMImagesLib` | `client-assets-catalog` | 预创建固定图像库对象，清零动态地图对象/怪物库数组 | [MShare.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MShare.pas): 559-588 | 源码已核实 |
| `MShare.pas` / `InitWMImagesLib` | `client-assets-catalog` | DirectDraw 创建后设置图像库路径和 `ltUseCache` 并初始化固定库 | [MShare.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MShare.pas): 590-714 | 源码已核实 |
| `MShare.pas` / `GetObjsEx`、`GetMonImg` | `client-assets-catalog` | 地图对象/怪物资源库首次访问时按编号选择 WIL 文件，创建缓存实例 | [MShare.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MShare.pas): 795-860 | 源码已核实 |
| `ClMain.pas` / `GetNpcImg`、`GetWStateImg`、`GetWWeaponImg`、`GetWHumImg` | `client-assets-catalog` | NPC/状态物品/武器/人物外观按 Appr 或文件编号建立独立缓存库 | [ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas): 6153-6310 | 源码已核实 |

**实现约束补充：**资源清单应建模为“固定文件映射 + 动态文件模板 + 实际扫描发现的实例”，不允许用宽泛目录扫描结果替代源码中的资源编号映射；所有动态路径必须经 `mir2/` 根目录白名单校验。

