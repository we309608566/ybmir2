# Phase 2.1：MirGo 地图格式解析与诊断

## 唯一格式依据

- 仓库：`pyq0109/mirgo`
- 固定源码提交：`8443cfb14520d1a66b22393644a290c6ef7a3a7e`
- 文件：`internal/mapformat/map.go`
- 本阶段不使用 HTML5 或 jootm2 作为地图格式依据。

## 已按源码映射的结构

### Header（52 bytes）

| 偏移 | 长度 | Go 字段 | Dart 读取 |
|---:|---:|---|---|
| 0 | 2 | Width | uint16 little-endian |
| 2 | 2 | Height | uint16 little-endian |
| 4 | 1 | TitleLen | uint8 |
| 5 | 16 | Title | 原始字节，不猜编码 |
| 21 | 8 | UpdateDate | float64 little-endian |
| 29 | 23 | Reserved | 原始字节 |

Go 的 `encoding/binary.Read` 按字段顺序读取结构，不应用 C/C++ 结构体对齐规则。

### Cell（12 bytes 核心字段）

| 偏移 | 长度 | 字段 |
|---:|---:|---|
| 0 | 2 | BkImg |
| 2 | 2 | MidImg |
| 4 | 2 | FrImg |
| 6 | 1 | DoorIndex |
| 7 | 1 | DoorOffset |
| 8 | 1 | AniFrame |
| 9 | 1 | AniTick |
| 10 | 1 | Area |
| 11 | 1 | Light |

步长检测与 MirGo 一致：优先识别 12、14、20；否则接受可被格子数整除且每格步长不少于 12 字节的布局。解析时只读取 12 字节核心字段，跳过扩展尾部。

文件按列优先存储；Dart 内存数组按行优先排列，索引为 `y * width + x`。

### CellInfo

按 MirGo `parseCells()` 映射：
- Tiles 库 ID 为 0，SmTiles 为 1，Objects 为 2；空图层库 ID 为 -1。
- BkImg 与 FrImg 的 bit15 合并为地形碰撞标志。
- 图像号取低 15 位后减 1，转换为 0-based 索引。
- 前景动画、Area 和门元数据仅在 FrImg 有效时填充。
- Door 与 Light 保留原始字段。

## MapObject 诊断边界

MirGo 的 `map.go` 没有独立 MapObject 结构或对象数据区。诊断页的 MapObject 仅是从各格子 FrImg 派生的引用投影，不代表文件中存在额外对象表；不推导 Z 高度或其他未定义字段。

## 测试与验收边界

- `test/map_parser_test.dart` 使用 ByteData 构造合成二进制样本，覆盖 12/14/20/16 字节步长、列优先转换、图像索引、碰撞、门字段、CellInfo、截断头和未知布局。
- 合成测试通过不等于真实地图文件已验证。
- 真机诊断目标：`/storage/emulated/0/mir2/Map/0.map`。
- 必须记录真实文件大小、宽高、推导步长、理论/实际大小匹配结果，以及前 3 个 Tile 和前 3 个 FrImg 派生引用。
- 本阶段不接入 Flame 渲染、不加载 WIL 图片、不实现相机跟随；这些工作须等真实地图解析诊断确认后再开展。

## 当前状态

代码和合成测试已提交到 `phase2/map-parser-20261223`。等待 CI 的静态分析、单元测试和 APK 构建结果；真实 `0.map` 仍需在设备上执行诊断后才能验收。
