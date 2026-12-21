# 十周年客户端 WIL/WIX 格式取证记录（2026-12-21）

## 证据来源

- 十周年客户端仓库：`we309608566/mir2`，基准提交 `1e306daad5c380ed41c20e3cb40b6f80bf9091c6`。
- 资源目录：`Data/`。仓库使用 Git LFS 管理 `.wil`，Contents API 返回的是 LFS pointer，不是二进制素材；不能把 132/133 字节 pointer 当作 WIL 文件头。
- `Data/Hum.WIX`、`Data/Prguse.WIX`、`Data/ChrSel.WIX` 等可直接读取。已对 `Hum.WIX` 做真实头部 dump：前缀为 `#INDX v1.0-WEMADE Entertainment inc.`；文件长度 57,648 bytes；偏移表计数位于字节偏移 44，值为 14,400；4 字节偏移表从字节偏移 48 开始，长度与 48 + 14,400 × 4 一致。
- 十周年仓库 `android/app/src/main/java/com/mir2/android/WilLibrary.kt` 提供独立 Android reader：`#ILIB` WIL 分支在偏移 40/44/48/52 读取版本/帧数/颜色数/调色板大小，调色板从偏移 56 开始；`#INDX` WIX 分支在偏移 44 读取索引数，偏移表从 48 开始。
- 同仓库 `.github/workflows/android-emulator-smoke.yml` 的 CI 使用 `git lfs pull` 拉取十周年真实 WIL 文件；最近一次资源场景 smoke run 为 `50743603200`。该 run 的资源下载与 APK build 步骤成功。运行日志记录 Prguse 帧 66/67 为 76×33、帧 68 为 44×21、帧 69/70 为 120×21、帧 72 为 56×20，且包含各帧实际 WIL 偏移；这证明真实素材可被该独立 reader 解码并读取帧元数据。模拟器在后续场景自动化阶段超时，因此不宣称完整 UI 流程通过。
- Delphi 固定源码仍是经典 WIL/WIX 的权威依据：`lzxsz/MIR2` commit `98711dad31567d9a7e272956f6c5a2487000848`，`GameOfMir/Client/WIL.pas`、`wmUtil.pas`、`FState.pas`、`IntroScn.pas`。

## 当前登记分支

| 文件 | 分支 | 状态 |
|---|---|---|
| WIL | Delphi ShortString[40] | 保留原经典探针 |
| WIL | 十周年 `#ILIB` | 头部、索引和帧解码代码已写入；记录头/像素规则逐项对照十周年 Android reader；真实像素视觉核验仍未完成 |
| WIX | Delphi ShortString[40] | 保留原经典探针 |
| WIX | 十周年 `#INDX` | 已核对真实 Hum.WIX 头部、计数和偏移表边界 |
| WIL/WIX | `WILI` | 仅标记未核实变体；拒绝解析，不认定为十周年标准格式或第三方工具格式 |

## 禁止事项

- 不把 `WILI` 当成通用 WIL 魔数。
- 不用 LFS pointer 内容推断 WIL 二进制头部。
- 不把 #ILIB/#INDX 分支与 Delphi 分支混读。
- 不启用宽松 WIX 索引模式；`looseWixIndexLoad` 默认关闭且本阶段不实现。
- 头部识别成功不代表帧结构、透明像素、原点或热区已完成验证。
- 任何资源错误必须记录格式分支、WIL/WIX 文件名、帧数/索引数和头部十六进制片段；未知格式报告“文件头不匹配已登记格式分支”。

## 后续实现顺序

1. 完成独立 #ILIB/#INDX header/index loader；验证 WIL/WIX 帧数一致、偏移递增/边界、空帧约定。
2. 已按十周年 `WilLibrary.kt` 对照记录头长度（8/12 bytes）、8/16-bit 行宽、调色板透明规则、bottom-up 行序及 RGB565 通道扩展；仍需用真实帧核对像素视觉、原点和透明蒙版。
3. 对 Prguse[65]、[66..72] 和 ChrSel 登录/选角资源逐帧输出元数据和透明蒙版诊断。
4. 将已核实帧和控件热区接入表现层；热区按原版控件/真实帧尺寸与像素 mask，不能使用自拟按钮矩形替代。
5. 登录/选角/城门/地图场景完成后，再进行真实 APK 发布。

## 重要说明

本记录中的 #INDX 偏移表布局由仓库真实 WIX 文件直接核对；#ILIB 字段布局由十周年仓库 reader 源码及其真实资源 smoke 路径交叉佐证。当前尚未从 GitHub Contents API 直接读取 LFS WIL 二进制头部，因此不得在日志或说明中声称已经完成原始 WIL 256-byte hex dump。


## 解码器代码对照补充

`lib/core/resource/anniversary_wil_library.dart` 已实现独立 `#ILIB/#INDX` 帧解码：按 `versionFlag` 选择 8/12 字节记录头，按 `colorCount > 256` 选择 8/16-bit 像素，按 32-bit 边界计算行跨度，按 Android reader 反转行序，并对 RGB565 做位扩展。对应合成测试覆盖 8-bit 调色板、16-bit RGB565、两种记录头长度及 WIX/WIL 数量不一致。上述测试是合成样本测试，不等同于真实十周年 WIL 帧像素验收；资源管理器仍未集成该 reader。
