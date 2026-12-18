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
- 这些入口已从源文件确认，但头结构字段、偏移计算、像素格式、透明规则和版本分支仍需按完整函数体逐字段核验，不能仅凭二手格式说明编码。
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
