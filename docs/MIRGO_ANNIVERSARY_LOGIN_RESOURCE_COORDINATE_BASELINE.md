# MirGo 十周年登录流程、资源加载与坐标体系对照基线

> 本文是任务门禁 1 的源码研读记录。只对照 MirGo 与十周年 Delphi 原版，不引入其他服务端项目。协议字段/包结构在此文不作猜测，后续必须逐项从 Delphi 源码核实。
>
> 固定参考：
> - MirGo：`pyq0109/mirgo`，commit `8443cfb14520d1a66b22393644a290c6ef7a3a7e`
> - 十周年 Delphi：`lzxsz/MIR2`，commit `98711dad31567d9a7e272956f6c5a2487000848`，客户端源码根目录 `GameOfMir/Client/`

## 1. 结论摘要

MirGo 值得复用的核心不是“照抄某几个像素坐标”，而是四个组织原则：

1. **资源先加载成带真实帧元数据的资源对象**：控件绑定 WIL 文件与帧索引；`SetImgIndex` 从帧元数据设置宽高；资源解码和 GPU 纹理分层缓存。
2. **控件树逐级传递父坐标空间**：控件的 Left/Top 是相对 Parent；绘制时累加父链；鼠标输入先反算到控件父空间，再做 InRange；弹窗作为窗口节点参与同一棵树与层级排序。
3. **登录场景是状态机，不是静态石板**：登录、注册、改密、服务器选择等模式；Intro/开门动画单独推进；网络回调驱动状态变化。
4. **原版行为与实现细节必须分开**：MirGo 的 UI/资源/坐标可作移植参考；网络帧、协议消息和字段不得从 MirGo 推断为 Delphi 原版协议。

当前 ybmir2 的修复必须先建立 800×600 原版逻辑基准与对话框客户区，再建立安全区/渲染视口映射；不能以屏幕像素直接写控件位置，也不能用按钮逐项偏移补偿根坐标错误。

## 2. MirGo 登录场景与动画时序

来源：`cmd/client/scenelogin.go`

| 逻辑 | MirGo 源码行为 | Dart 适配 |
|---|---|---|
| 场景初始化 | `LoginScene.Open()` 播放 Intro BGM、创建 UIManager、构建控件树、调用 Validate、设置登录模式和输入焦点 | 可直接移植生命周期/状态机组织；音频由 Dart 音频服务适配 |
| 背景 | `drawBackground` 使用角色选择资源索引 22，按实际帧宽高绘制；逻辑画布为 800×600 | 适配成资源引用 + 基准画布坐标；禁止用屏幕尺寸替代逻辑尺寸 |
| 石门 | `drawDoor` 使用 ChrSel 索引 23 + frame，绘制原点为 (152,96) | 可移植动画帧状态与绘制原点；帧尺寸必须从实际资源读 |
| 动画 | 10 帧、每帧 300ms；完成后淡出，再触发完成回调 | 可移植时间状态机；Dart tick 显式 dt，避免同步阻塞 |
| 登录面板 | Prguse[60]，MirGo 记录帧尺寸 296×254；相对 800×600 居中 | 逻辑居中公式可复用；尺寸必须在目标资源上重新核验 |
| 注册面板 | Prguse[63]，控件作为面板子节点，输入框/按钮偏移换算到面板局部空间 | 可移植父子空间组织；字段数据与约束必须回核 Delphi |
| 改密面板 | Prguse[50]，同样以窗口节点和子控件组织 | 可移植窗口组织与焦点恢复 |
| 选服面板 | Prguse[256]，窗口居中，服务器按钮为子控件 | 可移植动态条目/状态显示与窗口层级；数据来源按 Delphi 原版通信链核验 |
| 模态消息 | 统一 ShowModal/CloseModal，窗口加入模态管理，关闭后恢复当前模式焦点 | 可移植模态层级、焦点保存恢复 |

### 动画时序注意

MirGo 的 `Open()` 初始化时把 `doorOpening` 设为 false；开门动画由 `OpenLoginDoor()` 显式启动，而不是进入场景就无条件自动播放。动画更新在 `Update()` 中按 300ms 步进 10 帧，最后调用全局淡出，完成后才调用 `doorCompleteFunc`。因此 ybmir2 应实现明确的 Intro 状态：资源准备 → Logo/Intro → 开门 → 淡出 → 登录面板；测试默认打开，配置可关闭。不能把“MirGo Open()”误解成自动开门。

## 3. 控件树、对话框客户区与坐标体系

来源：`cmd/client/uicontrol.go`、`cmd/client/scenelogin.go`

### 3.1 MirGo 的父子空间规则

- UI 根节点是全屏 Background。
- 每个子控件的 Left/Top 都在父控件坐标空间。
- `AbsX/AbsY` 通过累加父链得到绝对逻辑画布位置。
- `ParentSpaceX/ParentSpaceY` 把绝对输入坐标减去父链原点，转换回控件父空间。
- `InRange(x,y)` 接收父空间坐标，先判断 `[Left, Left+Width) × [Top, Top+Height)` 矩形，再执行可选真实区域判定。
- 鼠标事件递归传递时逐层减去 Left/Top；按钮按下记录状态，抬起时仍命中才触发 Click。
- 浮动窗口置顶通过调整父节点 Children 顺序完成；最后绘制的节点优先命中。

### 3.2 登录对话框局部坐标

MirGo 将登录面板创建为 Root 的窗口子节点，按逻辑画布居中；输入框和四个按钮再作为登录面板子节点，坐标是相对于登录面板左上角的局部偏移。注册/改密面板也各自是窗口节点，子控件坐标在创建时由画布坐标减去窗口 Left/Top 转成面板局部坐标。

这意味着 ybmir2 应明确三个不同空间，不能混用：

1. **DialogClientSpace**：登录对话框/弹窗自身客户区；`controlBaseAnchor`、输入框布局和按钮锚点以这里为基准。
2. **LogicalCanvasSpace**：十周年原版逻辑画布（基线 800×600）；对话框整体居中/弹出位置在此空间定义。
3. **RenderViewportSpace**：Android 横屏可用视口；处理屏幕比例、letterbox、系统安全区和状态栏/导航栏后，才映射到实际屏幕。

建议映射链：

`DialogClient → LogicalCanvas → SafeAreaViewport → RenderPixels`

输入反向链必须严格逆序：

`TouchPixels → SafeAreaViewport⁻¹ → LogicalCanvas⁻¹ → DialogClient⁻¹`

安全区只参与 Viewport 映射，不得改变 DialogClient 内部控件坐标。绘制和触摸必须复用同一个变换对象及其逆变换。

### 3.3 命中边界的适配约束

MirGo 的 `TDControl.InRange` 移植包含矩形边界、`OnInRealArea` 覆写和图像 alpha 检查；但本项目当前用户明确要求后续固化独立 `hotRect`、删除 Alpha 像素 fallback 与 `rectFor` 耦合。因此：

- 从 MirGo 吸收“父空间输入、父链坐标换算、按下捕获、抬起仍命中才点击”的结构。
- 不照搬 alpha fallback；ybmir2 的最终命中只读取已核验并固化的 `LoginControlRef.hotRect`。
- hotRect 必须先从 Delphi 控件定义和目标十周年资源帧证据核对，不能由截图目测或 MirGo 自己的近似值直接定案。
- 图片绘制原点 `controlBaseAnchor + spriteOrigin` 与命中矩形分别存储；二者共用同一 DialogClient→Canvas→Viewport 变换。

## 4. WIL/WIX 资源加载与缓存

来源：`internal/wil/wil.go`、`internal/engine/resourcemanager.go`

### 4.1 MirGo 的资源流程

1. `wil.Load(wilPath)` 打开 WIL 文件并读取头部、调色板、版本信息。
2. 根据 WIL 文件基名在同目录解析配对 WIX 文件，读取索引偏移表。
3. `GetImage(index)` 按偏移定位帧，读取帧头与图像数据，返回 Width、Height、HotX、HotY 等元数据；像素解码按需发生。
4. 解码后的 RGBA 图像由 WIL 层缓存，具备全局像素字节预算与 LRU 管理。
5. ResourceManager 将 RGBA 上传为 GPU texture，使用独立纹理 LRU（当前上限 8192 项）；场景只引用资源对象和帧索引。
6. 场景/资源管理器关闭时释放 GPU texture、关闭 WIL 文件并清理辅助 WIL 缓存。

MirGo 的资源管理器会加载 Prguse、Prguse2、Prguse3、ChrSel 等 UI/角色选择素材；登录场景使用 Prguse 与 ChrSel。其 WIL 解码和 GPU texture 缓存是两个不同层级，Dart 端也应分开管理 CPU 图片缓存与 GPU 图片缓存。

### 4.2 可移植与必须重写

| 机制 | 处理 |
|---|---|
| WIL/WIX 配对加载与索引偏移表 | 可移植总体流程；Dart 解码实现需按 Delphi 目标格式逐字段验证 |
| 先读取帧元数据，再按需解码像素 | 可直接移植 |
| Width/Height/HotX/HotY 随帧元数据保存 | 可直接移植；是否使用 HotX/HotY 由原版绘制路径核实 |
| 解码图像 LRU + 字节预算 | 可移植算法；预算参数按 Android 内存重新配置 |
| GPU texture LRU 与 CPU 解码缓存分离 | 可移植架构；Flutter/Android 渲染 API 需要重写 |
| 文件句柄生命周期、资源释放、诊断日志 | 可移植生命周期思想；Dart IO 与异步加载重写 |
| 大量素材全量同步解码 | 不采用；登录组先预加载，其余按需解码，禁止阻塞游戏 tick |

### 4.3 格式分支与安全约束

MirGo 的 WIL 解析不能作为十周年未知资源变体的万能识别器。目标资源必须按实际头部/版本/索引格式分支识别。经典 Delphi WIL/WIX、十周年 #ILIB/#INDX 以及尚未确认的 WILI 变体必须分开；未知格式输出诊断并停止，不允许猜测后继续解析。资源按既定目录分区读取：UI/人物/怪物等在 data，地图在 map，音频在 wav，服务端资源在 server；禁止跨目录兜底搜索。

## 5. Delphi 十周年原版核对入口

固定源码：`lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848`

| 文件 | 后续需要核对的内容 |
|---|---|
| `GameOfMir/Client/IntroScn.pas` | `TLoginState`、登录/注册/改密/关闭状态切换、开门动画、登录/注册/改密按钮事件、提示框和选服状态 |
| `GameOfMir/Client/ClMain.pas` | 客户端消息收发、登录成功/失败处理、选服列表、角色列表、连接和缓冲处理 |
| `GameOfMir/Client/WIL.pas` | TWMImages 初始化、WIL/WIX 读取、图像尺寸/偏移、缓存与释放 |
| `GameOfMir/Client/DWinCtl.pas`（需从仓库树定位） | TDControl/TDButton/TDWindow 的父子坐标、InRange、控件图片绑定、输入事件 |
| `GameOfMir/Client/Share.pas`、`Grobal2.pas` | 协议结构体、消息号、用户资料字段和二进制布局 |

已核实的源码定位：
- `IntroScn.pas`：TLoginState 在第 17 行；TLoginScene.OpenScene 第 488 行；PassWdFail 第 560 行；HideLoginBox 第 788 行；OpenLoginDoor 第 796 行；PlayScene 第 804 行；ChangeLoginState 第 857 行；NewClick 第 929 行；OkClick 第 963 行；ChgPwClick 第 971 行；NewAccountOk 第 1031 行；ChgpwOk 第 1078 行。
- `ClMain.pas` 声明了登录成功、需要补全账号资料、选服、密码成功、接收角色、开始游戏等处理入口（如 ClientGetSelectServer、ClientGetPasswordOK、ClientGetReceiveChrs、ClientGetStartPlay）；协议实现必须沿调用链继续追踪，不能只读 UI 代码。

## 6. ybmir2 Dart 端建议结构

- `OriginalLoginFlowController`：状态机（boot/config/preload/intro/door/login/register/changePassword/serverSelect/connecting/error/closed）。
- `DialogClientTransform`：对话框客户区与逻辑画布的映射。
- `ViewportTransform`：逻辑画布、安全区、渲染视口映射与逆映射。
- `LoginControlRef`：`frameRef`、`controlBaseAnchor`、`hotRect`，禁止将绘制矩形反推为热区。
- `WIL/WIX ResourceProvider`：头部/索引/帧元数据/懒解码/缓存分层。
- `LocalOriginalProtocolSimulator`：仅根据 Delphi 原版协议实现本地模拟端；与客户端协议 codec 共用 golden fixtures，但模拟端不得直接调用客户端的编码/解码逻辑，否则会形成同源错误。
- `LoginFlowHarness`：自动驱动启动、Intro、登录、注册、改密、选服及错误分支，记录每一步收发包和状态转移。

## 7. 本门禁尚未完成的事项

本文仅完成 MirGo 资源/UI/坐标源码初读与移植边界归纳，不代表功能已经实现或验收。继续任务前仍需：
- 逐段对照 Delphi IntroScn 与 MirGo 的每个状态/按钮/动画回调；
- 定位并读取 Delphi DWinCtl、Share、Grobal2、登录协议处理函数；
- 通过目标十周年真实资源提取 WMainImages 对应帧宽高及坐标元数据；
- 形成协议字段/字节 fixture，并据此实现本地模拟端；
- 将本基线逐条映射到 ybmir2 现有 Dart 代码与测试。

在这些证据未补齐前，不得固化猜测 hotRect、协议字段或声称登录链路完整。


---

## 2026-12-22 基线采用与纠偏补充（优先于本文旧表述）

本项目当前唯一实施基线为用户提供的《YBMIR2 十周年传奇移植开发参考手册》。本补充用于修正此前研究记录中的仓库归属错误，并把手册转成可执行门禁；不代表相应功能已实现。

### A. 参考仓库职责（纠偏）

| 仓库 | 正确职责 | 可参考 | 不得据此认定 |
|---|---|---|---|
| `yenkeia/mirgo` | Go 服务端 | 网关分层、登录流程、ini、资源/协议研究线索 | 不是客户端项目，不提供可直接移植的 Flutter UI |
| `nossiac/mir2-go` | Go 协议复刻/服务端 | 包头、消息定义和字节序的交叉研究线索 | 不是 Flutter 客户端；其协议数字仍须 Delphi 逐项核验 |
| `cjlaaa/mir2` | MirGo 配套 C# 客户端参考 | WIL 加载、登录窗口、控件层级、布局和交互 | C# 渲染实现不能直接复制为 Flutter |
| `LyoCrystal/mirx` | 现代客户端/资源实现参考 | WIL/WIX 容错、Sprite 缓存、地图资源加载 | 协议版本和十周年兼容性须单独核验 |
| `etorth/mir2x` | C++ 跨平台参考 | 资源管线、帧读取、渲染流程 | UI 不作为十周年布局权威 |
| `OpenMir2` | .NET 复刻参考 | Delphi Form、ClientRect、控件组织 | 版本基线可能不同，消息号不能直接采用 |
| Delphi 泄露单元 | 十周年行为/协议权威候选 | 只做逻辑、结构、时序核对 | 不直接复制代码；版权与来源风险需遵守项目政策 |

固定 Delphi 依据仍为 `lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848`。客户端目录必须以该提交实际仓库树核实；此前文档写作 `GameOfMir/Client/`，不得在未核实前将其当成已确认路径。用户历史核对结果指向 `GameOfMir/MirClient`，需重新从固定提交树确认。

**重要更正：** 本文早期写的 `pyq0109/mirgo` 不再作为当前 P0 仓库标识；当前手册指定的是 `yenkeia/mirgo`。此前针对 pyq0109 仓库的源码笔记只能作为历史研究记录，不得自动套用到 yenkeia 仓库。实现前应固定实际仓库 URL、commit SHA、文件路径和行号。

### B. 手册架构与启动时序是实施目标

客户端目标为 Flutter Android；服务端调试先使用独立的本地模拟服务端/MessageBus 适配层，再接真实 TCP 网关。MessageBus 仅是传输/测试适配路径：请求必须经过协议编码、服务端独立解析、状态处理和响应编码，再由客户端解码驱动 UI。禁止 UI 直接改状态伪造成功；模拟服务端不得复用客户端 codec 作为唯一实现，以免同源错误。

启动严格执行：异常与日志 → 定位 `mir2/` 根目录 → 解析 `mir2.ini` 与 `servers.ini` → 初始化资源/音频/位图字体/网络 → 按配置播放 Intro/石门动画 → 释放临时资源 → 预载登录资源 → 登录 → 注册/改密/关闭分支 → 原版选区/选服 → 登录认证与网关切换 → 公告（以 Delphi 实际时机为准）→ 角色列表/创建/删除/选择 → 服务端确认进入游戏。

配置缺失可使用手册定义的内置默认值，但必须逐项输出警告和最终生效值；关键路径、非法 IP/端口、不可解析配置不得静默伪造。资源目录严格隔离：`mir2/data` UI/人物/技能/怪物，`mir2/map` 地图，`mir2/wav` 音频，`mir2/server` 服务端资源；禁止跨目录兜底搜索。

### C. 资源格式门禁

- 先识别格式分支，再解析。经典 WIL/WIX、十周年 `#ILIB/#INDX` 与未知 `WILI` 变体必须分支处理；未知头部只报告诊断，不得套用经典结构继续读。
- WIX 优先索引；每帧保留 frameIndex、fileOffset、宽高、originX/Y、像素数据长度和来源文件 SHA-256。WIX 缺失/损坏时，只有在已确认该 WIL 格式支持顺序扫描的分支才允许降级。
- 元数据读取与像素解码分离；登录 UI 常驻，角色选择懒加载，地图按需加载；CPU RGBA 缓存与 GPU 纹理缓存分离并有预算/LRU/释放日志。
- `spriteOrigin` 只参与绘制，不得推导控件锚点或点击热区。真实资源必须从用户设备资源或可追溯十周年资源包提取，记录哈希、帧索引、尺寸、偏移与 alpha 诊断。

### D. 坐标与热区证据门禁

坐标链统一为 Dialog Client Space → Base/Logical Canvas → SafeArea Viewport → Render Pixels；触摸必须严格逆序。唯一变换实现负责正反变换，safe-area 只在 viewport 层处理。控件父子坐标、模态层级、焦点保存恢复均纳入同一模型。

手册给出的四个候选锚点（帧 61: 25,207；62: 169,163；53: 130,207；64: 252,28）先登记为待源码核对数据，不能仅凭手册文字直接固化。每个控件分别保存 frameRef、controlBaseAnchor、hotRect。hotRect 必须由 Delphi 控件命中实现和目标十周年资源证据共同确认；若原版控件尺寸来自 WIL 帧运行时赋值，则应复现该赋值链，不能虚构一组独立固定宽高。特别是四帧 53/61/62/64，必须提取真实宽高并留存 SHA-256/帧索引记录。绘制位置 = anchor + spriteOrigin；命中只按已核验的原版热区规则执行。

### E. 协议核验门禁

手册列出的 `0xAA55AA55`、14 字节 `TDefaultMessage`、6bit 编码，以及消息 ID 2001/107/104/100/101/102/103 均为候选项，尚不能视为已核实事实。必须从固定 Delphi 提交逐项确认：
- 外层帧头、长度字段含义、大小端、流拆包/粘包边界；
- 消息结构体字段宽度、对齐、变长数据布局；
- 登录、注册、改密、区服/服务器、公告、角色列表/创建/删除/选择、进入游戏的请求和响应 ID；
- 编码/解码顺序、错误码、超时/断线行为与网关切换时序。

每条映射都必须附 Delphi 文件路径、行号、结构体/调用链及 golden fixture。未核实项标记 `TODO_SOURCE_VERIFY`，不得猜测、不得从任一 Go 服务端直接移植消息号作为 Delphi 事实。公告数据源尤其要先确认是网关响应、列表服务还是本地文件。

### F. 按用户手册执行的门禁顺序

1. 配置解析、资源管理器、WIL/WIX 分支识别、缓存和日志；
2. Dialog Client/Base Canvas/Viewport 统一变换及单元测试；
3. 登录面板视觉、四按钮帧证据、热区与输入框命中；
4. Intro、注册、改密、服务器列表、公告、角色选择/创建/删除；
5. Delphi 协议映射、golden fixtures、独立本地模拟服务端双端往返；
6. 真实 TCP 网关联调、异常/断线/超时/重连；
7. 多分辨率横屏真机测试；
8. CI 全绿且用户真机验收后，才允许构建/发布完整流程 APK。

任何阶段不得用静态 UI、Mock 角色、硬编码账号、单纯 MessageBus enqueue 或坐标截图代替双端功能验收。不得擅自合并 PR。所有未完成/未验证项必须显式报告。
