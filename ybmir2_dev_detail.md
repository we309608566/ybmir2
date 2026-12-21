# ybmir2 安卓双端移植开发手册【细化版 · 带模块代码骨架】

> 本文件记录本轮提供的细化规范。它是主开发手册的模块化补充；阶段顺序、原版核验、外部资源和真机验收约束均继续生效。

## 一、总约束

1. 参考基准：MirGo 与 Delphi 原版 Mir2 服务端、客户端源码。底层行为对齐原版；不确定点列出疑问，禁止猜测。
2. Android 外部资源根目录：设备共享存储根目录下的 `/mir2`，运行时通常映射为 `/storage/emulated/0/mir2`。
   - `data/`：WIL/WIX、UI、游戏素材
   - `map/`：地图文件
   - `wav/`：音效
   - `server/`：原版服务端完整目录树；第三方服务端包可覆盖此目录
3. Dart 实现游戏核心、渲染、资源解析、协议和权威规则；Kotlin 实现 Android 壳、权限、生命周期和 JNI/平台通道；Lua 仅在阶段2接入业务脚本。
4. 底层碰撞、Tick、渲染、资源和消息由 Dart 控制。Lua 不可直接访问文件系统或任意内存，只能调用白名单引擎 API。
5. 权限流程：启动后请求 MANAGE_EXTERNAL_STORAGE；拒绝时停留权限页；授权后检查根目录及 data/map/wav/server 四个子目录，缺失则阻止进入引擎。
6. 只允许自带摇杆、走跑切换、攻击按钮；其余游戏 UI、图标、文字和画面使用原版资源，不生成自定义游戏美术。
7. 阶段按序验收，不跨阶段开发。原版时序、数据结构、协议、Lua 接口未核实的内容必须标 TODO_SOURCE_VERIFY 并停止相关功能实现。
8. 渲染优先评估 OpenGL ES；阶段1先完成可验证的五层 Canvas 骨架，不提前引入未经验证的渲染优化。
9. Tick 频率、地图 tile 尺寸、坐标、动作索引等均须对照 MirGo/Delphi 源码核实。示例中的 50Hz、32px 仅为待核验参数，不是已确认事实。

## 二、工程目录

```text
ybmir2/
├── android/                         # Flutter Android host；Kotlin 壳与 JNI
│   └── app/src/main/
│       ├── kotlin/com/ybmir2/        # Activity、权限、输入与日志桥
│       └── jniLibs/                  # 后续 Lua native library
├── lib/
│   ├── common/                       # 常量、模型、日志
│   ├── core/
│   │   ├── bus/                      # 消息模型、队列、订阅分发
│   │   ├── authority/
│   │   │   ├── data_source/           # Mock / OriginalFile 数据源
│   │   │   ├── entity/                # 玩家、怪物、NPC、物品
│   │   │   ├── game_rule/             # 固定底层规则
│   │   │   ├── tick/                  # Authority Tick
│   │   │   └── lua/                   # 阶段2 Lua VM 与安全 API
│   │   ├── render/                    # 五层渲染与 Camera
│   │   └── resource/                  # WIL/WIX、MAP、WAV、缓存
│   └── presentation/                  # 同步包到视图、动画和音效
└── test/
```

## 三、公共基础模块

### 3.1 常量与消息 ID

`GameConst` 集中定义资源路径。Android 共享存储路径采用 `/storage/emulated/0/mir2`；文档语义路径仍记作设备根目录 `/mir2`。

`MsgId` 数值固定如下，禁止未经协议核验自行重编号：

| 方向 | 消息 | ID |
|---|---|---:|
| 表现→权威 | reqLogin | 1 |
| 表现→权威 | reqSelectRole | 2 |
| 表现→权威 | reqMove | 3 |
| 表现→权威 | reqAttack | 4 |
| 表现→权威 | reqPickup | 5 |
| 表现→权威 | reqTalkNpc | 6 |
| 表现→权威 | reqUseItem | 7 |
| 权威→表现 | syncLoginResult | 100 |
| 权威→表现 | syncRoleList | 101 |
| 权威→表现 | syncEntitySpawn | 102 |
| 权威→表现 | syncEntityMove | 103 |
| 权威→表现 | syncEntityAction | 104 |
| 权威→表现 | syncEntityHpMp | 105 |
| 权威→表现 | syncEntityRemove | 106 |
| 权威→表现 | syncPlaySound | 107 |
| 权威→表现 | syncChatTip | 108 |
| 权威→表现 | syncSceneReady | 109 |

Tick rate、tileSize 等示例参数必须标记待核验，不能仅因示例值而写死为原版事实。

### 3.2 基础模型

- `RoleInfo(name, job, level, hp, mp)`
- `Vector2(x, y)`
- 消息 payload 使用可序列化的 JSON 兼容类型；跨 Kotlin/Dart 边界采用明确的编码格式和版本字段。

## 四、消息总线 bus

`GameMessage` 至少包含 `MsgId`、payload、senderPlayerId、sequence。总线提供 subscribe、unsubscribe、enqueue、flush；分发必须按消息 ID 索引处理器，处理期间新入队消息留待下一轮 flush，避免重入和无限递归。请求队列与同步队列的消费方要明确，不能让表现层误消费请求。

## 五、权威引擎 authority

### 5.1 数据源抽象

`IServerDataSource`：
- `checkAccount(account, password) -> Future<LoginResult>`
- `getRoleList(accountId) -> Future<List<RoleInfo>>`
- `loadMonsterConfig()`
- `loadNpcConfig()`
- `listLuaScripts()`

阶段1使用 Mock 数据源，测试账号固定为 `test/123456`。阶段2再实现 `OriginalFileServerDataSource`，按原版目录结构读取 DB、MapInfo、Npc、Envir、Quest、Config；具体文件格式必须经 Delphi/MirGo 源码核验后解析。

### 5.2 Lua 沙箱（阶段2）

Lua VM 通过 JNI/liblua 创建；Dart 只封装 VM 生命周期、脚本装载和事件调用。Lua 默认关闭标准库中的文件、OS、调试、包加载及任意 native 模块能力。禁止向 Lua 暴露文件句柄、原始指针、任意路径和任意内存读写。

初始白名单 API（签名及语义须在阶段2逐项核定）：
- `engine.playerGetHp(pid)`
- `engine.playerSetHp(pid, hp)`（请求式变更，由 Dart 权威层校验提交）
- `engine.sendTip(pid, text)`
- `engine.playSound(pid, resourceKey)`（只接受已登记资源键，不接受任意路径）
- `engine.spawnMonster(monsterId, x, y)`
- `engine.canWalk(x, y)`（只读底层碰撞结果）

事件：`onNpcTalk`、`onMonsterSpawn`、`onKillMonster`。脚本执行需设置指令/时间预算；超限中断单次调用并记录日志，不能阻塞整个 Authority Tick。

### 5.3 实体与 Tick

实体基础字段：id、type、position、hp、mp、action、direction。玩家专属属性单独建模，避免用无约束动态字段。

Authority Tick 顺序建议骨架：消费请求 → 固定底层规则校验 → 实体状态更新 →（阶段2起）派发 Lua 业务事件 → 生成同步消息。具体时序需源码核验。Tick 不得执行同步阻塞 IO 或资源解码；dt 显式传入，时间单位统一秒。

## 六、资源管理 resource

- `WilLoader`：WIL/WIX 头部与索引识别、帧数据读取；未知 magic 必须失败并记录原始头部，不猜测私有变体。
- `MapLoader`：地图头部、瓦片与障碍数据；布局以源码/样本核验。
- `WavLoader`：按需读取/播放音效。
- `ResourceCache`：LRU、异步解码、引用释放；禁止在游戏 Tick 同步解码。
- 资源路径按类型严格限制在 data/map/wav 子目录，不跨目录猜测。

### 6.1、十周年 WIL/WIX 格式分支（2026-12-21 取证更新）

十周年素材基准仓库为 `we309608566/mir2`，本轮核对提交 `1e306daad5c380ed41c20e3cb40b6f80bf9091c6`。其 `.wil` 文件由 Git LFS 管理；GitHub Contents API 返回的 132/133 字节内容是 LFS pointer，不是 WIL 二进制，禁止拿 pointer 做头部判断。

- 经典 Delphi 分支：保留 `String[40]` 标题头及原探针，不做放宽。
- 十周年 WIL 分支：独立识别 `#ILIB`。参考十周年仓库 `android/app/src/main/java/com/mir2/android/WilLibrary.kt`，字段读取位置为 versionFlag@40、imageCount@44、colorCount@48、paletteSize@52；256×4 字节调色板从偏移 56 开始。该分支不与 Delphi 头部混读。
- 十周年 WIX 分支：独立识别 `#INDX`。已对仓库真实 `Data/Hum.WIX` 做头部 dump：文件 57,648 字节；索引数量在偏移 44，值 14,400；4 字节偏移表从偏移 48 开始，文件长度与 48 + 14,400×4 完全一致。其他资源 WIX 也使用该标记族。
- `WILI`：仅记录为未核实变体；不得认定为十周年官方格式，也不得直接认定为第三方格式。无独立证据前拒绝解码。
- 真实素材交叉验证：十周年仓库 Android smoke workflow 通过 Git LFS 拉取 WIL 后成功构建并运行；日志记录 Prguse 帧 66/67 为 76×33、68 为 44×21、69/70 为 120×21、72 为 56×20，并给出实际帧偏移。该次模拟器自动化在后续场景步骤超时，不等于完整流程验收通过。

当前 ybmir2 的 `WilWixHeaderProbe` 已增加独立 `#ILIB/#INDX` 识别与测试；它只确认头部/索引表边界，不代表 WIL 帧解码、透明蒙版、原点或 UI 热区已完成。正式 loader 后续必须按分支独立读取并日志记录格式、文件名、帧数/索引数及头部 hex。未知格式统一报告“文件头不匹配已登记格式分支”。`looseWixIndexLoad` 保持默认关闭，本阶段不启用。

详细取证记录见 `docs/ANNIVERSARY_WIL_WIX_FORMAT.md`。

## 六点五、原版 UI 控件与热区（强制约束）

1. 游戏 UI 的素材、控件位置、缩放、锚点、层级、显示条件及点击热区必须以 Delphi 原版客户端实现和配套 `data/` 资源为准。
2. 不得根据截图目测、自行设计或套用通用手游布局来确定坐标/热区；也不得把素材图像矩形直接认定为点击热区，除非原版源码明确如此处理。
3. 每个控件需建立可追溯定义：资源文件相对路径、素材索引/帧号、原版绘制坐标、锚点、裁剪/透明规则、热区形状与坐标、命中优先级、按下/抬起行为、可见/启用条件及对应 Delphi 源码位置。
4. 控件热区必须与显示缩放、横屏视口、逻辑坐标和触摸坐标逆变换保持一致；旋转与窗口尺寸变化不得造成显示位置和命中位置分离。
5. 原版源码或资源无法确认的控件参数标记 `TODO_SOURCE_VERIFY`，暂不启用该控件交互；先输出待核对项，不允许填入猜测值。
6. 自带摇杆、走跑和攻击只作为额外控制层；它们不能替代原版 UI 控件，也不能覆盖原版控件热区。

## 七、渲染 render

五层从下至上：
1. MapLayer
2. EntityLayer（Y-Sort）
3. EffectLayer
4. UiLayer（原版 UI 资源）
5. ControlOverlayLayer（仅摇杆、走跑、攻击）

接口：`RenderLayer.draw(Canvas, Camera)`；`RenderManager` 按层顺序绘制。Camera 管理视口、跟随和缩放。阶段1可用网格测试画面验证层级与坐标，不得把测试网格冒充原版场景。

## 八、表现引擎 presentation

只消费权威同步消息并更新视图状态、动画和音效，不执行登录授权、碰撞、移动或攻击判定。订阅登录结果、角色列表、实体生成/移动/动作/属性/移除、音效、提示和场景就绪消息。

## 九、Android Kotlin + JNI

Android 壳负责 MANAGE_EXTERNAL_STORAGE 权限、生命周期、目录存在性检查、输入采集和日志显示。Dart↔Kotlin 通道仅传输消息与日志，不承载游戏规则。Lua C VM bridge 仅在阶段2引入。JNI 不写业务逻辑。

注意：Android 共享存储路径在运行时通常为 `/storage/emulated/0/mir2`，不能把 Linux 文件系统根路径 `/mir2` 直接当作设备共享存储绝对路径；路径映射须在代码和日志中保持一致。

## 十、分阶段实施与验收

### 阶段1：双端通信 + Mock + 画布骨架（无 Lua）

模块：
1. Android 权限/目录校验、日志面板、摇杆/攻击/走跑输入采集。
2. common 常量、模型、MsgId。
3. bus 消息队列、订阅、flush、序列化与日志。
4. authority 数据源接口、Mock、实体、独立 Tick、登录/选角处理。
5. render 五层画布骨架、Camera、网格测试。
6. resource 外部文件入口与解析器占位、缓存骨架。
7. presentation 订阅登录/角色/实体同步并管理状态。

验收：
- 权限拒绝会拦截进入；授权后缺目录会明确提示。
- `test/123456` 登录成功，错误凭据失败；角色列表、选角、场景就绪完整。
- 摇杆、攻击、走跑请求经过总线到达权威层并收到同步回执。
- 权威 Tick 独立运行，消息日志能追踪请求与回执。
- 五层画布稳定渲染；Lua 存在目录但不初始化、不加载。
- APK 构建成功并由用户真机验收。未完成这些条件不得宣布阶段1完成。

### 阶段2：原版数据源 + 资源解析 + Lua

实现原版文件数据源、WIL/WIX/MAP/WAV 解析、Lua VM/JNI、安全 API、原版登录 UI、配置预加载和登录事件回调。第三方 server 包替换兼容性必须用实际包验证。

### 阶段3：比奇地图、移动、攻击与 Lua 业务

实现地图碰撞、玩家八方向动画、Y-Sort、权威移动/攻击冷却、速度配置、NPC/刷怪/击杀奖励/拾取脚本事件和诊断日志。所有原版参数必须有源码或样本依据。

## 十一、风险与卡点

1. Lua 执行超时必须可中断且不拖死 Tick。
2. WIL/WIX 变体未知时返回明确不支持并输出原始头部。
3. 坐标、Tick、动作帧索引、方向映射必须对照源码，不可凭视觉猜测。
4. 所有资源加载按 data/map/wav 类型目录定位。
5. 任何无法核实的原版行为先形成问题清单，不以占位实现伪装完成。


### 6.2 十周年帧读取器实现（2026-12-21）

新增 `lib/core/resource/anniversary_wil_library.dart`，仅接受成对的 `#ILIB` WIL + `#INDX` WIX，不回退到 Delphi 头、不接受 `WILI`。

- 打开时校验文件存在、WIL 固定头/调色板长度、imageCount/colorCount、WIX 标记、WIX/WIL 数量一致、完整 4 字节 offset 表及每个非空 offset 的记录头边界。
- 空 offset（0）作为空帧槽处理；非零 offset 必须位于 WIL 数据区且能容纳对应版本的帧记录头。
- 帧记录读取 width/height/hotX/hotY；`btVersion == 0` 时额外跳过 4 字节记录字段，其他版本不跳过。
- 按 `colorCount > 256` 选择 RGB565 两字节像素，否则使用 256 项 BGRA 字节序调色板；调色板索引0透明。
- 行跨度按 32-bit 对齐；像素按原 reader 的 bottom-up 存储顺序翻转到输出 RGBA。
- 输出保留 hotX/hotY、帧尺寸和文件偏移，供后续原版锚点/热区核对；解码成功不代表 UI 控件已接入。
- 新增合成样本测试，覆盖帧尺寸、原点、行对齐、透明调色板规则、上下行方向和 WIX/WIL 数量不一致。
- 该读取器目前尚未在 ybmir2 真机上用手机 `/storage/emulated/0/mir2/data` 的实际十周年素材验收；CI 合成样本测试不能替代真实素材表现验证。后续必须用 Prguse/ChrSel 实际帧逐一比对 Android 原 reader 输出。
