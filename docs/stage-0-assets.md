# 阶段 0：素材契约（根目录限定为 mir2/）

## 硬约束

- 唯一逻辑素材根目录：仓库根目录 `mir2/`。
- Android 与 JVM 服务端不得把正式游戏资源从网络下载，也不得将资源打包进 APK 的 `assets/`、`res/raw/`。
- 所有代码只接受相对 `mir2/` 的逻辑路径；设备端若不能直接访问项目根目录，后续提供开发期同步/挂载步骤，但不能改变逻辑路径。
- 当前 ybmir2 仓库刚清空，尚未发现用户素材目录或素材清单。本阶段没有读取或复制任何素材文件。
- 不使用占位图片替代缺失资源；必须报出完整相对路径、用途、期望格式和阻断阶段。

## Delphi 源码确认的读取入口

来源固定为 `lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848b`。

| 资源类别 | Delphi 读取依据 | 新项目逻辑路径约定（仅 mir2/） | 期望格式 | 用途 | 当前状态 |
|---|---|---|---|---|---|
| 客户端主资源库 | Client/ClMain.pas uses WIL；WIL.pas 的 TWMImages.Initialize / LoadIndex / LoadDxImage / LoadBmpImage | `mir2/Graphics/**` | WIL + WIX 成对文件 | 登录/选区/角色/怪物/NPC/物品/武器/特效图像 | 资源未提供/未扫描 |
| 登录与角色选择图 | ClMain.pas 声明多个 TWMImages；IntroScn.pas 声明登录和选角场景 | `mir2/Graphics/**`（具体库名、帧号待资源目录清单确认） | WIL/WIX | 登录背景、选区背景、按钮和角色职业/性别图 | 具体路径待仓库正文与本地文件双重确认 |
| 地图文件 | Client/MapUnit.pas 的 TMap.LoadMap / LoadMapArr / UpdateMapPos | `mir2/Map/**` | MAP（二进制） | 地图格、背景/中层/前景索引、门和动画字段 | 具体命名、头部与数据布局待继续核 |
| 声音与音乐 | Client/ClMain.pas FormCreate：`.wavsound.lst`，LoadSoundList/LoadBGMusicList | `mir2/wav/**` | WAV/列表文件（实际支持格式待核） | 音效和背景音乐 | 目录名有源码线索；文件未提供 |
| 字体/调色板等配置 | ClMain.pas 常量 `Data\npal.idx`，以及客户端配置读取 | `mir2/Data/**` | IDX/INI 等，逐文件待核 | 调色板、客户端设置 | 仅确认 npal.idx 相对路径线索；实际文件未提供 |
| 客户端补丁/更新资源 | ClMain.pas 中存在 BoNeedPatch、更新相关处理方法 | `mir2/**` | 待仓库正文确认 | 原版补丁/更新 | 是否属于本阶段必需尚未确认 |

注意：上表中 `Graphics`、`Map`、`wav`、`Data` 是根据 Delphi 源码的相对目录意图映射到用户指定的唯一根目录 `mir2/`。除源码中明确出现的相对路径外，不能把它们当作已经存在的本地目录。若用户本地十周年资源目录使用不同大小写或子目录名称，先扫描并建立映射表，不静默重命名或猜测。

## WIL/WIX 读取契约状态

- `TWMImages` 在 WIL.pas 中定义，包含 FileName、ImageCount、LibType、缓存数组、索引列表和文件流。
- `Initialize` 打开图像库并读取 `TWMImageHeader`。
- `LoadIndex` 负责读取配套索引。
- `LoadDxImage` 和 `LoadBmpImage` 负责按偏移读取图像帧。
- 头结构字段、索引偏移、8-bit 调色板像素、透明色键和新旧版本分支已按完整函数体逐字段核验；详见下文“WIL/WIX 二进制读取：逐字段源码核验”。真实十周年文件的头版本、偏移有效性与 stride 分支仍待样本验证。
- 当前阶段不得默认使用 WZL/WZX，也不得启用自动探测的其他格式分支；如原始源码或用户指定资源实证冲突，先停下来列证据，不做静默兼容。

## MAP 读取契约状态\n\n- `MapUnit.pas:31-37` 声明 `TMapHeader` 为 packed record：宽、高各 Word，标题 `String[16]`，更新日期 `TDateTime`，保留字节数组 `[0..22]`。声明字段的实际总字节数需按 Delphi ShortString 布局核算并与真实 MAP 样例核对；源码注释中 Reserved 的字节注释与数组边界存在不一致，不能仅按注释断言文件头长度。\n- `MapUnit.pas:38-47` 的 `TMapInfo` 是 packed record；地图单元字段按原声明逐字节移植。

- MapUnit.pas 声明 `TMapInfo` 为 packed record，字段包括 `wBkImg`、`wMidImg`、`wFrImg`、`btDoorIndex`、`btDoorOffset`、`btAniFrame`、`btAniTick`、`btArea` 等。
- `TMap.CanMove` 使用背景/前景图索引高位和门状态判定是否可走。
- `LoadMap` 更新当前地图与地图窗口位置。
- 地图文件头总长度、格子数组读入顺序、地图目录和地图名映射尚未从读取函数完整核实，均为 `TODO_SOURCE_VERIFY`。


## MAP 二进制布局与分段读取（源码函数体核验）

来源：[Client/MapUnit.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MapUnit.pas)，`TMapHeader/TMapInfo` 第 30-48 行，`LoadMapInfo` 第 123-140 行，`LoadMapArr` 第 148-188 行。

- `TMapHeader` 是 packed record。字段实际字节数按 Delphi ShortString 计算：`Word(2) + Word(2) + String[16](17) + TDateTime(8) + Reserved[0..22](23) = 52` 字节。源码注释写 Reserved 20 字节与声明数组 23 字节不一致；应以声明和 Delphi 编译布局为依据，并用真实地图样本复核。
- `TMapInfo` 是 packed record：三个 Word 图像索引（背景/中层/前景）共 6 字节，加 `btDoorIndex`、`btDoorOffset`、`btAniFrame`、`btAniTick`、`btArea`、`btLight` 六个 Byte，共 12 字节。
- `LoadMapInfo` 只读取 `SizeOf(TMapHeader)`，从头部取 `wWidth` 与 `wHeight`。
- `LoadMapArr` 先清空地图缓存；地图路径由 `m_sMapBase + m_sCurrentMap + '.map'` 组成；当前窗口边界以 `LOGICALMAPUNIT` 计算，X 范围为 `(nCurrX-1)*40` 到 `(nCurrX+2)*40`，Y 范围同样按 40 格计算。
- 每个 X 列的字节长度为 `SizeOf(TMapInfo) * Header.wHeight`；读取偏移为 `SizeOf(TMapHeader) + X * columnByteLength + Y * SizeOf(TMapInfo)`。这证明文件数组按 X 列连续存储，每列内部按 Y 连续存储（column-major），不是常见的逐行 row-major。
- 每次按当前区域逐列 `FileSeek`，再读取连续的 Y 片段到 `m_MArr`。当前源码函数的边界裁剪细节（例如右边界、空窗口和短读处理）仍需单独测试，不能把它当作健壮的文件校验器。

**MAP 初步冻结值：** header 52 bytes、tile record 12 bytes、列优先存储、每列长度 `height * 12`、格距常量 `LOGICALMAPUNIT=40`。这些是源码声明/读取公式推导值；进入 Kotlin 实现前仍需至少用一个真实 `.map` 文件验证宽高、文件长度与若干已知格子偏移。

## 启动资源扫描输出要求

后续客户端/服务端启动时生成资源摘要，至少包含：
1. 规范根目录 `mir2/` 是否存在、规范化后的绝对路径。
2. `Graphics/`、`Map/`、`wav/`、`Data/` 是否存在。
3. WIL/WIX 配对文件数量、孤立文件和读取权限。
4. MAP 文件数量、大小异常和读取权限。
5. 当前阶段所需的精确文件清单及 SHA-256。
6. 每个缺失项的相对路径、用途、期望格式和阻断阶段。

## 当前扫描结论

| 检查项 | 结果 |
|---|---|
| ybmir2 根目录代码基线 | 已确认清空；本次只新增阶段 0 文档 |
| 仓库内 `mir2/` 目录 | 未发现（需要用户本地素材目录/上传清单） |
| WIL/WIX | 未扫描，不能判定存在 |
| MAP | 未扫描，不能判定存在 |
| WAV/声音列表 | 未扫描，不能判定存在 |
| 配置/调色板 | 未扫描，不能判定存在 |
| 阶段 0 是否被素材缺失阻断 | 不阻断源码研究；阻断素材哈希冻结和后续客户端素材验收 |

## 用户侧资源准备要求

请保持本地原始资源目录为 `mir2/`，不要改名成 `assets`。阶段 0 源码映射与协议核验可以先继续；在阶段 2 前必须让构建/运行环境能读取该目录并生成实际文件清单与哈希。

## 指定 HTML5 项目：本地启动与素材加载参考（只作两项辅助参考）

参考边界：仅使用用户指定的 `we309608566/mir2-client-js`（与其 README 明确链接的 `Umsp-netty`、`WebAppLauncher`）核对本地服务端集成方式和十周年素材组织/加载方式。此处内容不替代 Delphi 原版协议和素材格式。

### 服务端与离线启动器：已核实的边界

- HTML5 仓库 `readme.md` 明确将客户端标为 Egret(JavaScript)，服务端标为独立 `umsp` Java 项目，并链接 `https://gitee.com/geliang/Umsp-netty`；“离线体验”链接到 `https://gitee.com/geliang/WebAppLauncher`。
- 客户端 `Basic/src/efinal/UmspManager.ts` 创建 `UmspClient`，调用 `login(userID, token, gameID, callback, networkListener, env)`；客户端使用网络 SDK 连接服务端，不是在该客户端类中直接实例化或启动 Java 服务端进程。
- `libs/umsp/umsp.js` 内置多个环境地址：`LocalConf` 指向 `ws://127.0.0.1:8888/ws` 与 `http://127.0.0.1:8080`；`fluttergo` 环境则指向远程 `118.24.53.22:8888` 和 `fluttergo.com`。`Basic/src/efinal/GameData.ts` 当前默认 `env="fluttergo"`。因此客户端代码支持连接本机部署服务，但当前默认配置实际选择远端环境。
- `Umsp-netty` README 将其描述为 CS 结构：服务端 Java/Netty，客户端跨平台；并说明服务端可由 IDEA/Eclipse 打开、本地依赖可离线运行，四个 JAR 可分开部署。其 README 说明支持 TCP/WebSocket/KCP 等接入方式。
- `WebAppLauncher` README 明确说明它是 NW.js 桌面 Web 打包器：把 HTML/JS/CSS 放入 package 目录，NW.js 内置 Chromium+Node.js，再用本地 HTTP 静态资源服务器运行网页。它不是游戏业务服务端，也不是把 Umsp Java 服务端合并进客户端进程。
- 因此当前可证实的“本地化”是：WebAppLauncher 本地承载 H5 静态网页，Umsp Java 服务端可独立本地部署，客户端把连接环境切换到 LocalConf；并无证据证明二者被合并为一个进程或单个桌面包。Android 新项目应采用“本地服务端独立生命周期 + 客户端 loopback/本地网络连接”的方式作为研究线索，不复制 NW.js 桌面容器。

证据入口：
- [HTML5 readme.md](https://github.com/we309608566/mir2-client-js/blob/master/readme.md)
- [UmspManager.ts](https://github.com/we309608566/mir2-client-js/blob/master/Basic/src/efinal/UmspManager.ts)
- [GameData.ts](https://github.com/we309608566/mir2-client-js/blob/master/Basic/src/efinal/GameData.ts)
- [umsp.js](https://github.com/we309608566/mir2-client-js/blob/master/libs/umsp/umsp.js)
- [Umsp-netty README](https://gitee.com/geliang/Umsp-netty)
- [WebAppLauncher README](https://gitee.com/geliang/WebAppLauncher)

### 十周年素材组织与加载：已核实的部分

- GitHub 镜像树固定于 `master` commit `695c237376f770d0e7a4fd5e1dfe15f7ea426589`，递归树返回 452 项，`truncated=false`。树内可见 `Basic/resource/mir2/ui/login/login.png` + `login.json`，`Basic/resource/mir2/ui/ChrSel/` 下职业/性别角色动画 JSON 与纹理 PNG，以及 `Basic/resource/mir2/wav/` 声音文件。
- `Basic/resource/default.res.json` 是 Egret RES 资源清单，按资源名、URL、类型和 group 组织；预加载组包含登录图集、角色选择动画 JSON/PNG、声音等。登录图集子键可见 `login_50`、`login_60`、`login_63`、`login_65` 等。
- `Basic/resource/mir2/ui/login/login.json` 将图集帧名映射到 PNG 的 `x/y/w/h/offX/offY/sourceW/sourceH`；这是一套 PNG 图集裁切描述，不是 Delphi WIL/WIX 的二进制索引格式。
- `Basic/src/Main.ts` 加载 `resource/default.res.json` 并加载 `preload` group；`ResourceUtils.ts` 通过 RES 取纹理或从 SpriteSheet 取子图；`ImageLoader.ts` 从资源缓存取图片并可按 `#subkey` 动态创建子纹理。
- `Basic/src/efinal/FileLoader.ts` 使用 Egret URLLoader 读取文本/XML；`TileMap.ts` 解析 TMX 图层和 tileset。其地图渲染函数存在硬编码外部图片 URL `http://118.24.53.22:11111/`，不能复制到本项目，违反素材不得联网下载的硬约束。
- 该 GitHub 镜像不是完整的数 GB 客户端资源库：README 明确称完整客户端文件很大并迁移到 Gitee。当前可见树只是镜像中的部分资源，不等于用户本地 `mir2/` 的完整十周年素材清单。
- 上述 PNG/JSON atlas 可参考资源清单、图集裁切、动画元数据的组织思路；不能将它作为原版 WIL/WIX 格式证据，也不能把 PNG/JSON 资源直接替代用户本地原始素材。

**实施约束：**新项目只从本地 `mir2/` 白名单读取。可借鉴 Egret 的 manifest→group→texture/atlas 分层，但要由 Delphi 原版资源读取代码确定真实二进制格式、帧偏移、透明规则与动画语义。任何远程 URL、在线 RES 下载或示例图均不得进入正式资源管线。

## WIL/WIX 二进制读取：逐字段源码核验（Delphi 固定 commit）

来源：
- [Client/wmUtil.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/wmUtil.pas)（类型声明 8-43 行）
- [Client/WIL.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/WIL.pas)（Initialize 137-201、LoadAllData 247-279、LoadPalette 281-301、LoadIndex 321-350、LoadDxImage 380-449、GetCachedSurface/GetCachedImage 约 565-650 行）

### 结构声明与版本分支

- `TWMImageHeader` 是普通 Delphi record（不是 packed）：`Title: String[40]`、`ImageCount`、`ColorCount`、`PaletteSize`、`VerFlag`。32-bit Delphi 默认 record 对齐下，ShortString 占 41 bytes，后续 LongInt 对齐到 4 字节边界；新头部布局按 60 bytes 推导，旧格式通过省略最后 4-byte VerFlag 形成 56-byte 头部。该尺寸推导需最终由 Delphi 编译器或样本文件长度交叉验证。
- `TWMIndexHeader` 同样为普通 record：`Title: String[40]`、`IndexCount`、`VerFlag`；32-bit 默认对齐下新布局推导 52 bytes，旧布局 48 bytes。
- `TWMImageInfo`：四个 SmallInt 字段 `nWidth/nHeight/px/py`，随后一个 32-bit 指针字段 `bits`。在原版 32-bit 进程中结构大小推导为 12 bytes；旧格式读取时只读 `SizeOf(TWMImageInfo)-4=8` bytes，新格式读完整 12 bytes。这里的 `bits` 是原 Delphi 记录字段，不可直接当作文件内有效进程指针使用。
- `Initialize` 读取 WIL 头部；若 `VerFlag=0`，设置旧版本标记并把流位置回退 4 bytes。之后按版本选择 WIL 图像头长度、WIX 索引头长度和帧头长度。不能把 VerFlag=0 的旧文件按新头部偏移继续解析。

### WIL 主文件

- WIL 文件由图像头、256 项调色板、随后连续帧记录组成。调色板按 `TRgbQuad * 256` 读取，共 1024 bytes。
- `TWMImageHeader.ImageCount` 用于设置图像数量；`ColorCount` 和 `PaletteSize` 虽在头结构中声明，但本读取流程固定读取 256 项调色板。
- 每个帧记录先读 `TWMImageInfo`（新格式 12 bytes，旧格式 8 bytes），字段给出宽、高和绘制偏移 `px/py`；之后读取 8-bit 调色板像素。
- `LoadDxImage` 的普通 Surface 分支用 `WidthBytes(width)=(((width*8)+31) div 32)*4` 计算每行 4-byte 对齐步长，读取 `stride*height` 字节，并逐行倒序拷贝到 DirectDraw Surface；DIB 分支按 `width*height` 读像素后交给 TDIB。两种源码分支的读取长度不同，Kotlin 解码器必须先确认目标十周年文件实际对应哪条分支/存储约定，不能把两者混成一个猜测格式。
- `LoadAllData` 的批量内存分支按 `width*height` 读取像素；因此与 `LoadDxImage` 非 DIB 缓存分支的对齐步长存在实现差异。此差异必须保留为待样本验证点。
- 解码后 Surface 的 `TransparentColor=0`，即调色板索引 0 作为透明色键；帧的 `px/py` 被保留供调用方绘制定位。
- `LoadBmpImage` 读取 `SizeOf(TWMImageInfo)-4` 的帧头并按 `width*height` 读取数据，构建 8-bit TDIB/Bitmap。

### WIX 配套索引

- WIX 文件名由 WIL 路径同目录、同 basename 加扩展名 `.WIX` 生成。
- `LoadIndex` 先按版本读取 `TWMIndexHeader`（新 52 bytes / 旧 48 bytes，基于 32-bit 默认 record 对齐推导），再读取 `IndexCount * 4` 字节的整数偏移表。
- 虽然 `TWMIndexInfo` 声明 `Position` 和 `Size` 两个整数，当前 `LoadIndex` 实际只按每项 4 bytes 读取 `Position`，并未读取或使用 Size 字段。因此不能把 WIX 索引项实现为未经验证的 8-byte position+size 数组。
- `GetCachedSurface/GetCachedImage` 用索引值作为 WIL 文件绝对 Seek 位置，再调用 `LoadDxImage` 读取帧头和像素。索引项是文件偏移，不是图集 x/y 坐标。

### 缓存与资源生命周期

- `TLibType` 有 `ltLoadBmp`、`ltLoadMemory`、`ltLoadMunual`、`ltUseCache` 四种模式。
- `Initialize` 在 `ltLoadMemory` 下走 `LoadAllData`，其他模式走 WIX 索引读取；按需缓存模式由 `GetCachedSurface/GetCachedImage` 首次访问时加载帧。
- 缓存清理检查周期为 10 秒；`FreeOldMemorys` 会释放超过 5 分钟未访问的 Surface。Bitmap 缓存的旧对象阈值为 5 秒。最终 Kotlin 缓存策略可优化实现，但帧加载时机、偏移元数据、透明色和可观察生命周期必须保持等价。
- `ClMain.pas` 的初始化流程调用 `LoadWMImagesLib`，DXDraw 初始化时调用 `InitWMImagesLib`，随后设置各资源库的 DDraw 并逐个 Initialize；这表明资源库注册/文件名配置与图像库实例化分开。

### 仍需真实十周年文件验证

以下不能只靠源码声明定案：
1. 用户本地每个 WIL/WIX 的实际头部版本、ImageCount/IndexCount 是否一致。
2. WIX 每个偏移是否落在 WIL 有效范围、偏移处帧头是否可解析。
3. 新/旧格式 8/12-byte 帧头在十周年客户端素材中的实际分布。
4. 非 DIB 对齐 stride 与批量/DIB width*height 分支分别适用于哪些资源库。
5. 256 色调色板透明索引 0 的视觉结果，以及帧偏移正负方向如何映射到原版绘制基点。
6. 读取失败、短读、越界索引时原版调用链的容错表现。

**冻结结论：**在指定 Delphi 源码版本中，资源读取契约是 WIL + WIX，不是 WZL/WZX；不启用其他格式自动探测分支。此结论是源码实现结论，不等于已完成用户本地十周年素材的样本验收。

## 原版图像库注册表与按需加载路径（新增）

来源（Delphi 固定 commit `98711dad31567d9a7e272956f6c5a2487000848b`）：
- [Client/Share.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/Share.pas) 资源文件名常量。
- [Client/MShare.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/MShare.pas) 图像库对象注册、初始化、对象/怪物库按需创建。
- [Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas) NPC/装备/人物外观等动态库加载。

### 固定资源库文件映射

在 `CUSTOMLIBFILE=1` 时，主 UI 三库指向 `Graphics\\FrmMain\\Main.wil`、`Main2.wil`、`Main3.wil`，效果库目录为 `Graphics\\Effect\\`；否则源码分支指向 `Data\\Prguse.wil`、`Prguse2.wil`、`Prguse3.wil`，效果目录为 `Data\\`。其他固定库名如下：

| 资源库用途 | Delphi 常量 | 默认文件路径（相对客户端根） |
|---|---|---|
| 角色选择 | `CHRSELIMAGEFILE` | `Data/ChrSel.wil` |
| 小地图 | `MINMAPIMAGEFILE` | `Data/mmap.wil` |
| 地图大块 | `TITLESIMAGEFILE` | `Data/Tiles.wil` |
| 小块地图 | `SMLTITLESIMAGEFILE` | `Data/SmTiles.wil` |
| 人物翅膀/效果 | `HUMWINGIMAGESFILE` | `Data/HumEffect.wil` |
| 技能图标 | `MAGICONIMAGESFILE` | `Data/MagIcon.wil` |
| 人物身体 | `HUMIMGIMAGESFILE` | `Data/Hum.wil` |
| 人物头发 | `HAIRIMGIMAGESFILE` | `Data/Hair.wil` |
| 武器 | `WEAPONIMAGESFILE` | `Data/Weapon.wil` |
| NPC | `NPCIMAGESFILE` | `Data/Npc.wil` |
| 魔法效果 | `MAGICIMAGESFILE` / `MAGIC2IMAGESFILE` | `Data/Magic.wil` / `Data/Magic2.wil` |
| 事件效果 | `EVENTEFFECTIMAGESFILE` | 默认 `Data/Event.wil`；自定义库分支使用 `Graphics/Effect/Event.wil` |
| 物品 | `BAGITEMIMAGESFILE` | `Data/Items.wil` |
| 状态物品 | `STATEITEMIMAGESFILE` | `Data/StateItem.wil` |
| 特殊物品 | `DNITEMIMAGESFILE` | `Data/DnItems.wil` |
| 地图对象 | `OBJECTIMAGEFILE` | `Data/Objects.wil` |
| 怪物 | `MONIMAGEFILE` | `Data/Mon%d.wil`，按单元编号格式化 |
| 龙 | `DRAGONIMAGEFILE` | `Data/Dragon.wil` |
| 特效 | `EFFECTIMAGEFILE` | `Data/Effect.wil` |

### 初始化与懒加载规则

- `LoadWMImagesLib` 先创建主 UI、角色选择、地图、人物、物品、武器、NPC、魔法等 `TWMImages` 对象；此阶段主要创建对象，不立即读取所有文件。
- `InitWMImagesLib` 在 DirectDraw 可用后逐个设置 `DxDraw/DDraw/FileName/LibType` 并调用 `Initialize`；静态库使用 `ltUseCache`。因此资源读取初始化依赖渲染设备已建立，但文件路径注册本身更早。
- 地图对象库 `g_WObjectArr[0..14]` 在首次取用时按 `Data/Objects.wil` 或 `Data/Objects{n}.wil` 创建，`FileExists` 成功才初始化；索引越界回退单元 0。
- 怪物库 `g_WMonImagesArr[0..9999]` 按外观编号派生文件：小于 1000 时单元为 `nAppr div 10`；单元 80 使用 `Dragon.wil`，90 使用 `Effect.wil`，大于等于 1000 时使用 `Graphics/Monster/{nUnit}.wil`。这说明怪物资源是按需分库，而不是单一 Mon.wil。
- NPC 库按 `NpcImageDir + appr + '.wil'` 动态创建；状态物品、武器、人物外观也分别使用 `ItemImageDir`、`WeaponImageDir`、`HumImageDir` 下的分库文件，并用 `Appr` 作为缓存键。
- 所有动态库在首次访问时设置 `ltUseCache` 并 `Initialize`；调用方用帧索引请求图像，帧 `px/py` 通过 `GetCachedImage` 返回。

### 对 Android 清单/白名单设计的约束

1. manifest 应区分固定库与动态模板，不要只列出一个 `Data/` 全目录通配符。
2. 只在扫描到文件确实存在且路径在 `mir2/` 根内时登记动态实例；禁止路径穿越、绝对路径和外部 URL。
3. 固定库缺失要报告具体文件，不应静默换成别的 WIL。
4. 自定义资源目录是源码条件编译分支，当前不能假定用户十周年素材采用该分支；扫描时应以默认分支为候选，并将实际文件布局记录为事实。
5. 本节是源码映射，不代表用户设备中的上述所有文件均存在；仍需用户本地目录扫描。

## 登录/角色选择场景的原版资源引用链（新增）

来源（Delphi 固定 commit `98711dad31567d9a7e272956f6c5a2487000848b`）：
- [IntroScn.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/IntroScn.pas) 登录场景和角色选择场景绘制。
- [FState.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/FState.pas) 登录框、按钮、服务器选择窗口控件初始化。
- [ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas) 主调色板应用。

### 登录场景

- 默认资源分支（`CUSTOMLIBFILE` 非 1）：登录石门背景读取 `g_WChrSelImages.Images[102-80]`，即 `ChrSel.wil` 帧 22；开门动画从 `g_WChrSelImages.Images[103 + m_nCurFrame - 80]` 开始，即帧 23 起连续取帧。
- 自定义资源分支：背景与开门动画改从 `g_WMainImages` 取帧，起始索引分别为 83、84+动画帧。此分支不能与默认分支混用。
- 背景以 800×600 逻辑场景为基准，在屏幕中心偏移 `(SCREENWIDTH-800)/2, (SCREENHEIGHT-600)/2` 绘制；开门动画额外加局部偏移 `(252,106)`。
- 开门动画帧间隔按约 300ms 推进；动画完成后淡出并切换到角色选择场景。切换时会清理主 UI 与角色选择图像库缓存。

### 角色选择场景

- 背景取 `g_WMainImages.Images[65]`，绘制位置按实际图像尺寸在屏幕居中，不是固定左上角贴图。
- 两个角色槽位按职业和性别分别计算人物基点；人物身体帧来自 `ChrSel.wil`，索引公式基于职业、性别与动画帧：解冻/冻结动画基帧为 `140-80 + Job*40 + Sex*120`，静止人物帧基于 `120-80 + Job*40 + Sex*120`。
- 选择/解冻的光效帧来自 `ChrSel.wil` 的 `4 + effIndex`。
- 第二角色槽位在第一槽位基点基础上额外平移约 340 个逻辑像素，光效也有独立基点；不可把两个人物直接按同一坐标绘制。
- 人物动作帧推进与状态机相关：解冻/冻结约 50ms 一帧，选中动画约 300ms 一帧；不是简单的静态角色图片。

### 登录与选服 UI 控件帧号及坐标

`FState.pas` 初始化时将登录窗口与按钮绑定到 `Prguse.wil` 主 UI 库：

| 控件 | 图像帧 | 逻辑位置 |
|---|---:|---|
| 登录面板 | 174 | (0,0) |
| 注册按钮 | 61 | (447,558) |
| 登录/确认按钮 | 62 | (90,558) |
| 修改密码按钮 | 53 | (268,558) |
| 关闭按钮 | 64 | (613,558) |

服务器选择窗口根据语言分支不同：
- 非 EnglishVersion：面板帧 160，关闭帧 64；服务器按钮帧 161–166，坐标分别为 (134,102)、(236,101)、(87,190)、(280,190)、(134,280)、(236,280)。
- EnglishVersion：面板帧 256，关闭帧 83；服务器按钮使用帧 79，纵向位置 100、145、190、235、280、325，水平位置 65。部分服务器控件默认隐藏，必须结合运行时服务器列表/Visible 状态处理。

### 渲染与调色板

- `ClMain.pas` 初始化图像库后，将 `g_WMainImages.MainPalette` 赋给 `DxDraw.DefColorTable` 与 `DxDraw.ColorTable`，随后 `UpdatePalette`。因此 WIL 帧不能只做 RGB 贴图裁切而忽略其库级调色板；Android 解码结果应把调色板转换为 RGBA，并把索引 0 作为透明色处理。
- 原版登录背景、门动画、角色人物与 UI 控件分属不同图像库。Android 场景资源映射必须显式标注 `libraryId + frameIndex`，禁止把不同 WIL 库的同号帧混为一个索引空间。
- 本节帧号/坐标是源码路径证据；实际十周年素材中帧图是否齐全、外观是否一致，仍需读取本地 `mir2/` 样本确认。



## 登录与选人交互状态机核验（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，文件 `GameOfMir/Client/IntroScn.pas`，重点范围为基础场景事件、登录场景绘制、`TSelectChrScene` 角色选择/创建逻辑。

### 场景事件与控件分工

- `TScene.MouseDown` 的基类实现为空；`TDrawScreen.MouseDown` 将鼠标事件转发给当前场景。这说明不能假设所有登录/选人按钮都由场景手写矩形命中处理。
- 选人场景的操作入口是独立方法：`SelChrSelect1Click`、`SelChrSelect2Click`、`SelChrStartClick`、`SelChrNewChrClick`、`SelChrEraseChrClick`、`SelChrNewOk`、`SelChrNewClose`、`SelChrNewJob`、`SelChrNewm_btSex`。Android 需要保留这些业务动作与状态转移，不应把按钮点击简化成“选中图片即进入游戏”。
- 本轮已核实到这些方法的业务行为，但还没有找到这些方法与 DFM 控件事件的完整绑定证据；命中区域/控件资源帧的最终映射暂列待核验，不把图像边界直接当成触摸热区。

### 两角色槽位与创建面板

- 角色槽位数组固定遍历 0..1，账号最多两个角色；新建角色时优先使用第一个无效槽位。
- 新建第 0 槽时创建面板位置为 (469,63)，新建第 1 槽时为 (87,63)；姓名输入框相对面板偏移 (+63,+79)，是原版独立输入控件，不是绘制在角色背景图片上的文字。
- 创建流程先显示 `DCreateChr`，标记槽位有效并选择该槽，再显示姓名输入框；确认时先关闭面板/输入框并构造 `SendNewChr(LoginId, name, hair, job, sex)` 请求。取消则撤销该槽位有效状态。
- 新角色职业值限定 0..2；性别改变会重新选择该槽位；当前源码中的前/后发型方法为空，确认时发型值实际使用 `1 + Random(5)`，而不是当前注释掉的角色发型值。Android 若要忠实复刻此 commit，不能擅自把空方法补成自定义循环逻辑。
- 删除角色前要求角色有效、已选中且不处于冻结状态，并弹出不可恢复确认；开始游戏要求存在有效且已选中的角色，否则提示先创建角色。

### 角色动画的源码级参数

- 解冻/冻结帧基址：`140 - 80 + Job*40 + Sex*120`；静止人物帧基址：`120 - 80 + Job*40 + Sex*120`。
- 解冻/冻结序列以约 50ms 推进一帧；选中角色的循环动画以约 300ms 推进一帧；解冻效果使用 `ChrSel.wil` 的 `4 + effIndex` 帧，效果帧约 50ms 推进。
- 选中状态、冻结状态、解冻中、冻结中是独立状态字段；应按状态机决定显示哪组帧，不能只用一个 bool 表示“角色已选”。

### 本轮核验边界

已确认场景业务方法、角色槽位状态、创建面板位置/输入框相对位置和动画公式；尚未确认 DFM 事件绑定与所有按钮的实际点击矩形。之前文档中列出的 UI 图片帧和位置只代表 FState 控件初始化信息，不能据此推断鼠标热区完全等于贴图矩形。需要继续追踪实际控件定义、父子窗口坐标和事件绑定。


## 选人/创建角色控件初始化与事件绑定（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/FState.pas`。

### 选人窗口与按钮

- `DSelectChr` 是覆盖整个逻辑屏幕的窗口：Left/Top 为 0，Width/Height 分别为 `SCREENWIDTH/SCREENHEIGHT`。
- 选人按钮图像都来自 `g_WMainImages`：选择槽 1/2 为帧 66/67，开始为 68，创建为 69，删除为 70，退出为 72。
- 在 800×600 分支下，按钮左上角坐标为：
  - 槽 1：`((SCREENWIDTH-800)/2+134, (SCREENHEIGHT-600)/2+424)`
  - 槽 2：`((SCREENWIDTH-800)/2+602, (SCREENHEIGHT-600)/2+424)`
  - 开始：`(+374,+427)`
  - 创建：`(+349,+467)`
  - 删除：`(+349,+505)`
  - 退出：`(+349,+543)`
  这里的括号内偏移是相对 800×600 逻辑画布中心原点的偏移；不是 Android 物理屏幕坐标。

### 创建角色控件

- 创建面板背景取主 UI 帧 73，初始位置按帧图实际宽高在逻辑屏幕居中。
- 职业按钮帧 74/75/76，性别按钮帧 77/78；确认/关闭按钮分别使用帧 51/52。
- 控件局部坐标：战士 (36,139)、法师 (103,139)、道士 (168,139)；男性 (70,211)、女性 (137,211)；确认 (46,273)、关闭 (138,273)。
- 创建面板随后会由 `IntroScn.pas` 的 `MakeNewChar` 根据角色槽位改为 (469,63) 或 (87,63)，因此“Initialize 时居中”是初始布局，不是创建时最终位置。
- 发型左右按钮在该源码路径中设置位置/帧的语句被注释；对应事件回调仍存在，但其场景方法为空。不能误认为十周年该源码已经实现发型切换按钮。

### 事件绑定证据

- `TFrmDlg.DscSelect1Click` 根据 Sender 分派槽位选择、开始、创建、删除、退出到 `SelectChrScene` 对应方法。
- `TFrmDlg.DccCloseClick` 根据 Sender 分派关闭、职业、性别、发型、确认等创建角色动作。
- 因此交互语义的可靠映射应为“控件身份 → 业务回调”，而不是“点击贴图某处后自行猜测业务动作”。
- 本次查到的是 Delphi 控件对象的事件分派和初始化位置；`TDButton` 实际命中矩形、父窗口裁剪、坐标变换细节仍需沿 `DWinCtl.pas` / `DWinMan` 继续追踪，尚不能把图像尺寸直接写成最终触摸热区。

### 对 Android 实现的约束

1. 所有按钮位置先在原版逻辑画布坐标中定义，再统一经过画布缩放/居中变换；绘制和触摸命中必须使用同一套逆变换。
2. 创建面板初始居中与按槽位移动是两个连续布局阶段，不能只实现其中一个。
3. 按钮图像帧、控件坐标、回调目标必须分开保存；按下态绘制还会使用控件的 `Downed` 状态。
4. 以上坐标是 Delphi 控件 Left/Top；没有源码证据时不推断控件 Width/Height，也不将帧图宽高当作触摸热区。


## TDButton 真实命中区域、父子坐标与按下捕获（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/DWinCtl.pas`。

### 控件尺寸和命中规则

- `TDControl.SetImgIndex` 在成功取得帧图时，将控件 `Width/Height` 设置为该帧图的实际宽高；因此按钮命中矩形通常跟随绑定帧图尺寸，但应以运行时成功加载帧图为前提。
- `TDControl.InRange` 先执行左闭右开矩形判断：`Left <= x < Left+Width` 且 `Top <= y < Top+Height`。
- 矩形内还会执行透明像素过滤：若控件设置了 `OnInRealArea`，调用该回调决定是否命中；否则从控件绑定的 `WLib.Images[FaceIndex]` 读取对应像素，像素值 `<= 0` 时判定为透明、不命中。
- 因此最终热区不是简单的矩形，也不能只根据图片外观手工画一个矩形；应复刻“矩形边界 + 透明像素/自定义真实区域”两层规则。

### 按下、移动、抬起

- `TDButton.MouseDown` 命中后设置 `Downed=TRUE` 并捕获鼠标控件（`SetDCapture`）。
- 捕获期间移动会根据 `InRange` 更新 `Downed`，允许手指/鼠标按住后移出按钮再移回。
- `MouseUp` 先释放捕获；只有抬起位置仍通过 `InRange` 时才触发点击声音和 `OnClick`；随后清除 `Downed`。
- Android 触摸实现应采用按下控件捕获模型：DOWN 记录目标控件，MOVE 更新按下态，UP 时重新验证命中才派发回调；不能在 DOWN 时立即执行按钮业务。

### 父子控件坐标

- `SurfaceX/SurfaceY` 将控件局部坐标逐级累加父控件 Left/Top，得到整体绘制坐标。
- `LocalX/LocalY` 反向逐级减去父控件 Left/Top。
- 父控件分发 MouseDown/MouseUp 时，把坐标减去自身 Left/Top 后传给子控件；窗口管理器优先处理 ModalDWindow，其次处理鼠标捕获控件，再按窗口列表顺序寻找可见控件。
- 子控件绘制使用 `SurfaceX/SurfaceY`，而控件自身逻辑位置仍是父窗口局部坐标。创建面板移动后，内部职业/性别/确认按钮应随父窗口一起平移，姓名输入框则由场景代码单独定位。
- 由此可以明确：Android 侧必须把逻辑画布变换与控件树父子局部变换分层处理。绘制路径做局部到全局变换，触摸路径先做画布逆变换，再沿控件树逐级转换。

### Android 触摸复刻检查项

1. 坐标边界使用左闭右开，避免相邻控件边缘重复命中。
2. 先矩形裁定，再执行透明像素/自定义区域判断。
3. DOWN 捕获控件；MOVE 更新按下状态；UP 命中才派发点击。
4. 弹出模态窗口时，触摸不能穿透到底层窗口。
5. 绘制和命中使用同一帧索引、同一父子坐标链及同一逻辑画布变换。
6. 若 Android 使用 RGBA 贴图，需定义与 Delphi 像素值 `<=0` 等价的透明判断，不能仅以颜色接近黑色作为透明判定。

本节命中规则已从控件源码确认；透明像素在十周年素材中的具体 alpha/调色板映射仍需本地素材样本实测。


## 登录、注册、改密窗口控件布局核验（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/FState.pas`。

### 登录窗口
- `DLogIn` 的 Left/Top 为 (0,0)。初始化检查主 UI 帧 174 是否存在，但 `DLogIn.SetImgIndex(...,174)` 被注释；不能断言背景控件自身绑定了帧 174。
- 登录按钮绑定帧 62，位置 (90,558)；注册入口帧 61，位置 (447,558)；修改密码入口帧 53，位置 (268,558)；关闭按钮帧 64，位置 (613,558)。
- 点击事件分别转发到 `LoginScene.OkClick`、`NewClick`、`ChgPwClick` 和关闭主窗体；按钮按下态另有 DirectPaint。
- 登录输入框名称、父子关系、位置和可见状态切换尚未完整核实，不能从按钮坐标反推。

### 注册窗口
- 注册背景绑定主 UI 帧 63，按帧图实际宽高在逻辑屏幕居中。
- 确认按钮帧 51，位置 (305,530)；取消帧 52，位置 (445,530)；关闭帧 83，位置 (587,33)。
- 注册背景 DirectPaint 除背景外还绘制帮助/校验提示文字，坐标使用屏幕中心偏移表达式。
- 确认和关闭事件分别调用 `LoginScene.NewAccountOk`、`LoginScene.NewAccountClose`。取消按钮完整事件绑定仍需继续核实。

### 修改密码窗口
- 背景绑定主 UI 帧 50，按实际宽高居中。
- 确认按钮帧 361，局部位置 (81,141)；取消按钮帧 365，局部位置 (160,141)。
- 事件分派根据 Sender 区分确认/取消，调用 `LoginScene.ChgpwOk` 与 `LoginScene.ChgpwCancel`。
- 登录入口帧 53 与改密面板背景帧 50 是不同控件。

以上坐标来自 `TFrmDlg.Initialize` 的 Left/Top 赋值。注册/改密按钮坐标为父窗口局部坐标；登录输入框布局和帧 174 的实际绘制者仍待追踪。


## 登录/注册/改密输入框与焦点状态核验（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/IntroScn.pas` 的 `TLoginScene.Create`、`ChangeLoginState`、键盘事件与提交方法。

### 登录输入框
- 账号框 `m_EdId`、密码框 `m_EdPasswd` 都是独立 VCL `TEdit`，Parent 为 `FrmMain`，不是 DLogin 子控件；初始隐藏，Tag=10，无边框、黑底白字、最大长度 10，密码框使用 `*`。
- 在登录场景初始化时，账号框坐标 (255,511)，密码框 (495,511)，两者尺寸均为 112×19。
- 首次绘制登录场景时显示两个输入框并把焦点给账号框。
- 账号框回车：账号转小写，非空则焦点转密码框。
- 密码框回车：把账号转小写，密码原样读取；两者非空才调用 `SendLogin`，随后清空并隐藏两个框。密码输入会把 `~` 和单引号替换为下划线。
- 登录失败回调 `PassWdFail` 会重新显示账号/密码框并聚焦账号框。

### 注册/资料补全输入框
这些输入框同样直接 Parent 到 `FrmMain`，不属于 `DNewAccount` 的子控件。坐标由 `nx=SCREENWIDTH div 2-320`、`ny=SCREENHEIGHT div 2-238` 计算；800×600 时 nx=80、ny=62。

| 字段 | Left | Top | 宽×高 | 最大长度 |
|---|---:|---:|---:|---:|
| 账号 | 166 | 153 | 104×13 | 10 |
| 密码 | 166 | 180 | 104×13 | 10 |
| 确认密码 | 166 | 211 | 104×12 | 10 |
| 姓名 | 166 | 252 | 105×13 | 20 |
| 身份证号 | 166 | 269 | 105×13 | 14 |
| 生日 | 166 | 279 | 105×13 | 10 |
| 问题1 | 343 | 180 | 124×13 | 20 |
| 答案1 | 343 | 211 | 124×12 | 12 |
| 问题2 | 343 | 252 | 124×13 | 20 |
| 答案2 | 343 | 280 | 124×13 | 12 |
| 电话 | 343 | 347 | 124×13 | 14 |
| 手机 | 343 | 377 | 124×12 | 13 |
| 邮箱 | 343 | 430 | 124×13 | 40 |

- 所有注册字段初始隐藏、Tag=11；键盘回车按账号→密码→确认→姓名→证件号→生日→问题1→答案1→问题2→答案2→电话→手机→邮箱顺序转焦点。
- 注册确认会执行账号长度、密码长度、两次密码一致、生日、问题/答案/姓名等必填校验；非英文版本还校验证件号。不是只要点击确认就发包。
- 注册成功请求构造 `TUserEntry` 与 `TUserEntryAdd` 两个数据结构，分别承载基础资料与第二问题/答案、生日、手机等附加资料。

### 改密输入框
改密输入框 Parent 同样是 `FrmMain`，Tag=12，初始隐藏。坐标由 `nx=SCREENWIDTH div 2-210`、`ny=SCREENHEIGHT div 2-150` 计算；800×600 时 nx=190、ny=150。

| 字段 | Left | Top | 宽×高 | 最大长度 |
|---|---:|---:|---:|---:|
| 账号 | 381 | 242 | 104×13 | 10 |
| 当前密码 | 381 | 269 | 104×13 | 10 |
| 新密码 | 381 | 295 | 104×13 | 10 |
| 确认新密码 | 381 | 322 | 104×13 | 10 |

后三项使用密码掩码。回车焦点顺序为账号→当前密码→新密码→确认新密码→账号。确认时先比较新密码与确认值；相同才调用 `SendChgPw(uid, oldPassword, newPassword)`，随后回到登录状态。

### 输入框可见性是独立状态机
- `ChangeLoginState` 按 Tag 分组统一切换输入框：登录状态只显示 Tag=10；注册/资料补全只显示 Tag=11；改密只显示 Tag=12；关闭状态全部隐藏。
- 每次切换会清空这些输入框的 Text；注册资料补全模式会禁用账号框，并在焦点初始化时转到可用的确认框。
- 对 Android 的直接约束：这些 Edit 控件必须覆盖在自绘画布之上并使用同一逻辑坐标变换；它们不应被错误地嵌进背景贴图控件坐标系。切换表单状态时按 Tag 等价分组清空/隐藏/显示，并恢复正确焦点链。
- 本节位置是按源码公式在 800×600 逻辑分辨率下代入计算所得；非 800×600 画布应按公式重新计算，而不是硬编码上述数值。


## 登录场景绘制与服务端响应状态转换核验（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`IntroScn.pas`、`ClMain.pas`。

### 登录场景的实际背景绘制者
- 登录场景 `TLoginScene.PlayScene` 在每帧绘制登录背景：非自定义素材库分支取 `g_WChrSelImages.Images[102-80]`，即索引 22；自定义素材库分支取 `g_WMainImages.Images[83]`。
- 登录门动画从帧索引 103 开始（自定义素材库分支使用主库索引 84 起），每约 300ms 推进一帧，最多 10 帧；绘制位置为画布中心偏移 (+252,+106)。
- 动画完成并触发淡出后，清理两个图像库缓存并切换到 `stSelectChr`。
- 因此登录背景并非前文提到的 DLogin 控件帧 174；DLogin.SetImgIndex(174) 注释代码不能作为背景绘制证据。真正场景背景由 PlayScene 直接绘制。

### 登录状态初始化
- `OpenScene` 设置账号框 (255,511,112,19)、密码框 (495,511,112,19)，两者先隐藏；显示 DLogin，隐藏 DNewAccount，并重置开门动画。
- `PlayScene` 首次绘制时显示账号和密码输入框并将焦点给账号框。
- `CloseScene` 隐藏两个登录输入框和 DLogin，并停止声音。
- 登录连接成功回调把场景切换到 `stLogin`；连接选择角色服务器成功则调用 `OpenLoginDoor` 并启动等待计时器。

### 登录/注册/改密的服务端响应处理
- `SM_PASSWD_FAIL`：按错误码显示对应提示，随后调用 `LoginScene.PassWdFail`，重新显示账号/密码框并聚焦账号。
- `SM_NEEDUPDATE_ACCOUNT`：调用 `ClientGetNeedUpdateAccount`，解码 `TUserEntry` 后进入资料补全表单；账号字段被禁用，已有资料被回填。
- `SM_UPDATEID_SUCCESS`：显示成功提示并继续进入选服；`SM_UPDATEID_FAIL` 也显示提示后调用选服流程。
- `SM_PASSOK_SELECTSERVER`：解析服务器列表。列表数量取 `min(6,msg.Series)`，body 解码后按“服务器名/状态/”成对读取。
- `SM_SELECTSERVER_OK`：解析服务端返回的网关地址、端口及会话信息，并进入连接选人服务器的后续流程。
- `SM_QUERYCHR`：解码角色列表并刷新两个角色槽；角色列表字段顺序为名称/职业/发型/等级/性别，名称前缀 `*` 表示选中。
- `SM_STARTPLAY`：解析游戏服务器地址和端口，关闭登录服务器连接并建立 RunGate 连接；连接成功后切换到登录公告/游戏加载流程。
- 注册成功 `SM_NEWID_SUCCESS` 只显示成功提示；账号重复 `SM_NEWID_FAIL` 错误码 0 会调用 `NewIdRetry(FALSE)` 回填之前输入资料；其他失败码显示错误提示。
- 改密成功/失败分别显示提示；改密请求由客户端将账号、旧密码、新密码以 TAB 分隔后编码发送。

### Android 状态机实现约束
- 应把“登录表单状态”“登录场景开门动画”“网络连接阶段”“服务器选择”“角色选择”分开建模，不能把所有流程压成一个 login boolean。
- 账号/密码输入框的显示与焦点恢复由网络响应驱动：密码错误回到登录输入态；资料不全转资料补全；密码通过进入选服；选服成功进入选人服务器；角色选择成功才连接游戏网关。
- 服务器列表最多显示/读取 6 项，这是该源码响应处理的明确上限；不要从服务端返回数量无限创建 UI 项。
- 本节核验的是固定 Delphi 源码行为；没有声称本地十周年素材帧索引已在设备上验证。


## 选服窗口布局、状态显示与点击流程核验（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/FState.pas`、`ClMain.pas`。

### 选服窗口背景与按钮
- 非英文分支：背景帧 160，按实际帧图宽高居中；关闭按钮帧 64，位置 (448,33)。
- 英文/中文分支：背景帧 256，按实际帧图宽高居中；关闭按钮帧 83，位置 (245,31)。
- 非英文分支六个服务器按钮分别使用帧 161..166，位置依次为 (134,102)、(236,101)、(87,190)、(280,190)、(134,280)、(236,280)。
- 英文/中文分支六个服务器按钮均使用帧 79，Left 均为 65，Top 分别为 100、145、190、235、280、325；初始化时六个按钮均隐藏。
- 选服背景的 DirectPaint 回调当前为空；服务器名称/状态文字由服务器按钮的 DirectPaint 绘制，不能把文字误认为背景贴图内容。

### 列表项显示规则
- 服务器按钮与 `g_ServerList` 按索引 0..5 对应；服务端列表解析最多保留 6 项。
- 每个按钮绘制服务器名和状态后缀，状态码映射：
  - 0：维护，深灰；
  - 1：空闲，亮绿；
  - 2：良好，绿；
  - 3：繁忙，栗色；
  - 4：满员，红色；
  - 其他值：保持默认黄色，不添加已定义状态后缀。
- 文字按按钮帧宽高居中，字体 11、粗体；按钮按下时文字偏移 (+2,+2)。按钮底图按 Downed 在 FaceIndex / FaceIndex+1 间切换。
- 显示窗口时按服务器数量调整可见按钮：1 项只显示第 1 项并将 Top 改为 204；2 项显示前两项并将 Top 改为 190/235；3..6 项显示相应数量；其他数量分支默认显示六个按钮。实际客户端解析层已限制最多 6 项。

### 点击和关闭
- 点击第 N 个按钮取 `g_ServerList[N-1]` 的服务器名，写入 `g_sServerMiniName`，发送 `CM_SELECTSERVER`（body 为编码后的服务器名），隐藏选服窗口，并写入 `g_sServerName`。
- 测试宏 `BO_FOR_TEST` 开启时，选服名称会被替换成固定体验区名称；正常复刻不能无条件套用该测试分支。
- 关闭按钮隐藏选服窗口并关闭主客户端，不是返回登录表单。
- `SM_SELECTSERVER_OK` 后客户端解析网关地址、端口和 SessionID，并继续选人服务器连接流程；选服窗口本身不直接连接 RunGate。

### 实现注意
- 英文/中文与非英文分支使用不同背景帧、关闭帧和按钮帧/坐标；必须保留分支，不可混用。
- 状态文字是 DirectPaint 动态绘制层，颜色、状态后缀、按下偏移都要独立复刻。
- 服务器项数量为 0 时源码进入默认显示六按钮分支，但点击处理仍需确保索引有效；Android 应避免对空列表开放可点按钮。
- 本节为固定源码核验，具体帧图尺寸、文字字体度量和颜色映射在本地十周年素材上仍需实测。


## 选服成功后的选人网关连接与断线行为（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/ClMain.pas`、`IntroScn.pas`。

### 选服成功响应
- `ClientGetPasswdSuccess` 对 `SM_SELECTSERVER_OK` body 执行 `DecodeString`，依次解析网关地址、端口、Certification（以 `/` 分隔）；Certification 转整数保存。
- 普通模式先关闭当前登录服务器 socket，清空 Host/Port，调用 `WaitAndPass(500)`，再设置 `g_ConnectionStep=cnsSelChr`，用返回的地址/端口重新连接选人服务器。
- 一键模式不重建 socket：若当前 socket 已连接，发送 `$S<address>/<port>%` 切换目标；等待 500ms 后设置 `cnsSelChr`，直接打开登录门动画并启用选人等待计时器。
- 普通模式连接成功后由 `CSocketConnect` 的 `cnsSelChr` 分支打开登录门动画并启用 `SelChrWaitTimer`。
- 登录门动画结束后才切换 `stSelectChr`。因此选人 UI 出现有“网关连接成功→开门动画→淡出/场景切换”顺序，不是收到选服成功包就立即显示角色界面。

### 游戏网关连接
- 收到 `SM_STARTPLAY` 后 `ClientGetStartPlay` 解码地址/端口。
- 普通模式关闭选人服务器 socket、清空 Host/Port、等待 500ms，设置 `g_ConnectionStep=cnsPlay`，再连接 RunGate。
- 一键模式复用当前连接并发送 `$R<address>/<port>%`，清理聊天板/背包显示状态，切到 `stLoginNotice`，等待后发送 RunLogin。
- RunGate socket 连接成功时，普通模式清理背包和聊天板、切换登录公告场景（服务器切换时走另一套清理逻辑），然后发送 `SendRunLogin`。
- `SM_STARTFAIL` 显示服务器满员提示并回到选服窗口；`SM_QUERYCHR_FAIL` 关闭客户端；`SM_VERSION_FAIL` 显示版本不一致提示并退出当前响应处理。

### 连接错误与断开
- `CSocketError` 将 ErrorCode 置零并关闭 socket。
- `CSocketDisconnect` 清除 `g_boServerConnected`。若当前仍处于登录连接阶段且尚未发送登录请求，则显示网络异常并关闭客户端。
- 若标记为软关闭，则清除软关闭标志并启动 `tcReSelConnect` 重连命令。
- 源码中这里没有统一的“所有阶段断线都回登录表单”行为；各阶段恢复由连接步骤、软关闭标志和命令计时器分别处理。Android 不能擅自把断线一律回退到登录页。
- `CSocketRead` 收到数据若含 `*`，会剔除一个流控字符并立即回送 `*`，其余数据追加到 `SocStr`；消息拆包在后续处理链完成。

### 复刻约束
- 将 `cnsLogin`、`cnsSelChr`、`cnsReSelChr`、`cnsPlay` 作为独立连接阶段；socket 生命周期与场景生命周期分开管理。
- 普通模式的 500ms 间隔是源码明确行为；一键模式的 `$S` / `$R` 控制帧属于特定复用连接分支，不能当成普通客户端必发协议。
- 开门动画和场景切换要由连接成功事件触发；不能在收到 `SM_SELECTSERVER_OK` 时提前直接切换角色选择。
- 本节是源码路径核验，不代表 Android 网络层已实现，也不代表已在真实服务器上联机测试。


## 选人查询时机、角色槽解析与首次进入地图（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/ClMain.pas`、`MapUnit.pas`、`IntroScn.pas`。

### 选人查询时机
- 普通连接流程：选人服务器 socket 的 `CSocketConnect` 分支触发登录门动画并启用 `SelChrWaitTimer`；计时器触发时先禁用自身，再调用 `SendQueryChr`。因此角色查询并非在 socket connect 回调里立即发出，而是在等待计时器到期后发送。
- `SendQueryChr` 发送 `CM_QUERYCHR`，附加体为 `EncodeString(LoginId + '/' + IntToStr(Certification))`。
- 一键模式的选服成功路径也启用同一个等待计时器；重新连接角色服务器的一键模式则将命令计时器切换为 1ms 后触发 `tcFastQueryChr`，最终同样调用 `SendQueryChr`。
- 普通软断线重连：`tcReSelConnect` 先重置游戏变量、切回 `stSelectChr`、设置 `cnsReSelChr` 并重新连接选人服务器；重连成功后启动快速查询命令。Android 应区分首次选人等待与重连后的快速查询。

### 角色列表解析
- 收到 `SM_QUERYCHR` 后调用 `ClientGetReceiveChrs`，先清空两个角色槽，再解码 body。
- 固定循环处理两个槽位，每个角色字段顺序为：名称、职业、发型、等级、性别，以 `/` 分隔。
- 仅当名称、等级、性别均非空时才将角色加入槽位；名称首字符为 `*` 表示服务器记录的已选角色，解析时去掉星号。
- 角色加入时填充 Name/Job/Hair/Level/Sex；槽位 0 有效则先占槽 0，否则占槽 1，最多两个角色。
- 当前实现每轮解析后都会根据局部 `select` 值更新两个槽的冻结/选中状态；未发现星号时默认槽 0 解冻并选中，槽 1 冻结未选。
- `ClearChrs` 默认初始化槽 0 为可解冻/选中、槽 1 为冻结/未选，并清空两个名字。收到角色列表后再按服务端结果覆盖状态。
- 新建/删除成功响应都会重新调用 `SendQueryChr`，刷新列表；不是在客户端本地直接增删后即视为服务器状态。

### 首次进入游戏与场景切换
- 角色选择后 `SendSelChr` 设置 `CharName`，发送 `CM_SELCHR`，body 为编码后的 `LoginId/角色名`。
- 收到 `SM_STARTPLAY` 后解析 RunGate 地址和端口，普通模式断开选人 socket、等待 500ms，再建立 RunGate 连接。
- RunGate 连接成功后发送 `SendRunLogin`；其实际登录字符串格式为 `**<LoginId>/<CharName>/<Certification>/<CLIENT_VERSION_NUMBER>/<RUNLOGINCODE>`，整体再经 `EncodeString` 编码发送。
- 真正进入游戏场景的触发点是收到 `SM_LOGON`，不是收到 `SM_STARTPLAY` 或 RunGate socket connect：客户端解码 `TMessageBodyWL`，向 PlayScene 入队 `SM_LOGON`，随后切换 `stPlayGame` 并请求背包物品列表。
- 收到 `SM_NEWMAP` 时客户端清空地图标题并将坐标、黑暗等级、地图名转交给 PlayScene 的消息队列；地图切换期间若角色仍在移动，则暂存 `SM_CHANGEMAP`，待动作完成再清理掉落物/对象、重置角色地图设置并转交地图切换消息。

### Delphi MAP 文件读取规则（继续核实）
- `TMapHeader` 为 packed record：宽、高各 Word，标题 String[16]，日期 TDateTime，Reserved 23 字节；按字段大小计算总长 52 bytes。注释中 Reserved 的字节数写 20，与声明 23 不一致，读取代码实际使用 `SizeOf(TMapHeader)`，故 Android 必须以固定源码结构及样本验证，不可照抄注释。
- `TMapInfo` 为 packed record：背景/中景/前景图索引各 Word，随后门索引、门偏移、动画帧、动画间隔、区域、光照各 Byte，总长 12 bytes。
- 地图数据按 X 列存储，每列包含 Height 个 `TMapInfo`；读取某列局部 Y 段时 seek 到 `SizeOf(TMapHeader) + (SizeOf(TMapInfo)*Height*X) + (SizeOf(TMapInfo)*TopY)`。
- `LoadMapArr` 按当前逻辑坐标周围约 3×3 个 `LOGICALMAPUNIT` 区域加载，`LOGICALMAPUNIT=40`；缓存数组先清零，再逐列 seek/read。
- `UpdateMapPos` 将像素坐标除以 40 得到逻辑坐标，块左上角按 `max(0,(cell-1)*40)` 计算；坐标块变化时刷新 map array。
- `LoadMap` 设置地图名、重置缓存坐标、关闭分段模式，再调用 `UpdateMapPos`。当前 `UpdateMapSeg` 为空，源码此路径没有实现分段地图读取。
- 需继续核对：边界列/行读取长度、文件短读处理、地图头样本、三个图层索引的渲染语义、门/动画/区域/光照字段消费点，以及地图切换后的实际绘制时序。

### 实现约束
- 角色列表以服务端返回为权威；新建/删除成功后重新查询。
- “进入游戏”分成角色选择请求、RunGate 连接、RunLogin 认证、收到 `SM_LOGON` 四步；只有最后一步才切换主游戏场景。
- 地图数据坐标是 40 像素逻辑单元，不要与渲染用的 48×32 地图格尺寸混为一谈；两个常量承担不同语义。
- 上述 MAP 结构和读取方式仍需用户本地十周年 `mir2/map` 样本核验，未声称已完成本地文件兼容性测试。


## 地图通行判定、门状态与三层地图渲染顺序（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/MapUnit.pas`、`PlayScn.pas`。

### 通行判定
- 地图数组索引通过 `cx = worldX - m_nBlockLeft`、`cy = worldY - m_nBlockTop` 转为当前缓存窗口局部坐标。
- `CanMove` 默认返回 False；局部坐标为负时直接返回。可通行条件是背景图索引 `wBkImg` 与前景图索引 `wFrImg` 的最高位（`$8000`）均为 0。
- 若目标格标记了门（`btDoorIndex & $80`），还要求 `btDoorOffset & $80` 非零，即门处于打开状态。
- `CanFly` 只检查前景图索引最高位，并同样检查门的打开标志；不检查背景图最高位。
- `MarkCanWalk` 仅修改当前缓存格的 `wFrImg` 最高位：可走清位，不可走置位。
- `GetDoor` 返回门索引低 7 位；非门返回 0。源码中它与 `IsDoorOpen` 未像 CanMove/OpenDoor 一样先检查局部坐标非负，Android 复刻应进行边界保护，避免越界读取；这是移植安全加固，不应改变有效坐标语义。
- `OpenDoor` 按目标门索引，在局部坐标周围约 ±10 格范围内，将同编号门格的 `btDoorOffset` 最高位置 1。
- `CloseDoor` 按目标门索引，在局部坐标 x/y 各自 -8..+10 的范围内，将同编号门格的 `btDoorOffset` 最高位清零。
- 原函数对 OpenDoor/CloseDoor 的循环数组边界检查不完整；Android 必须安全裁剪到数组边界，同时保留门编号匹配和开关位语义。

### 背景/中景渲染
- `TPlayScene.DrawTileMap` 先清空地图缓存 Surface；若 `g_boDrawTileMap` 关闭则停止绘制。
- 背景层读取 `wBkImg & $7FFF`，只在局部 i、j 均为偶数的格子绘制，索引减 1 后从 `g_WTilesImages` 取图，按 48×32 的 `UNITX/UNITY` 步进铺设。
- 中景层读取 `wMidImg`，索引减 1 后从 `g_WSmTilesImages` 取图，按同一 48×32 步进绘制并启用透明混合。
- 背景和中景的绘制窗口围绕 `Map.m_ClientRect` 扩展，局部缓存边界为 `LOGICALMAPUNIT*3`；不是把完整 MAP 文件一次性铺满屏幕。
- 地图 Surface 再按主角 ShiftX/ShiftY 和固定偏移合成到对象 Surface。

### 前景对象与排序
- 前景图索引取 `wFrImg & $7FFF`，逐行 j、逐列 i 遍历，绘制坐标每格增加 48×32。
- `btAniFrame` 最高位表示混合动画标记，低 7 位作为动画帧参数；`btAniTick` 参与动画周期计算。帧偏移为 `(m_nAniCount mod (ani + ani*anitick)) div (1+anitick)`。
- 门打开时，若门编号低 7 位大于 0，额外把 `btDoorOffset` 低 7 位加入前景帧索引。
- 前景索引最终减 1；`btArea` 作为对象资源分区传给 `GetObjs` / `GetObjsEx`。
- 普通 48×32 对象与长宽不同的对象走不同绘制分支；混合动画使用 `GetObjsEx` 取得偏移和尺寸，再走 `DrawBlend`。长对象按其高度/返回偏移修正 Y，不能统一固定贴到格子左上角。
- 前景逐行绘制时，在对应行依次插入地面事件、掉落物、角色、飞行效果；角色排序行由 `actor.m_nRy - blockTop - actor.m_nDownDrawLevel` 决定。
- 地面魔法效果在前景对象循环前单独绘制；地图雾/光照在对象行绘制后叠加；主角、焦点角色和魔法目标随后按独立分支绘制。不可把所有对象按简单 Y 排序后一次性画完。

### 坐标语义提醒
- 地图世界逻辑坐标单位为 40（`LOGICALMAPUNIT`）；地图格渲染步进为 48×32（`UNITX/UNITY`）。它们不是同一套坐标单位。
- `wBkImg`、`wMidImg`、`wFrImg` 的图像索引以 1 为起始，0 表示不绘制；Android 取帧时需要减 1，并保留最高位的通行标志语义。
- 上述通行与渲染逻辑来自固定 Delphi 源码；具体资源分区、帧内容、动画效果和透明混合仍需本地十周年素材实测。


## 地图缓存读取边界、视口范围与场景消息时序（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/MapUnit.pas`、`PlayScn.pas`、`ClMain.pas`。

### MAP 缓存读取细节
- `LoadMapArr` 每次先将整个 `m_MArr` 清零，再打开 `<mapBase><mapName>.map` 并读取 `TMapHeader`。
- 缓存窗口的起始 X/Y 为 `(center-1)*40`，结束边界为 `(center+2)*40`（结束值不包含）；负起点裁为 0，Y 结束值裁到地图高度。
- 每个 X 列的字节跨度为 `SizeOf(TMapInfo)*Header.wHeight`；每列从 `headerSize + columnStride*X + recordSize*topY` seek，再连续读取该列的 Y 记录。
- 源码将 X 结束值设为 `nRx=(nCurrX+2)*40`，但只检查每次列读取的 X 是否小于 Header.wWidth；未将 nRx 显式裁剪到地图宽度。Y 起点只裁负值，Y 结束裁高度。
- 每次 `FileRead` 的返回字节数没有在此函数中核验；短文件、错误头、异常宽高或文件中途截断时，剩余数组因预先清零而呈现空记录，但不能据此认为源码做了完整损坏文件检测。
- Android 端应在读取前校验文件至少包含头部、宽高合理、计算偏移使用 64 位防溢出、每列读取长度不超过缓存容量及文件剩余长度；读取不足应明确记录素材损坏，不能静默当作有效空地图。
- 原版对边缘数据的窗口行为需与合法样本对照：尤其 X 末端未裁剪、Y 边界截断、MAP header 真实大小和实际地图维度。

### 视口与地图 Surface
- 800 模式视口以主角逻辑格坐标为中心：Left/Top = 主角坐标 - 9，Right = +9，Bottom = +8；1024 模式范围为 -12 至 +12/+15。
- 每帧先调用 `Map.UpdateMapPos(g_MySelf.m_nRx, g_MySelf.m_nRy)`，再清空对象 Surface、绘制地图缓存 Surface，最后按主角 ShiftX/ShiftY 和固定偏移把地图 Surface 合成到对象 Surface。
- 地图缓存 Surface 与对象 Surface 分离；视口滚动时由 `DrawTileMap` 检查 ClientRect 是否变化，变化后才重绘 tile map。
- 地图缓存中背景层从 `wBkImg` 读取偶数格位置，中景层从 `wMidImg` 读取并透明绘制；前景对象不是放入静态地图 Surface，而是在对象 Surface 的逐行绘制阶段处理。
- 视口坐标、缓存数组局部坐标、世界地图格坐标及屏幕像素坐标需分层保存；不能用同一个 x/y 值在不同坐标系间直接运算。

### 地图切换与新地图出生位置
- 收到 `SM_NEWMAP` 时，网络处理层清空地图标题，解码 map name，并将 `Param/Tag/Series` 作为 X/Y/黑暗等级交给 PlayScene 消息队列。
- `TPlayScene.SendMsg(SM_NEWMAP)` 调用 `Map.LoadMap(mapName,x,y)`，设置黑暗等级；若小地图开启则重置小地图索引并请求小地图数据。
- 对 `SM_NEWMAP`，若主角对象已存在，会将 CurrX/CurrY 和 Rx/Ry 都重设为服务器提供的 X/Y，然后从旧 actor 列表移除，等待后续登录消息重新建立/关联主角。
- 收到 `SM_LOGON` 时，网络处理层解码 `TMessageBodyWL`，将角色 ID、X/Y、方向、外观/状态交给 PlayScene；随后切换 `stPlayGame` 并请求背包物品列表。
- 因此新地图位置由 `SM_NEWMAP` 的坐标更新，正式主角对象由 `SM_LOGON` 创建/关联；不能仅凭地图消息就判定游戏场景初始化完成。
- 若收到 `SM_CHANGEMAP` 时角色仍在移动，客户端暂存消息及解码后的地图名，启动 `WaitMsgTimer`，待移动状态允许后再处理切图。网络层也会在服务器切换期间阻止部分地图对象绘制。

### 移植实现要求
- 采用有边界的 MAP 列读取器：明确处理文件头、维度、X/Y 裁剪、短读、整型溢出和缓存容量；为正常地图、四边边缘地图、截断文件分别建立测试。
- 保留两个独立 Surface/渲染阶段：静态 tile map cache（背景/中景）和逐行对象合成（前景、事件、掉落物、角色、飞行效果、光照/特效）。
- 保留 800/1024 视口分支的原版范围；Android 逻辑画布尺寸变化不能偷偷改变地图格单位。
- 场景状态机必须等到 `SM_LOGON` 才将正式游戏场景标记为已登录；`SM_NEWMAP` 只更新地图和出生坐标上下文。
- 本节是源码路径核验和移植风险记录，尚未对用户本地 `mir2/map` 样本进行扫描或二进制验证。


## 前景双阶段绘制、碰撞移动与小地图行为（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/PlayScn.pas`、`MapUnit.pas`、`ClMain.pas`。

### 前景不是单次 Y 排序绘制
- 前景绘制存在两个遍历阶段，均按视口行 j、列 i 遍历当前地图缓存。
- 第一阶段只绘制尺寸恰为 48×32 的普通前景对象（`GetObjs(area,index)`）；非 48×32 对象留给后续阶段。该阶段结束后绘制地面魔法效果。
- 第二阶段重新遍历前景：非混合对象只绘制尺寸不等于 48×32 的长/大型对象；混合对象走 `GetObjsEx(area,index,ax,ay)` 与 `DrawBlend`，并使用资源返回偏移修正位置。
- 随后在逐行阶段按顺序插入地面事件、掉落物、角色和飞行效果；角色绘制行使用 `Ry - blockTop - DownDrawLevel`。
- 该结构意味着普通格子对象先于地面魔法/逐行角色层绘制，而大型前景对象在后续行遍历中绘制；不能把所有前景帧合并为一个“格子贴图层”。
- 前景动画由 `btAniFrame` 高位决定是否混合，低 7 位和 `btAniTick` 共同计算帧偏移；门打开时再叠加 `btDoorOffset` 的低 7 位帧偏移。
- `btArea` 原样传给 `GetObjs` / `GetObjsEx`，说明它是前景资源选择的重要分区参数。当前已核实调用点和参数传递，但尚未定位其底层资源库映射表，不能臆造 area 到具体 WIL 库的对应关系。

### 碰撞与行走路径
- `TPlayScene.CanWalk(x,y)` 先调用 `Map.CanMove`，再调用 `CrashMan`；占格角色条件为可见、占位、未死亡且 CurrX/CurrY 与目标格相同。
- `CanWalkEx` 使用另一套 `CrashManEx`，允许按配置跳过玩家、商人或怪物占位检查（`g_boCanRunHuman`、`g_boCanRunNpc`、`g_boCanRunMon`）。
- `CanRun` 先检查朝目标方向的下一格和最终目标格均可通行，再进行 `CanWalkEx` 占位判断；因此跑步并非只检查终点。
- 自动寻路/方向移动在目标格不可走时，会尝试方向偏移格（`PrivDir`、`NextDir`）并再次检查地图通行；仍不可走时可能触发门动作检查或转向，而不是盲目发送移动。
- 用户点击场景时，客户端把屏幕坐标转换为地图坐标；攻击目标选择、目标格和挖矿等交互共用该坐标转换入口。Android 必须先逆变换逻辑画布/摄像机，再映射世界格坐标，不能直接用设备像素作为地图坐标。
- 移动请求最终通过角色消息发送；地图碰撞是客户端预测/操作限制的一部分，服务器仍会通过移动消息校正权威位置。完整移动消息节奏、服务端校验及走跑速度仍需单独追踪。

### 小地图
- 原版小地图缩放常量为 4；格子像素比例由 `UNITX/4` 与 `UNITY/4` 得出。
- 小地图先绘制背景层，再绘制中景层，最后绘制前景对象；背景层仍只处理偶数逻辑格，前景层使用 `btArea` 调用 `GetObjs`。
- 小地图跳过混合动画对象；前景对象按实际图片高度修正 Y 位置，并受小地图绘制区域高度限制。
- 小地图采样窗口围绕主角当前缓存坐标计算，范围约为左右/上下各 22 个逻辑格（并对数组范围裁剪），不是整张地图全量渲染。
- 该小地图行为可作为后续实现的独立验收项，但不能替代主场景的全尺寸图层绘制。

### 待核实边界
- `GetObjs` / `GetObjsEx` 的具体 area→素材库映射、帧号基准、帧缓存与透明混合实现仍未从当前已检查的调用单元中确认；继续沿函数定义与资源库初始化追踪。
- `CanMove`、`CrashMan` 已确认客户端目标格判断；服务器端移动合法性、跑步步长、速度计时、服务端回包校正仍需追踪。
- 真实地图的门格、前景大型对象、动画和 btArea 分区必须用用户本地十周年 `mir2/map` 与 `mir2/data` 样本核对。


## 地图对象素材分区、按需加载与移动节奏（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/MShare.pas`、`PlayScn.pas`、`ClMain.pas`。

### btArea 到素材库的真实映射

- `MShare.pas` 声明 `g_WObjectArr: array[0..14] of TWMImages`，地图对象库不是一个全局单库，而是按 `nUnit` 分区的 15 个槽位。
- `GetObjs(nUnit,nIdx)` 与 `GetObjsEx(nUnit,nIdx,px,py)` 都先检查分区范围；不在 `0..14` 时回退到分区 0。
- 对应槽位尚未创建时，函数按需检查文件是否存在，再创建 `TWMImages`，绑定 DirectDraw，设置文件名和 `ltUseCache`，调用 `Initialize`；之后从该库取指定帧。
- 分区 0 使用 `OBJECTIMAGEFILE`；分区 1..14 使用 `format(OBJECTIMAGEFILE1,[nUnit+1])`。因此分区编号到文件名存在 +1 转换，不能直接把 area 数值当成文件序号。
- `GetObjs` 返回 `Images[nIdx]`；`GetObjsEx` 返回 `GetCachedImage(nIdx,px,py)`，后者额外取得图像绘制偏移。两条路径不可合并成不带偏移的统一帧访问。
- 这已经确认 `btArea` 的实际作用：它选择地图对象 WIL 库分区；不是图像帧号，也不是地图图层号。具体各分区实际文件名仍须结合 `Share.pas` 常量与本地文件目录确认。
- 文件缺失时原函数直接返回 nil；Android 应保留“资源缺失可定位”的错误信息，不得静默换用别的分区或网络下载替代素材。

### 怪物素材库按需分区（相邻发现）

- `MShare.pas` 的 `GetMonImg(nAppr)`：当外观编号小于 1000 时，分区号为 `nAppr div 10`；大于等于 1000 时分区号直接使用 `nAppr`。
- 分区超出 `g_WMonImagesArr[0..9999]` 时回退到 0。
- 默认怪物文件名由 `MONIMAGEFILE` 和 `nUnit+1` 格式化；分区 80 改用龙素材文件，90 改用效果素材文件，编号大于等于 1000 则走 `MONIMAGEFILEEX`。
- 怪物库同样在首次访问时创建 `TWMImages` 并使用 `ltUseCache`；`GetMonAction(nAppr)` 另行读取对应怪物动作数据文件，动作元数据和图像帧不是同一文件。
- 该逻辑证明角色/怪物外观编号不是直接 WIL 帧号；Android 端需要保留外观编号到素材库分区的映射步骤。

### 移动、跑步与动画时钟

- `TPlayScene` 的角色移动处理以约 100ms 为一个移动 tick；每个 tick 将 `m_nMoveStepCount` 在 0 与 1 之间切换，并调用 Actor.Move 推进动作。这个值是客户端动画/动作推进节奏，不应直接等同于网络包发送频率。
- 地图动画计数器约每 50ms 增加一次，供 `btAniFrame` / `btAniTick` 计算前景动画帧偏移。
- `ProcessActionMessages` 在有目标坐标、动作允许且服务端允许下一动作时才处理移动；方向由 `GetNextDirection` 计算，动作锁由 `IsUnLockAction(CM_WALK/CM_RUN/CM_HORSERUN,dir)` 检查。
- 普通行走每次通过 `GetNextPosXY` 计算下一格，先用 `PlayScene.CanWalk` 检查地图和角色占位；失败时会尝试开门动作，或按 `PrivDir` / `NextDir` 偏转到邻近方向，仍失败则转向或结束当前目标。
- 普通跑步需目标距离至少 2 格，并由 `GetNextRunXY` 计算跑步目标；若 `PlayScene.CanRun` 失败，源码会退回行走分支重试，而不是把跑步目标强行发送。
- 骑马跑步是单独的 `CM_HORSERUN` 分支：要求骑乘状态、目标距离至少 3 格、动作可解锁，并通过 `GetNextHorseRunXY` 和 `CanRun` 检查；失败同样回退普通行走。
- `CanRun` 先计算下一方向相邻格与终点格，执行地图通行检查；随后调用 `CanWalkEx` 对这两格进行地图通行及可配置角色占位检查。源码中第二次赋值会覆盖第一次的 Result，因此移植时应按最终有效条件实现，不能只保留第一段地图判断。
- 走/跑的移动消息经 `g_MySelf.UpdateMsg` 进入角色消息处理链，且更新时间戳 `g_dwLastMoveTick`；本次核验没有据此确认固定的服务器走/跑速度数值，不能把 100ms 客户端动画 tick 当作服务端移动速度。
- 服务器端移动包校验、速度限制和纠正回包仍需追踪服务端角色移动处理代码；目前只完成客户端发送前的动作节奏与合法性判断核验。

### Android 移植要求

- 地图对象素材读取器按 area 分区惰性创建缓存，映射关系严格使用 `0 -> OBJECTIMAGEFILE`、`1..14 -> OBJECTIMAGEFILE1[nUnit+1]`；在具体常量文件路径确认前不得硬编码推测文件名。
- 怪物外观编号先映射资源分区，再读取动作数据；不得把外观编号直接作为单一 WIL 帧索引。
- 分开维护 100ms 角色动作推进、50ms 地图动画推进和网络收发时钟；这些时钟不能互相替代。
- 跑步目标必须同时检查方向下一格和终点格的地图/角色占位；骑马跑步使用独立步长函数。
- 以上是固定 Delphi 源码核验，不代表 Android 对应代码已实现或素材样本已通过验收。


## Delphi 素材文件名常量与客户端移动消息触发条件（追加）

来源：固定 Delphi commit `98711dad31567d9a7e272956f6c5a2487000848b`，`GameOfMir/Client/Share.pas`、`MShare.pas`、`PlayScn.pas`、`ClMain.pas`。

### 已从 Share.pas 确认的原版相对文件路径

以下路径是 Delphi 源码常量，不代表这些文件已经存在于当前仓库或用户本地目录。项目仍统一映射到用户指定的 `mir2/` 根目录；原版路径大小写和分支条件必须保留在清单中。

| 用途 | Delphi 常量 | 原版相对路径 |
|---|---|---|
| 主 UI | `MAINIMAGEFILE` | `Data/Prguse.wil`（CUSTOMLIBFILE=0）；自定义库分支为 `Graphics/FrmMain/Main.wil` |
| 主 UI 2/3 | `MAINIMAGEFILE2/3` | `Data/Prguse2.wil`、`Data/Prguse3.wil`（自定义库分支对应 Main2/Main3.wil） |
| 角色选择 | `CHRSELIMAGEFILE` | `Data/ChrSel.wil` |
| 小地图图像 | `MINMAPIMAGEFILE` | `Data/mmap.wil` |
| 地面图块 | `TITLESIMAGEFILE` | `Data/Tiles.wil` |
| 小图块 | `SMLTITLESIMAGEFILE` | `Data/SmTiles.wil` |
| 人物翅膀/特效 | `HUMWINGIMAGESFILE` | `Data/HumEffect.wil` |
| 魔法图标 | `MAGICONIMAGESFILE` | `Data/MagIcon.wil` |
| 人物 | `HUMIMGIMAGESFILE` | `Data/Hum.wil` |
| 头发 | `HAIRIMGIMAGESFILE` | `Data/Hair.wil` |
| 武器 | `WEAPONIMAGESFILE` | `Data/Weapon.wil` |
| NPC | `NPCIMAGESFILE` | `Data/Npc.wil` |
| 魔法效果 | `MAGICIMAGESFILE/2` | `Data/Magic.wil`、`Data/Magic2.wil` |
| 事件特效 | `EVENTEFFECTIMAGESFILE` | `Data/Event.wil`（自定义库分支目录为 Graphics/Effect） |
| 背包物品 | `BAGITEMIMAGESFILE` | `Data/Items.wil` |
| 状态物品 | `STATEITEMIMAGESFILE` | `Data/StateItem.wil` |
| 地面物品 | `DNITEMIMAGESFILE` | `Data/DnItems.wil` |
| 地图对象分区 0 | `OBJECTIMAGEFILE` | `Data/Objects.wil` |
| 地图对象分区 1..14 | `OBJECTIMAGEFILE1` | `Data/Objects%d.wil`，参数为 area+1 |
| 怪物普通分区 | `MONIMAGEFILE` | `Data/Mon%d.wil`，参数为分区+1 |
| 特殊怪物 | `DRAGONIMAGEFILE` / `EFFECTIMAGEFILE` | `Data/Dragon.wil` / `Data/Effect.wil` |
| 扩展怪物 | `MONIMAGEFILEEX` | `Graphics/Monster/%d.wil` |
| 怪物动作 | `MONPMFILE` | `Graphics/Monster/%d.pm` |
| 最近邻调色板索引 | `NEARESTPALETTEINDEXFILE` | `Data/npal.idx` |
| 地图目录 | `MAPDIR` | `Map/` |

- 主 UI 和事件特效路径受 `CUSTOMLIBFILE` 编译条件影响；不能把其中一个分支的路径写死为所有客户端唯一值。
- 上述常量确认了资源清单的路径命名依据，但未证明用户本地十周年素材与该固定 Delphi commit 的资源版本完全一致。文件是否存在、WIL/WIX 配对、SHA-256 和帧数量仍待本地扫描。
- 源码扩展怪物使用 `Graphics/Monster`，与大部分传统资源位于 `Data/` 不同；项目根目录映射必须保留这一区别，不要把全部文件扁平化。

### 客户端发送移动消息的条件（源码边界）

- `ProcessActionMessages` 只有在主角对象存在、目标坐标有效、`CanNextAction` 与 `ServerAcceptNextAction` 同时成立时才进入目标移动处理。
- 行走分支先检查 `IsUnLockAction(CM_WALK,dir)` 与角色可行走次数，再计算下一格并调用 `PlayScene.CanWalk`；若不可走，会检查门动作，并可能尝试偏转方向格；仍不能移动则发送转向或清除目标。
- 普通跑步只有满足跑步准备状态（`g_boCanStartRun` 或 `g_nRunReadyCount>=1`）、可跑次数大于 0、目标距离至少 2 格且动作解锁，才会计算跑步目标。
- 骑马跑步要求已骑乘、目标距离至少 3 格、可跑次数大于 0、`CM_HORSERUN` 动作解锁；目标格通过 `PlayScene.CanRun` 后才调用 `UpdateMsg(CM_HORSERUN,...)`。
- 普通跑步/骑马跑步的目标格检查失败时，代码把动作改为 `caWalk` 并重新进入行走分支；不能将跑步失败理解为直接停止或强制走到终点。
- 成功提交行走/跑步消息后更新 `g_dwLastMoveTick`。该时间戳是客户端最近一次发出移动动作的记录，不等同于服务端速度上限或服务端认可时间。
- `CanNextAction`、`ServerAcceptNextAction`、`IsUnLockAction` 是移动发送前的关键门控；下一步应继续追踪它们的定义与服务端对 `CM_WALK/CM_RUN/CM_HORSERUN` 的处理，不能仅从客户端分支推断速度数值。

### 本轮未作出的结论

- 没有把客户端约 100ms 动作 tick 写成服务器移动间隔。
- 没有推断服务端速度上限、反外挂阈值或位置回包算法。
- 没有声称本地十周年资源文件已经存在或完成哈希验证。
