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
