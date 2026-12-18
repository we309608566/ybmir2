# 阶段 0：Delphi 协议契约（初始核验版）

## 固定证据来源

Delphi 原始参考仓库：`lzxsz/MIR2`，commit `98711dad31567d9a7e272956f6c5a2487000848b`。

- [Common/Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas)
- [Common/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/EDcode.pas)
- [Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas)
- [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)

本文件只记录当前能从原始 Delphi 文件直接确认的字段和编号。文本协议的字符编码、完整字段长度和校验细节尚未逐项核完，不擅自补齐。

## 客户端/服务端共享消息记录

来源：`Common/Grobal2.pas:497-504`

| 字段 | Delphi 类型 | 字节数 | 记录内偏移 | 说明 |
|---|---:|---:|---:|---|
| Recog | Integer | 4 | 0 | 具体含义随消息类型变化 |
| Ident | Word | 2 | 4 | 消息 ID |
| Param | Word | 2 | 6 | 消息参数 |
| Tag | Word | 2 | 8 | 消息参数 |
| Series | Word | 2 | 10 | 消息参数 |
| 合计 | | **12** | 0-11 | `TDefaultMessage` |

字节序：Delphi 目标为 Windows/x86，当前源文件直接声明原生 Integer/Word 记录；按小端移植是平台兼容假设，仍需用 Delphi 实际发包/黄金样例确认，标记 `TODO_SOURCE_VERIFY`，不能只凭语言默认值冻结。

## 已核实角色/登录消息编号

来源：`Common/Grobal2.pas:114-118, 266-274`

| 方向 | 符号 | 十进制 ID | 用途（源码注释） | 状态 |
|---|---|---:|---|---|
| Client → Select | CM_QUERYCHR | 100 | 查询人物 | 已确认 |
| Client → Select | CM_NEWCHR | 101 | 新人物 | 已确认 |
| Client → Select | CM_DELCHR | 102 | 删除人物 | 已确认 |
| Client → Select | CM_SELCHR | 103 | 选择人物 | 已确认 |
| Client → Login | CM_SELECTSERVER | 104 | 选择服务器 | 已确认 |
| Client → Login | CM_IDPASSWORD | 2001 | 发送用户名/密码 | 已确认 |
| Client → Login | CM_ADDNEWUSER | 2002 | 新建账号（符号及编号已确认；字段待核） | 已确认编号 |
| Client → Login | CM_CHANGEPASSWORD | 2003 | 更改密码 | 已确认编号 |
| Client → Login | CM_UPDATEUSER | 2004 | 更新账号 | 已确认编号 |
| Server → Client | SM_QUERYCHR | 520 | 查询人物（2人窗口） | 已确认 |
| Server → Client | SM_NEWCHR_SUCCESS | 521 | 创建人物成功 | 已确认 |
| Server → Client | SM_NEWCHR_FAIL | 522 | 创建人物失败 | 已确认 |
| Server → Client | SM_DELCHR_SUCCESS | 523 | 删除人物成功 | 已确认 |
| Server → Client | SM_DELCHR_FAIL | 524 | 删除人物失败 | 已确认 |
| Server → Client | SM_STARTPLAY | 525 | 开始游戏 | 已确认 |
| Server → Client | SM_STARTFAIL | 526 | 进入游戏失败 | 已确认 |
| Server → Client | SM_QUERYCHR_FAIL | 527 | 查询人物失败 | 已确认 |
| Server → Client | SM_OUTOFCONNECTION | 528 | 连接已断开 | 已确认 |
| Server → Client | SM_PASSOK_SELECTSERVER | 529 | 用户名/密码验证通过 | 已确认 |
| Server → Client | SM_SELECTSERVER_OK | 530 | 服务器选择成功 | 已确认 |

注意：账号登录命令 CM_IDPASSWORD=2001 已从 Grobal2.pas:170-174 核实；ClMain.pas:2827-2835 显示其消息体为 EncodeString(uid + '/' + passwd)。

## 客户端发送方法核对

来源：`Client/ClMain.pas`

| 方法 | 行号 | 消息构造/附加内容 |
|---|---:|---|
| SendSocket | 2805-2813 | TCP 发送文本帧：`#` + 序列字符 + sendstr + `!` |
| SendLogin | 2827-2835 | `CM_IDPASSWORD` + `EncodeString(uid + '/' + passwd)` |
| SendSelectServer | 2856-2862 | `CM_SELECTSERVER` + `EncodeString(serverName)` |
| SendNewChr | 2872-2878 | `CM_NEWCHR` + `EncodeString(uid/name/hair/job/sex)` |
| SendQueryChr | 2880-2886 | `CM_QUERYCHR` + `EncodeString(LoginId + '/' + Certification)` |
| SendSelChr | 2896-2903 | `CM_SELCHR` + `EncodeString(LoginId + '/' + characterName)` |
| SendRunLogin | 2907 起 | 游戏服初始登录消息；完整函数体待逐行冻结 |

## 消息长度与共享地图常量\n\n来源：`Common/Grobal2.pas:58-64`。`DEFBLOCKSIZE=16`、`BUFFERSIZE=10000`、`LOGICALMAPUNIT=40`、`UNITX=48`、`UNITY=32`。注意 `DEFBLOCKSIZE` 是协议代码中用于判定默认消息编码块长度的常量；真实消息记录本身是 12 字节，编码后字符串长度及尾部行为仍需结合 EDcode 函数和调用处黄金样例验证。\n\n## 6-bit 编解码入口

来源：`Common/EDcode.pas:17-25`。

已确认公开 API：
- `EncodeMessage(TDefaultMessage): string`
- `DecodeMessage(string): TDefaultMessage`
- `EncodeString(string): string`
- `DecodeString(string): string`
- `EncodeBuffer(buffer, length): string`
- `DecodeBuffer(string, buffer, length)`
- `Encode6BitBuf` / `Decode6BitBuf`

当前可见编码实现中输出字符加常量 `$3C`，解码端相应减去 `$3C`；源文件还存在编译条件分支（`NEWMODE` 等）和掩码表。最终采用哪一分支，必须继续核实项目编译定义/配置，不能直接把二手文档中的“OLDMODE”当作已冻结事实。

## 编码封装行为（已确认入口）\n\n`EDcode.pas:228-234` 的 `DecodeMessage` 将输入字符串交给 `Decode6BitBuf`，再把 `SizeOf(TDefaultMessage)` 字节复制为消息记录。`EDcode.pas:249-254` 的 `DecodeString` 同样调用 `Decode6BitBuf`，并以 `StrPas` 取出结果；`EDcode.pas:304-309` 的 `EncodeString` 调用 `Encode6BitBuf` 后以 `StrPas` 生成字符串。解码目标缓冲区固定为 `BUFFERSIZE`。这些事实意味着字符串终止符和缓冲区长度属于兼容性边界，Kotlin 不能简单用 UTF-8 字符串替代原始字节。\n\n## TCP 文本帧

客户端发送封装：`ClMain.pas:2805-2813`，形式为 `#<sequence><encoded payload>!`；同一函数维护序列字符，完整循环/异常策略需再核验。

RunGate 的 `ProcessUserPacket` 负责累积接收数据、从 `#...!` 中取完整帧、检查序列号、提取消息块，并对至少包含 `DEFBLOCKSIZE` 数据的消息调用 `DecodeMessage`。相关处理在 [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas) 的 `ProcessUserPacket` 函数内；本阶段后续补精确行范围。

服务端向客户端帧格式是否始终省略序列号，需从 Gate 向客户端发送路径逐分支确认；此处不做全局断言。

## Gate ↔ 服务进程内部协议

确认原版至少存在独立 Gate 与服务进程，并通过各自 Socket 连接。内部消息包含不同文本/二进制协议，但当前尚未完成所有链路的原始函数核对。

| 链路 | 原版工程 | 当前状态 |
|---|---|---|
| LoginGate ↔ LoginSrv | LoginGate / LoginSrv | 待核消息边界、命令、字段和心跳 |
| SelGate ↔ DBServer | SelGate / DBServer | 待核角色请求、会话票据和响应字段 |
| RunGate ↔ M2Server | RunGate / M2Server | 待核 TMsgHeader 传输、长度语义、校验与 GM_DATA |
| M2Server ↔ DBServer | M2Server / DBServer | 待核存档/加载二进制结构和校验 |

## RunGate ↔ M2Server 头部结构（记录声明已确认）

来源：`Common/Grobal2.pas:1014-1020, 1035-1043`

`TMsgHeader` 字段声明：

| 字段 | Delphi 类型 | 顺序 |
|---|---|---:|
| dwCode | DWord | 1 |
| nSocket | Integer | 2 |
| wGSocketIdx | Word | 3 |
| wIdent | Word | 4 |
| wUserListIndex | Word | 5 |
| nLength | Integer | 6 |

GM 命令编号：GM_OPEN=1、GM_CLOSE=2、GM_CHECKSERVER=3、GM_CHECKCLIENT=4、GM_DATA=5、GM_SERVERUSERINDEX=6、GM_RECEIVE_OK=7（Grobal2.pas:1014-1020）。

**重要布局风险：** 该 record 未声明 packed。不能仅将字段大小相加后就断言线上头长；Delphi 对齐规则、目标编译器和实际读写方式必须从 RunGate/M2Server 收发函数核验。头长/填充字节当前标记 `TODO_SOURCE_VERIFY`。


## EDcode 6-bit 算法逐步核验（源码行级补充）

本节依据固定提交中的实际文件 [GameOfMir/GameCenter/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/GameCenter/EDcode.pas)，不是根据协议名称推断。

- Encode6BitBuf：每轮读取一个源字节；按当前剩余位数将其拆分为 6-bit 值；输出字符值为 6-bit 值加 $3C。每累计 3 个源字节输出 4 个编码字符；末尾不足整组时按剩余位数输出尾字符。
- Decode6BitBuf：输入字符先减 $3C 得到 6-bit 值；通过 nBitPos、nMadeBit 和 Masks[2..6] 重组原始字节；遇到小于 $3C 的字符会将输出位置归零并退出当前解码。
- EncodeMessage：先将 TDefaultMessage 原始内存复制到临时缓冲，再按 SizeOf(TDefaultMessage) 字节编码；不是把字段逐个转成文本。
- DecodeMessage：解码后直接 Move 固定 SizeOf(TDefaultMessage) 字节到记录变量。
- EncodeString：使用 Delphi string 的 Length 作为输入字节数，随后编码；具体字符集取决于该 Delphi 工程的字符串运行时/编译设置，不能未经验证就指定 UTF-8。
- DecodeString：解码到固定缓冲区后用 StrPas 读取 NUL 终止字符串。
- EncodeBuffer：只有 bufsize < BUFFERSIZE 才编码，否则返回空串。

**移植约束：** Kotlin 实现必须以 ByteArray 为底层数据模型，显式复刻位运算、$3C 偏移、NUL 终止、长度限制和异常输入行为。不能用 Base64、标准 6-bit 字符集或 UTF-8 字符串处理替代。当前尚未建立 Delphi 与 Kotlin 的黄金向量，因此算法移植仍属于阶段 0 待完成项，不得标记为已通过。


## RunGate 客户端帧解析与转发（已按函数体核验）

来源：[RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)，`SendServerMsg` 第 166-187 行，`ProcessUserPacket` 第 363-492 行。

- `SendServerMsg` 将 `RUNGATECODE`、Socket 句柄、Gate socket 索引、消息标识、用户列表索引和数据长度写入 `TMsgHeader`；总发送长度为 `nLen + SizeOf(TMsgHeader)`，头后紧跟原始数据字节。
- `ProcessUserPacket` 先按 Socket 索引范围、Socket 句柄一致性及错误计数校验会话；缓存上次未完成的文本片段，再与新收到片段拼接。
- 完整帧通过 `ArrestStringEx(sMsg, '#', '!', sData)` 提取。帧数据首字符作为包序号；重复序号增加错误计数。首字符剥离后，正文长度至少为 `DEFBLOCKSIZE` 才进入消息处理。
- 首次登录包（`boStartLogon`）作为完整 `#序号...!` 文本帧连同结尾 NUL 转发给 M2 侧；普通游戏包则先取前 `DEFBLOCKSIZE` 字节解码为 `TDefaultMessage`，剩余部分作为附加体。
- 对 `CM_SAY` 附加体，Gate 解码字符串、执行聊天过滤，再重新编码；其余消息附加体保持编码文本并与原始消息记录合并转发。
- 未提取完整帧的剩余文本保存在 `sSocData`，供下一次 Socket 读取继续拼接。超长缓存（超过 `MSGMAXLENGTH`）会被清空并将错误计数置为 99。

**移植边界：** 这是 RunGate 面向客户端的帧解析/转发逻辑；不可把它与 Gate↔M2Server 的二进制 `TMsgHeader` 混为一层。包序号的取值范围、回绕规则和服务端响应帧组装还需继续追踪。

## RunGate ↔ M2Server 二进制头实际写入点

`RunGate/Main.pas:166-186` 已确认 `TMsgHeader` 逐字段赋值并以 `Move` 原样复制整个 record 到发送缓冲区，后接 `nLen` 字节 payload；`nLength` 赋值为 payload 长度，不包含头部。由于 record 未 packed，线上头部仍需通过 Delphi 编译器布局或收发两端的实际长度校验确认，不能仅凭字段总和定案。


## LoginGate ↔ LoginSrv 文本控制帧（已核验部分）

来源：[LoginGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginGate/Main.pas)，客户端连接/读取/解码过程第 151-235、290-327、399-406、472-600 行，发送节流第 617-650 行；[LoginGate/GateShare.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginGate/GateShare.pas) 第 39-70 行。

- LoginGate 接受客户端连接后分配会话槽，记录 SocketHandle、客户端 IP 和连接计时；随后向上游 LoginSrv 发送 `%O<socketHandle>/<remoteIP>/<localIP># 阶段 0：Delphi 协议契约（初始核验版）

## 固定证据来源

Delphi 原始参考仓库：`lzxsz/MIR2`，commit `98711dad31567d9a7e272956f6c5a2487000848b`。

- [Common/Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas)
- [Common/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/EDcode.pas)
- [Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas)
- [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)

本文件只记录当前能从原始 Delphi 文件直接确认的字段和编号。文本协议的字符编码、完整字段长度和校验细节尚未逐项核完，不擅自补齐。

## 客户端/服务端共享消息记录

来源：`Common/Grobal2.pas:497-504`

| 字段 | Delphi 类型 | 字节数 | 记录内偏移 | 说明 |
|---|---:|---:|---:|---|
| Recog | Integer | 4 | 0 | 具体含义随消息类型变化 |
| Ident | Word | 2 | 4 | 消息 ID |
| Param | Word | 2 | 6 | 消息参数 |
| Tag | Word | 2 | 8 | 消息参数 |
| Series | Word | 2 | 10 | 消息参数 |
| 合计 | | **12** | 0-11 | `TDefaultMessage` |

字节序：Delphi 目标为 Windows/x86，当前源文件直接声明原生 Integer/Word 记录；按小端移植是平台兼容假设，仍需用 Delphi 实际发包/黄金样例确认，标记 `TODO_SOURCE_VERIFY`，不能只凭语言默认值冻结。

## 已核实角色/登录消息编号

来源：`Common/Grobal2.pas:114-118, 266-274`

| 方向 | 符号 | 十进制 ID | 用途（源码注释） | 状态 |
|---|---|---:|---|---|
| Client → Select | CM_QUERYCHR | 100 | 查询人物 | 已确认 |
| Client → Select | CM_NEWCHR | 101 | 新人物 | 已确认 |
| Client → Select | CM_DELCHR | 102 | 删除人物 | 已确认 |
| Client → Select | CM_SELCHR | 103 | 选择人物 | 已确认 |
| Client → Login | CM_SELECTSERVER | 104 | 选择服务器 | 已确认 |
| Client → Login | CM_IDPASSWORD | 2001 | 发送用户名/密码 | 已确认 |
| Client → Login | CM_ADDNEWUSER | 2002 | 新建账号（符号及编号已确认；字段待核） | 已确认编号 |
| Client → Login | CM_CHANGEPASSWORD | 2003 | 更改密码 | 已确认编号 |
| Client → Login | CM_UPDATEUSER | 2004 | 更新账号 | 已确认编号 |
| Server → Client | SM_QUERYCHR | 520 | 查询人物（2人窗口） | 已确认 |
| Server → Client | SM_NEWCHR_SUCCESS | 521 | 创建人物成功 | 已确认 |
| Server → Client | SM_NEWCHR_FAIL | 522 | 创建人物失败 | 已确认 |
| Server → Client | SM_DELCHR_SUCCESS | 523 | 删除人物成功 | 已确认 |
| Server → Client | SM_DELCHR_FAIL | 524 | 删除人物失败 | 已确认 |
| Server → Client | SM_STARTPLAY | 525 | 开始游戏 | 已确认 |
| Server → Client | SM_STARTFAIL | 526 | 进入游戏失败 | 已确认 |
| Server → Client | SM_QUERYCHR_FAIL | 527 | 查询人物失败 | 已确认 |
| Server → Client | SM_OUTOFCONNECTION | 528 | 连接已断开 | 已确认 |
| Server → Client | SM_PASSOK_SELECTSERVER | 529 | 用户名/密码验证通过 | 已确认 |
| Server → Client | SM_SELECTSERVER_OK | 530 | 服务器选择成功 | 已确认 |

注意：账号登录命令 CM_IDPASSWORD=2001 已从 Grobal2.pas:170-174 核实；ClMain.pas:2827-2835 显示其消息体为 EncodeString(uid + '/' + passwd)。

## 客户端发送方法核对

来源：`Client/ClMain.pas`

| 方法 | 行号 | 消息构造/附加内容 |
|---|---:|---|
| SendSocket | 2805-2813 | TCP 发送文本帧：`#` + 序列字符 + sendstr + `!` |
| SendLogin | 2827-2835 | `CM_IDPASSWORD` + `EncodeString(uid + '/' + passwd)` |
| SendSelectServer | 2856-2862 | `CM_SELECTSERVER` + `EncodeString(serverName)` |
| SendNewChr | 2872-2878 | `CM_NEWCHR` + `EncodeString(uid/name/hair/job/sex)` |
| SendQueryChr | 2880-2886 | `CM_QUERYCHR` + `EncodeString(LoginId + '/' + Certification)` |
| SendSelChr | 2896-2903 | `CM_SELCHR` + `EncodeString(LoginId + '/' + characterName)` |
| SendRunLogin | 2907 起 | 游戏服初始登录消息；完整函数体待逐行冻结 |

## 消息长度与共享地图常量\n\n来源：`Common/Grobal2.pas:58-64`。`DEFBLOCKSIZE=16`、`BUFFERSIZE=10000`、`LOGICALMAPUNIT=40`、`UNITX=48`、`UNITY=32`。注意 `DEFBLOCKSIZE` 是协议代码中用于判定默认消息编码块长度的常量；真实消息记录本身是 12 字节，编码后字符串长度及尾部行为仍需结合 EDcode 函数和调用处黄金样例验证。\n\n## 6-bit 编解码入口

来源：`Common/EDcode.pas:17-25`。

已确认公开 API：
- `EncodeMessage(TDefaultMessage): string`
- `DecodeMessage(string): TDefaultMessage`
- `EncodeString(string): string`
- `DecodeString(string): string`
- `EncodeBuffer(buffer, length): string`
- `DecodeBuffer(string, buffer, length)`
- `Encode6BitBuf` / `Decode6BitBuf`

当前可见编码实现中输出字符加常量 `$3C`，解码端相应减去 `$3C`；源文件还存在编译条件分支（`NEWMODE` 等）和掩码表。最终采用哪一分支，必须继续核实项目编译定义/配置，不能直接把二手文档中的“OLDMODE”当作已冻结事实。

## 编码封装行为（已确认入口）\n\n`EDcode.pas:228-234` 的 `DecodeMessage` 将输入字符串交给 `Decode6BitBuf`，再把 `SizeOf(TDefaultMessage)` 字节复制为消息记录。`EDcode.pas:249-254` 的 `DecodeString` 同样调用 `Decode6BitBuf`，并以 `StrPas` 取出结果；`EDcode.pas:304-309` 的 `EncodeString` 调用 `Encode6BitBuf` 后以 `StrPas` 生成字符串。解码目标缓冲区固定为 `BUFFERSIZE`。这些事实意味着字符串终止符和缓冲区长度属于兼容性边界，Kotlin 不能简单用 UTF-8 字符串替代原始字节。\n\n## TCP 文本帧

客户端发送封装：`ClMain.pas:2805-2813`，形式为 `#<sequence><encoded payload>!`；同一函数维护序列字符，完整循环/异常策略需再核验。

RunGate 的 `ProcessUserPacket` 负责累积接收数据、从 `#...!` 中取完整帧、检查序列号、提取消息块，并对至少包含 `DEFBLOCKSIZE` 数据的消息调用 `DecodeMessage`。相关处理在 [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas) 的 `ProcessUserPacket` 函数内；本阶段后续补精确行范围。

服务端向客户端帧格式是否始终省略序列号，需从 Gate 向客户端发送路径逐分支确认；此处不做全局断言。

## Gate ↔ 服务进程内部协议

确认原版至少存在独立 Gate 与服务进程，并通过各自 Socket 连接。内部消息包含不同文本/二进制协议，但当前尚未完成所有链路的原始函数核对。

| 链路 | 原版工程 | 当前状态 |
|---|---|---|
| LoginGate ↔ LoginSrv | LoginGate / LoginSrv | 待核消息边界、命令、字段和心跳 |
| SelGate ↔ DBServer | SelGate / DBServer | 待核角色请求、会话票据和响应字段 |
| RunGate ↔ M2Server | RunGate / M2Server | 待核 TMsgHeader 传输、长度语义、校验与 GM_DATA |
| M2Server ↔ DBServer | M2Server / DBServer | 待核存档/加载二进制结构和校验 |

## RunGate ↔ M2Server 头部结构（记录声明已确认）

来源：`Common/Grobal2.pas:1014-1020, 1035-1043`

`TMsgHeader` 字段声明：

| 字段 | Delphi 类型 | 顺序 |
|---|---|---:|
| dwCode | DWord | 1 |
| nSocket | Integer | 2 |
| wGSocketIdx | Word | 3 |
| wIdent | Word | 4 |
| wUserListIndex | Word | 5 |
| nLength | Integer | 6 |

GM 命令编号：GM_OPEN=1、GM_CLOSE=2、GM_CHECKSERVER=3、GM_CHECKCLIENT=4、GM_DATA=5、GM_SERVERUSERINDEX=6、GM_RECEIVE_OK=7（Grobal2.pas:1014-1020）。

**重要布局风险：** 该 record 未声明 packed。不能仅将字段大小相加后就断言线上头长；Delphi 对齐规则、目标编译器和实际读写方式必须从 RunGate/M2Server 收发函数核验。头长/填充字节当前标记 `TODO_SOURCE_VERIFY`。


## EDcode 6-bit 算法逐步核验（源码行级补充）

本节依据固定提交中的实际文件 [GameOfMir/GameCenter/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/GameCenter/EDcode.pas)，不是根据协议名称推断。

- Encode6BitBuf：每轮读取一个源字节；按当前剩余位数将其拆分为 6-bit 值；输出字符值为 6-bit 值加 $3C。每累计 3 个源字节输出 4 个编码字符；末尾不足整组时按剩余位数输出尾字符。
- Decode6BitBuf：输入字符先减 $3C 得到 6-bit 值；通过 nBitPos、nMadeBit 和 Masks[2..6] 重组原始字节；遇到小于 $3C 的字符会将输出位置归零并退出当前解码。
- EncodeMessage：先将 TDefaultMessage 原始内存复制到临时缓冲，再按 SizeOf(TDefaultMessage) 字节编码；不是把字段逐个转成文本。
- DecodeMessage：解码后直接 Move 固定 SizeOf(TDefaultMessage) 字节到记录变量。
- EncodeString：使用 Delphi string 的 Length 作为输入字节数，随后编码；具体字符集取决于该 Delphi 工程的字符串运行时/编译设置，不能未经验证就指定 UTF-8。
- DecodeString：解码到固定缓冲区后用 StrPas 读取 NUL 终止字符串。
- EncodeBuffer：只有 bufsize < BUFFERSIZE 才编码，否则返回空串。

**移植约束：** Kotlin 实现必须以 ByteArray 为底层数据模型，显式复刻位运算、$3C 偏移、NUL 终止、长度限制和异常输入行为。不能用 Base64、标准 6-bit 字符集或 UTF-8 字符串处理替代。当前尚未建立 Delphi 与 Kotlin 的黄金向量，因此算法移植仍属于阶段 0 待完成项，不得标记为已通过。


## RunGate 客户端帧解析与转发（已按函数体核验）

来源：[RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)，`SendServerMsg` 第 166-187 行，`ProcessUserPacket` 第 363-492 行。

- `SendServerMsg` 将 `RUNGATECODE`、Socket 句柄、Gate socket 索引、消息标识、用户列表索引和数据长度写入 `TMsgHeader`；总发送长度为 `nLen + SizeOf(TMsgHeader)`，头后紧跟原始数据字节。
- `ProcessUserPacket` 先按 Socket 索引范围、Socket 句柄一致性及错误计数校验会话；缓存上次未完成的文本片段，再与新收到片段拼接。
- 完整帧通过 `ArrestStringEx(sMsg, '#', '!', sData)` 提取。帧数据首字符作为包序号；重复序号增加错误计数。首字符剥离后，正文长度至少为 `DEFBLOCKSIZE` 才进入消息处理。
- 首次登录包（`boStartLogon`）作为完整 `#序号...!` 文本帧连同结尾 NUL 转发给 M2 侧；普通游戏包则先取前 `DEFBLOCKSIZE` 字节解码为 `TDefaultMessage`，剩余部分作为附加体。
- 对 `CM_SAY` 附加体，Gate 解码字符串、执行聊天过滤，再重新编码；其余消息附加体保持编码文本并与原始消息记录合并转发。
- 未提取完整帧的剩余文本保存在 `sSocData`，供下一次 Socket 读取继续拼接。超长缓存（超过 `MSGMAXLENGTH`）会被清空并将错误计数置为 99。

**移植边界：** 这是 RunGate 面向客户端的帧解析/转发逻辑；不可把它与 Gate↔M2Server 的二进制 `TMsgHeader` 混为一层。包序号的取值范围、回绕规则和服务端响应帧组装还需继续追踪。

## RunGate ↔ M2Server 二进制头实际写入点

`RunGate/Main.pas:166-186` 已确认 `TMsgHeader` 逐字段赋值并以 `Move` 原样复制整个 record 到发送缓冲区，后接 `nLen` 字节 payload；`nLength` 赋值为 payload 长度，不包含头部。由于 record 未 packed，线上头部仍需通过 Delphi 编译器布局或收发两端的实际长度校验确认，不能仅凭字段总和定案。
 注册连接事件。
- 客户端数据到达时，LoginGate 通过 `%A<socketHandle>/<payload># 阶段 0：Delphi 协议契约（初始核验版）

## 固定证据来源

Delphi 原始参考仓库：`lzxsz/MIR2`，commit `98711dad31567d9a7e272956f6c5a2487000848b`。

- [Common/Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas)
- [Common/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/EDcode.pas)
- [Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas)
- [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)

本文件只记录当前能从原始 Delphi 文件直接确认的字段和编号。文本协议的字符编码、完整字段长度和校验细节尚未逐项核完，不擅自补齐。

## 客户端/服务端共享消息记录

来源：`Common/Grobal2.pas:497-504`

| 字段 | Delphi 类型 | 字节数 | 记录内偏移 | 说明 |
|---|---:|---:|---:|---|
| Recog | Integer | 4 | 0 | 具体含义随消息类型变化 |
| Ident | Word | 2 | 4 | 消息 ID |
| Param | Word | 2 | 6 | 消息参数 |
| Tag | Word | 2 | 8 | 消息参数 |
| Series | Word | 2 | 10 | 消息参数 |
| 合计 | | **12** | 0-11 | `TDefaultMessage` |

字节序：Delphi 目标为 Windows/x86，当前源文件直接声明原生 Integer/Word 记录；按小端移植是平台兼容假设，仍需用 Delphi 实际发包/黄金样例确认，标记 `TODO_SOURCE_VERIFY`，不能只凭语言默认值冻结。

## 已核实角色/登录消息编号

来源：`Common/Grobal2.pas:114-118, 266-274`

| 方向 | 符号 | 十进制 ID | 用途（源码注释） | 状态 |
|---|---|---:|---|---|
| Client → Select | CM_QUERYCHR | 100 | 查询人物 | 已确认 |
| Client → Select | CM_NEWCHR | 101 | 新人物 | 已确认 |
| Client → Select | CM_DELCHR | 102 | 删除人物 | 已确认 |
| Client → Select | CM_SELCHR | 103 | 选择人物 | 已确认 |
| Client → Login | CM_SELECTSERVER | 104 | 选择服务器 | 已确认 |
| Client → Login | CM_IDPASSWORD | 2001 | 发送用户名/密码 | 已确认 |
| Client → Login | CM_ADDNEWUSER | 2002 | 新建账号（符号及编号已确认；字段待核） | 已确认编号 |
| Client → Login | CM_CHANGEPASSWORD | 2003 | 更改密码 | 已确认编号 |
| Client → Login | CM_UPDATEUSER | 2004 | 更新账号 | 已确认编号 |
| Server → Client | SM_QUERYCHR | 520 | 查询人物（2人窗口） | 已确认 |
| Server → Client | SM_NEWCHR_SUCCESS | 521 | 创建人物成功 | 已确认 |
| Server → Client | SM_NEWCHR_FAIL | 522 | 创建人物失败 | 已确认 |
| Server → Client | SM_DELCHR_SUCCESS | 523 | 删除人物成功 | 已确认 |
| Server → Client | SM_DELCHR_FAIL | 524 | 删除人物失败 | 已确认 |
| Server → Client | SM_STARTPLAY | 525 | 开始游戏 | 已确认 |
| Server → Client | SM_STARTFAIL | 526 | 进入游戏失败 | 已确认 |
| Server → Client | SM_QUERYCHR_FAIL | 527 | 查询人物失败 | 已确认 |
| Server → Client | SM_OUTOFCONNECTION | 528 | 连接已断开 | 已确认 |
| Server → Client | SM_PASSOK_SELECTSERVER | 529 | 用户名/密码验证通过 | 已确认 |
| Server → Client | SM_SELECTSERVER_OK | 530 | 服务器选择成功 | 已确认 |

注意：账号登录命令 CM_IDPASSWORD=2001 已从 Grobal2.pas:170-174 核实；ClMain.pas:2827-2835 显示其消息体为 EncodeString(uid + '/' + passwd)。

## 客户端发送方法核对

来源：`Client/ClMain.pas`

| 方法 | 行号 | 消息构造/附加内容 |
|---|---:|---|
| SendSocket | 2805-2813 | TCP 发送文本帧：`#` + 序列字符 + sendstr + `!` |
| SendLogin | 2827-2835 | `CM_IDPASSWORD` + `EncodeString(uid + '/' + passwd)` |
| SendSelectServer | 2856-2862 | `CM_SELECTSERVER` + `EncodeString(serverName)` |
| SendNewChr | 2872-2878 | `CM_NEWCHR` + `EncodeString(uid/name/hair/job/sex)` |
| SendQueryChr | 2880-2886 | `CM_QUERYCHR` + `EncodeString(LoginId + '/' + Certification)` |
| SendSelChr | 2896-2903 | `CM_SELCHR` + `EncodeString(LoginId + '/' + characterName)` |
| SendRunLogin | 2907 起 | 游戏服初始登录消息；完整函数体待逐行冻结 |

## 消息长度与共享地图常量\n\n来源：`Common/Grobal2.pas:58-64`。`DEFBLOCKSIZE=16`、`BUFFERSIZE=10000`、`LOGICALMAPUNIT=40`、`UNITX=48`、`UNITY=32`。注意 `DEFBLOCKSIZE` 是协议代码中用于判定默认消息编码块长度的常量；真实消息记录本身是 12 字节，编码后字符串长度及尾部行为仍需结合 EDcode 函数和调用处黄金样例验证。\n\n## 6-bit 编解码入口

来源：`Common/EDcode.pas:17-25`。

已确认公开 API：
- `EncodeMessage(TDefaultMessage): string`
- `DecodeMessage(string): TDefaultMessage`
- `EncodeString(string): string`
- `DecodeString(string): string`
- `EncodeBuffer(buffer, length): string`
- `DecodeBuffer(string, buffer, length)`
- `Encode6BitBuf` / `Decode6BitBuf`

当前可见编码实现中输出字符加常量 `$3C`，解码端相应减去 `$3C`；源文件还存在编译条件分支（`NEWMODE` 等）和掩码表。最终采用哪一分支，必须继续核实项目编译定义/配置，不能直接把二手文档中的“OLDMODE”当作已冻结事实。

## 编码封装行为（已确认入口）\n\n`EDcode.pas:228-234` 的 `DecodeMessage` 将输入字符串交给 `Decode6BitBuf`，再把 `SizeOf(TDefaultMessage)` 字节复制为消息记录。`EDcode.pas:249-254` 的 `DecodeString` 同样调用 `Decode6BitBuf`，并以 `StrPas` 取出结果；`EDcode.pas:304-309` 的 `EncodeString` 调用 `Encode6BitBuf` 后以 `StrPas` 生成字符串。解码目标缓冲区固定为 `BUFFERSIZE`。这些事实意味着字符串终止符和缓冲区长度属于兼容性边界，Kotlin 不能简单用 UTF-8 字符串替代原始字节。\n\n## TCP 文本帧

客户端发送封装：`ClMain.pas:2805-2813`，形式为 `#<sequence><encoded payload>!`；同一函数维护序列字符，完整循环/异常策略需再核验。

RunGate 的 `ProcessUserPacket` 负责累积接收数据、从 `#...!` 中取完整帧、检查序列号、提取消息块，并对至少包含 `DEFBLOCKSIZE` 数据的消息调用 `DecodeMessage`。相关处理在 [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas) 的 `ProcessUserPacket` 函数内；本阶段后续补精确行范围。

服务端向客户端帧格式是否始终省略序列号，需从 Gate 向客户端发送路径逐分支确认；此处不做全局断言。

## Gate ↔ 服务进程内部协议

确认原版至少存在独立 Gate 与服务进程，并通过各自 Socket 连接。内部消息包含不同文本/二进制协议，但当前尚未完成所有链路的原始函数核对。

| 链路 | 原版工程 | 当前状态 |
|---|---|---|
| LoginGate ↔ LoginSrv | LoginGate / LoginSrv | 待核消息边界、命令、字段和心跳 |
| SelGate ↔ DBServer | SelGate / DBServer | 待核角色请求、会话票据和响应字段 |
| RunGate ↔ M2Server | RunGate / M2Server | 待核 TMsgHeader 传输、长度语义、校验与 GM_DATA |
| M2Server ↔ DBServer | M2Server / DBServer | 待核存档/加载二进制结构和校验 |

## RunGate ↔ M2Server 头部结构（记录声明已确认）

来源：`Common/Grobal2.pas:1014-1020, 1035-1043`

`TMsgHeader` 字段声明：

| 字段 | Delphi 类型 | 顺序 |
|---|---|---:|
| dwCode | DWord | 1 |
| nSocket | Integer | 2 |
| wGSocketIdx | Word | 3 |
| wIdent | Word | 4 |
| wUserListIndex | Word | 5 |
| nLength | Integer | 6 |

GM 命令编号：GM_OPEN=1、GM_CLOSE=2、GM_CHECKSERVER=3、GM_CHECKCLIENT=4、GM_DATA=5、GM_SERVERUSERINDEX=6、GM_RECEIVE_OK=7（Grobal2.pas:1014-1020）。

**重要布局风险：** 该 record 未声明 packed。不能仅将字段大小相加后就断言线上头长；Delphi 对齐规则、目标编译器和实际读写方式必须从 RunGate/M2Server 收发函数核验。头长/填充字节当前标记 `TODO_SOURCE_VERIFY`。


## EDcode 6-bit 算法逐步核验（源码行级补充）

本节依据固定提交中的实际文件 [GameOfMir/GameCenter/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/GameCenter/EDcode.pas)，不是根据协议名称推断。

- Encode6BitBuf：每轮读取一个源字节；按当前剩余位数将其拆分为 6-bit 值；输出字符值为 6-bit 值加 $3C。每累计 3 个源字节输出 4 个编码字符；末尾不足整组时按剩余位数输出尾字符。
- Decode6BitBuf：输入字符先减 $3C 得到 6-bit 值；通过 nBitPos、nMadeBit 和 Masks[2..6] 重组原始字节；遇到小于 $3C 的字符会将输出位置归零并退出当前解码。
- EncodeMessage：先将 TDefaultMessage 原始内存复制到临时缓冲，再按 SizeOf(TDefaultMessage) 字节编码；不是把字段逐个转成文本。
- DecodeMessage：解码后直接 Move 固定 SizeOf(TDefaultMessage) 字节到记录变量。
- EncodeString：使用 Delphi string 的 Length 作为输入字节数，随后编码；具体字符集取决于该 Delphi 工程的字符串运行时/编译设置，不能未经验证就指定 UTF-8。
- DecodeString：解码到固定缓冲区后用 StrPas 读取 NUL 终止字符串。
- EncodeBuffer：只有 bufsize < BUFFERSIZE 才编码，否则返回空串。

**移植约束：** Kotlin 实现必须以 ByteArray 为底层数据模型，显式复刻位运算、$3C 偏移、NUL 终止、长度限制和异常输入行为。不能用 Base64、标准 6-bit 字符集或 UTF-8 字符串处理替代。当前尚未建立 Delphi 与 Kotlin 的黄金向量，因此算法移植仍属于阶段 0 待完成项，不得标记为已通过。


## RunGate 客户端帧解析与转发（已按函数体核验）

来源：[RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)，`SendServerMsg` 第 166-187 行，`ProcessUserPacket` 第 363-492 行。

- `SendServerMsg` 将 `RUNGATECODE`、Socket 句柄、Gate socket 索引、消息标识、用户列表索引和数据长度写入 `TMsgHeader`；总发送长度为 `nLen + SizeOf(TMsgHeader)`，头后紧跟原始数据字节。
- `ProcessUserPacket` 先按 Socket 索引范围、Socket 句柄一致性及错误计数校验会话；缓存上次未完成的文本片段，再与新收到片段拼接。
- 完整帧通过 `ArrestStringEx(sMsg, '#', '!', sData)` 提取。帧数据首字符作为包序号；重复序号增加错误计数。首字符剥离后，正文长度至少为 `DEFBLOCKSIZE` 才进入消息处理。
- 首次登录包（`boStartLogon`）作为完整 `#序号...!` 文本帧连同结尾 NUL 转发给 M2 侧；普通游戏包则先取前 `DEFBLOCKSIZE` 字节解码为 `TDefaultMessage`，剩余部分作为附加体。
- 对 `CM_SAY` 附加体，Gate 解码字符串、执行聊天过滤，再重新编码；其余消息附加体保持编码文本并与原始消息记录合并转发。
- 未提取完整帧的剩余文本保存在 `sSocData`，供下一次 Socket 读取继续拼接。超长缓存（超过 `MSGMAXLENGTH`）会被清空并将错误计数置为 99。

**移植边界：** 这是 RunGate 面向客户端的帧解析/转发逻辑；不可把它与 Gate↔M2Server 的二进制 `TMsgHeader` 混为一层。包序号的取值范围、回绕规则和服务端响应帧组装还需继续追踪。

## RunGate ↔ M2Server 二进制头实际写入点

`RunGate/Main.pas:166-186` 已确认 `TMsgHeader` 逐字段赋值并以 `Move` 原样复制整个 record 到发送缓冲区，后接 `nLen` 字节 payload；`nLength` 赋值为 payload 长度，不包含头部。由于 record 未 packed，线上头部仍需通过 Delphi 编译器布局或收发两端的实际长度校验确认，不能仅凭字段总和定案。
 形式转发给 LoginSrv。若发现 `*` 流控标记，会先去掉标记并恢复该会话发送可用状态。
- LoginSrv 回传的数据由 LoginGate 累积到字符串缓存，以 `%` 和 `# 阶段 0：Delphi 协议契约（初始核验版）

## 固定证据来源

Delphi 原始参考仓库：`lzxsz/MIR2`，commit `98711dad31567d9a7e272956f6c5a2487000848b`。

- [Common/Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas)
- [Common/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/EDcode.pas)
- [Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas)
- [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)

本文件只记录当前能从原始 Delphi 文件直接确认的字段和编号。文本协议的字符编码、完整字段长度和校验细节尚未逐项核完，不擅自补齐。

## 客户端/服务端共享消息记录

来源：`Common/Grobal2.pas:497-504`

| 字段 | Delphi 类型 | 字节数 | 记录内偏移 | 说明 |
|---|---:|---:|---:|---|
| Recog | Integer | 4 | 0 | 具体含义随消息类型变化 |
| Ident | Word | 2 | 4 | 消息 ID |
| Param | Word | 2 | 6 | 消息参数 |
| Tag | Word | 2 | 8 | 消息参数 |
| Series | Word | 2 | 10 | 消息参数 |
| 合计 | | **12** | 0-11 | `TDefaultMessage` |

字节序：Delphi 目标为 Windows/x86，当前源文件直接声明原生 Integer/Word 记录；按小端移植是平台兼容假设，仍需用 Delphi 实际发包/黄金样例确认，标记 `TODO_SOURCE_VERIFY`，不能只凭语言默认值冻结。

## 已核实角色/登录消息编号

来源：`Common/Grobal2.pas:114-118, 266-274`

| 方向 | 符号 | 十进制 ID | 用途（源码注释） | 状态 |
|---|---|---:|---|---|
| Client → Select | CM_QUERYCHR | 100 | 查询人物 | 已确认 |
| Client → Select | CM_NEWCHR | 101 | 新人物 | 已确认 |
| Client → Select | CM_DELCHR | 102 | 删除人物 | 已确认 |
| Client → Select | CM_SELCHR | 103 | 选择人物 | 已确认 |
| Client → Login | CM_SELECTSERVER | 104 | 选择服务器 | 已确认 |
| Client → Login | CM_IDPASSWORD | 2001 | 发送用户名/密码 | 已确认 |
| Client → Login | CM_ADDNEWUSER | 2002 | 新建账号（符号及编号已确认；字段待核） | 已确认编号 |
| Client → Login | CM_CHANGEPASSWORD | 2003 | 更改密码 | 已确认编号 |
| Client → Login | CM_UPDATEUSER | 2004 | 更新账号 | 已确认编号 |
| Server → Client | SM_QUERYCHR | 520 | 查询人物（2人窗口） | 已确认 |
| Server → Client | SM_NEWCHR_SUCCESS | 521 | 创建人物成功 | 已确认 |
| Server → Client | SM_NEWCHR_FAIL | 522 | 创建人物失败 | 已确认 |
| Server → Client | SM_DELCHR_SUCCESS | 523 | 删除人物成功 | 已确认 |
| Server → Client | SM_DELCHR_FAIL | 524 | 删除人物失败 | 已确认 |
| Server → Client | SM_STARTPLAY | 525 | 开始游戏 | 已确认 |
| Server → Client | SM_STARTFAIL | 526 | 进入游戏失败 | 已确认 |
| Server → Client | SM_QUERYCHR_FAIL | 527 | 查询人物失败 | 已确认 |
| Server → Client | SM_OUTOFCONNECTION | 528 | 连接已断开 | 已确认 |
| Server → Client | SM_PASSOK_SELECTSERVER | 529 | 用户名/密码验证通过 | 已确认 |
| Server → Client | SM_SELECTSERVER_OK | 530 | 服务器选择成功 | 已确认 |

注意：账号登录命令 CM_IDPASSWORD=2001 已从 Grobal2.pas:170-174 核实；ClMain.pas:2827-2835 显示其消息体为 EncodeString(uid + '/' + passwd)。

## 客户端发送方法核对

来源：`Client/ClMain.pas`

| 方法 | 行号 | 消息构造/附加内容 |
|---|---:|---|
| SendSocket | 2805-2813 | TCP 发送文本帧：`#` + 序列字符 + sendstr + `!` |
| SendLogin | 2827-2835 | `CM_IDPASSWORD` + `EncodeString(uid + '/' + passwd)` |
| SendSelectServer | 2856-2862 | `CM_SELECTSERVER` + `EncodeString(serverName)` |
| SendNewChr | 2872-2878 | `CM_NEWCHR` + `EncodeString(uid/name/hair/job/sex)` |
| SendQueryChr | 2880-2886 | `CM_QUERYCHR` + `EncodeString(LoginId + '/' + Certification)` |
| SendSelChr | 2896-2903 | `CM_SELCHR` + `EncodeString(LoginId + '/' + characterName)` |
| SendRunLogin | 2907 起 | 游戏服初始登录消息；完整函数体待逐行冻结 |

## 消息长度与共享地图常量\n\n来源：`Common/Grobal2.pas:58-64`。`DEFBLOCKSIZE=16`、`BUFFERSIZE=10000`、`LOGICALMAPUNIT=40`、`UNITX=48`、`UNITY=32`。注意 `DEFBLOCKSIZE` 是协议代码中用于判定默认消息编码块长度的常量；真实消息记录本身是 12 字节，编码后字符串长度及尾部行为仍需结合 EDcode 函数和调用处黄金样例验证。\n\n## 6-bit 编解码入口

来源：`Common/EDcode.pas:17-25`。

已确认公开 API：
- `EncodeMessage(TDefaultMessage): string`
- `DecodeMessage(string): TDefaultMessage`
- `EncodeString(string): string`
- `DecodeString(string): string`
- `EncodeBuffer(buffer, length): string`
- `DecodeBuffer(string, buffer, length)`
- `Encode6BitBuf` / `Decode6BitBuf`

当前可见编码实现中输出字符加常量 `$3C`，解码端相应减去 `$3C`；源文件还存在编译条件分支（`NEWMODE` 等）和掩码表。最终采用哪一分支，必须继续核实项目编译定义/配置，不能直接把二手文档中的“OLDMODE”当作已冻结事实。

## 编码封装行为（已确认入口）\n\n`EDcode.pas:228-234` 的 `DecodeMessage` 将输入字符串交给 `Decode6BitBuf`，再把 `SizeOf(TDefaultMessage)` 字节复制为消息记录。`EDcode.pas:249-254` 的 `DecodeString` 同样调用 `Decode6BitBuf`，并以 `StrPas` 取出结果；`EDcode.pas:304-309` 的 `EncodeString` 调用 `Encode6BitBuf` 后以 `StrPas` 生成字符串。解码目标缓冲区固定为 `BUFFERSIZE`。这些事实意味着字符串终止符和缓冲区长度属于兼容性边界，Kotlin 不能简单用 UTF-8 字符串替代原始字节。\n\n## TCP 文本帧

客户端发送封装：`ClMain.pas:2805-2813`，形式为 `#<sequence><encoded payload>!`；同一函数维护序列字符，完整循环/异常策略需再核验。

RunGate 的 `ProcessUserPacket` 负责累积接收数据、从 `#...!` 中取完整帧、检查序列号、提取消息块，并对至少包含 `DEFBLOCKSIZE` 数据的消息调用 `DecodeMessage`。相关处理在 [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas) 的 `ProcessUserPacket` 函数内；本阶段后续补精确行范围。

服务端向客户端帧格式是否始终省略序列号，需从 Gate 向客户端发送路径逐分支确认；此处不做全局断言。

## Gate ↔ 服务进程内部协议

确认原版至少存在独立 Gate 与服务进程，并通过各自 Socket 连接。内部消息包含不同文本/二进制协议，但当前尚未完成所有链路的原始函数核对。

| 链路 | 原版工程 | 当前状态 |
|---|---|---|
| LoginGate ↔ LoginSrv | LoginGate / LoginSrv | 待核消息边界、命令、字段和心跳 |
| SelGate ↔ DBServer | SelGate / DBServer | 待核角色请求、会话票据和响应字段 |
| RunGate ↔ M2Server | RunGate / M2Server | 待核 TMsgHeader 传输、长度语义、校验与 GM_DATA |
| M2Server ↔ DBServer | M2Server / DBServer | 待核存档/加载二进制结构和校验 |

## RunGate ↔ M2Server 头部结构（记录声明已确认）

来源：`Common/Grobal2.pas:1014-1020, 1035-1043`

`TMsgHeader` 字段声明：

| 字段 | Delphi 类型 | 顺序 |
|---|---|---:|
| dwCode | DWord | 1 |
| nSocket | Integer | 2 |
| wGSocketIdx | Word | 3 |
| wIdent | Word | 4 |
| wUserListIndex | Word | 5 |
| nLength | Integer | 6 |

GM 命令编号：GM_OPEN=1、GM_CLOSE=2、GM_CHECKSERVER=3、GM_CHECKCLIENT=4、GM_DATA=5、GM_SERVERUSERINDEX=6、GM_RECEIVE_OK=7（Grobal2.pas:1014-1020）。

**重要布局风险：** 该 record 未声明 packed。不能仅将字段大小相加后就断言线上头长；Delphi 对齐规则、目标编译器和实际读写方式必须从 RunGate/M2Server 收发函数核验。头长/填充字节当前标记 `TODO_SOURCE_VERIFY`。


## EDcode 6-bit 算法逐步核验（源码行级补充）

本节依据固定提交中的实际文件 [GameOfMir/GameCenter/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/GameCenter/EDcode.pas)，不是根据协议名称推断。

- Encode6BitBuf：每轮读取一个源字节；按当前剩余位数将其拆分为 6-bit 值；输出字符值为 6-bit 值加 $3C。每累计 3 个源字节输出 4 个编码字符；末尾不足整组时按剩余位数输出尾字符。
- Decode6BitBuf：输入字符先减 $3C 得到 6-bit 值；通过 nBitPos、nMadeBit 和 Masks[2..6] 重组原始字节；遇到小于 $3C 的字符会将输出位置归零并退出当前解码。
- EncodeMessage：先将 TDefaultMessage 原始内存复制到临时缓冲，再按 SizeOf(TDefaultMessage) 字节编码；不是把字段逐个转成文本。
- DecodeMessage：解码后直接 Move 固定 SizeOf(TDefaultMessage) 字节到记录变量。
- EncodeString：使用 Delphi string 的 Length 作为输入字节数，随后编码；具体字符集取决于该 Delphi 工程的字符串运行时/编译设置，不能未经验证就指定 UTF-8。
- DecodeString：解码到固定缓冲区后用 StrPas 读取 NUL 终止字符串。
- EncodeBuffer：只有 bufsize < BUFFERSIZE 才编码，否则返回空串。

**移植约束：** Kotlin 实现必须以 ByteArray 为底层数据模型，显式复刻位运算、$3C 偏移、NUL 终止、长度限制和异常输入行为。不能用 Base64、标准 6-bit 字符集或 UTF-8 字符串处理替代。当前尚未建立 Delphi 与 Kotlin 的黄金向量，因此算法移植仍属于阶段 0 待完成项，不得标记为已通过。


## RunGate 客户端帧解析与转发（已按函数体核验）

来源：[RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)，`SendServerMsg` 第 166-187 行，`ProcessUserPacket` 第 363-492 行。

- `SendServerMsg` 将 `RUNGATECODE`、Socket 句柄、Gate socket 索引、消息标识、用户列表索引和数据长度写入 `TMsgHeader`；总发送长度为 `nLen + SizeOf(TMsgHeader)`，头后紧跟原始数据字节。
- `ProcessUserPacket` 先按 Socket 索引范围、Socket 句柄一致性及错误计数校验会话；缓存上次未完成的文本片段，再与新收到片段拼接。
- 完整帧通过 `ArrestStringEx(sMsg, '#', '!', sData)` 提取。帧数据首字符作为包序号；重复序号增加错误计数。首字符剥离后，正文长度至少为 `DEFBLOCKSIZE` 才进入消息处理。
- 首次登录包（`boStartLogon`）作为完整 `#序号...!` 文本帧连同结尾 NUL 转发给 M2 侧；普通游戏包则先取前 `DEFBLOCKSIZE` 字节解码为 `TDefaultMessage`，剩余部分作为附加体。
- 对 `CM_SAY` 附加体，Gate 解码字符串、执行聊天过滤，再重新编码；其余消息附加体保持编码文本并与原始消息记录合并转发。
- 未提取完整帧的剩余文本保存在 `sSocData`，供下一次 Socket 读取继续拼接。超长缓存（超过 `MSGMAXLENGTH`）会被清空并将错误计数置为 99。

**移植边界：** 这是 RunGate 面向客户端的帧解析/转发逻辑；不可把它与 Gate↔M2Server 的二进制 `TMsgHeader` 混为一层。包序号的取值范围、回绕规则和服务端响应帧组装还需继续追踪。

## RunGate ↔ M2Server 二进制头实际写入点

`RunGate/Main.pas:166-186` 已确认 `TMsgHeader` 逐字段赋值并以 `Move` 原样复制整个 record 到发送缓冲区，后接 `nLen` 字节 payload；`nLength` 赋值为 payload 长度，不包含头部。由于 record 未 packed，线上头部仍需通过 Delphi 编译器布局或收发两端的实际长度校验确认，不能仅凭字段总和定案。
 作为控制帧边界。`+` 开头的控制消息用于心跳/关闭：`+-<handle>` 关闭对应客户端；其他 `+...` 消息刷新上游心跳时间。
- 普通上游消息按首个 `/` 拆出 SocketHandle，再按句柄找到会话，将 payload 入队后由 `SendUserMsg` 发给对应客户端。
- LoginGate 每 2 秒发送 `%--# 阶段 0：Delphi 协议契约（初始核验版）

## 固定证据来源

Delphi 原始参考仓库：`lzxsz/MIR2`，commit `98711dad31567d9a7e272956f6c5a2487000848b`。

- [Common/Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas)
- [Common/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/EDcode.pas)
- [Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas)
- [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)

本文件只记录当前能从原始 Delphi 文件直接确认的字段和编号。文本协议的字符编码、完整字段长度和校验细节尚未逐项核完，不擅自补齐。

## 客户端/服务端共享消息记录

来源：`Common/Grobal2.pas:497-504`

| 字段 | Delphi 类型 | 字节数 | 记录内偏移 | 说明 |
|---|---:|---:|---:|---|
| Recog | Integer | 4 | 0 | 具体含义随消息类型变化 |
| Ident | Word | 2 | 4 | 消息 ID |
| Param | Word | 2 | 6 | 消息参数 |
| Tag | Word | 2 | 8 | 消息参数 |
| Series | Word | 2 | 10 | 消息参数 |
| 合计 | | **12** | 0-11 | `TDefaultMessage` |

字节序：Delphi 目标为 Windows/x86，当前源文件直接声明原生 Integer/Word 记录；按小端移植是平台兼容假设，仍需用 Delphi 实际发包/黄金样例确认，标记 `TODO_SOURCE_VERIFY`，不能只凭语言默认值冻结。

## 已核实角色/登录消息编号

来源：`Common/Grobal2.pas:114-118, 266-274`

| 方向 | 符号 | 十进制 ID | 用途（源码注释） | 状态 |
|---|---|---:|---|---|
| Client → Select | CM_QUERYCHR | 100 | 查询人物 | 已确认 |
| Client → Select | CM_NEWCHR | 101 | 新人物 | 已确认 |
| Client → Select | CM_DELCHR | 102 | 删除人物 | 已确认 |
| Client → Select | CM_SELCHR | 103 | 选择人物 | 已确认 |
| Client → Login | CM_SELECTSERVER | 104 | 选择服务器 | 已确认 |
| Client → Login | CM_IDPASSWORD | 2001 | 发送用户名/密码 | 已确认 |
| Client → Login | CM_ADDNEWUSER | 2002 | 新建账号（符号及编号已确认；字段待核） | 已确认编号 |
| Client → Login | CM_CHANGEPASSWORD | 2003 | 更改密码 | 已确认编号 |
| Client → Login | CM_UPDATEUSER | 2004 | 更新账号 | 已确认编号 |
| Server → Client | SM_QUERYCHR | 520 | 查询人物（2人窗口） | 已确认 |
| Server → Client | SM_NEWCHR_SUCCESS | 521 | 创建人物成功 | 已确认 |
| Server → Client | SM_NEWCHR_FAIL | 522 | 创建人物失败 | 已确认 |
| Server → Client | SM_DELCHR_SUCCESS | 523 | 删除人物成功 | 已确认 |
| Server → Client | SM_DELCHR_FAIL | 524 | 删除人物失败 | 已确认 |
| Server → Client | SM_STARTPLAY | 525 | 开始游戏 | 已确认 |
| Server → Client | SM_STARTFAIL | 526 | 进入游戏失败 | 已确认 |
| Server → Client | SM_QUERYCHR_FAIL | 527 | 查询人物失败 | 已确认 |
| Server → Client | SM_OUTOFCONNECTION | 528 | 连接已断开 | 已确认 |
| Server → Client | SM_PASSOK_SELECTSERVER | 529 | 用户名/密码验证通过 | 已确认 |
| Server → Client | SM_SELECTSERVER_OK | 530 | 服务器选择成功 | 已确认 |

注意：账号登录命令 CM_IDPASSWORD=2001 已从 Grobal2.pas:170-174 核实；ClMain.pas:2827-2835 显示其消息体为 EncodeString(uid + '/' + passwd)。

## 客户端发送方法核对

来源：`Client/ClMain.pas`

| 方法 | 行号 | 消息构造/附加内容 |
|---|---:|---|
| SendSocket | 2805-2813 | TCP 发送文本帧：`#` + 序列字符 + sendstr + `!` |
| SendLogin | 2827-2835 | `CM_IDPASSWORD` + `EncodeString(uid + '/' + passwd)` |
| SendSelectServer | 2856-2862 | `CM_SELECTSERVER` + `EncodeString(serverName)` |
| SendNewChr | 2872-2878 | `CM_NEWCHR` + `EncodeString(uid/name/hair/job/sex)` |
| SendQueryChr | 2880-2886 | `CM_QUERYCHR` + `EncodeString(LoginId + '/' + Certification)` |
| SendSelChr | 2896-2903 | `CM_SELCHR` + `EncodeString(LoginId + '/' + characterName)` |
| SendRunLogin | 2907 起 | 游戏服初始登录消息；完整函数体待逐行冻结 |

## 消息长度与共享地图常量\n\n来源：`Common/Grobal2.pas:58-64`。`DEFBLOCKSIZE=16`、`BUFFERSIZE=10000`、`LOGICALMAPUNIT=40`、`UNITX=48`、`UNITY=32`。注意 `DEFBLOCKSIZE` 是协议代码中用于判定默认消息编码块长度的常量；真实消息记录本身是 12 字节，编码后字符串长度及尾部行为仍需结合 EDcode 函数和调用处黄金样例验证。\n\n## 6-bit 编解码入口

来源：`Common/EDcode.pas:17-25`。

已确认公开 API：
- `EncodeMessage(TDefaultMessage): string`
- `DecodeMessage(string): TDefaultMessage`
- `EncodeString(string): string`
- `DecodeString(string): string`
- `EncodeBuffer(buffer, length): string`
- `DecodeBuffer(string, buffer, length)`
- `Encode6BitBuf` / `Decode6BitBuf`

当前可见编码实现中输出字符加常量 `$3C`，解码端相应减去 `$3C`；源文件还存在编译条件分支（`NEWMODE` 等）和掩码表。最终采用哪一分支，必须继续核实项目编译定义/配置，不能直接把二手文档中的“OLDMODE”当作已冻结事实。

## 编码封装行为（已确认入口）\n\n`EDcode.pas:228-234` 的 `DecodeMessage` 将输入字符串交给 `Decode6BitBuf`，再把 `SizeOf(TDefaultMessage)` 字节复制为消息记录。`EDcode.pas:249-254` 的 `DecodeString` 同样调用 `Decode6BitBuf`，并以 `StrPas` 取出结果；`EDcode.pas:304-309` 的 `EncodeString` 调用 `Encode6BitBuf` 后以 `StrPas` 生成字符串。解码目标缓冲区固定为 `BUFFERSIZE`。这些事实意味着字符串终止符和缓冲区长度属于兼容性边界，Kotlin 不能简单用 UTF-8 字符串替代原始字节。\n\n## TCP 文本帧

客户端发送封装：`ClMain.pas:2805-2813`，形式为 `#<sequence><encoded payload>!`；同一函数维护序列字符，完整循环/异常策略需再核验。

RunGate 的 `ProcessUserPacket` 负责累积接收数据、从 `#...!` 中取完整帧、检查序列号、提取消息块，并对至少包含 `DEFBLOCKSIZE` 数据的消息调用 `DecodeMessage`。相关处理在 [RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas) 的 `ProcessUserPacket` 函数内；本阶段后续补精确行范围。

服务端向客户端帧格式是否始终省略序列号，需从 Gate 向客户端发送路径逐分支确认；此处不做全局断言。

## Gate ↔ 服务进程内部协议

确认原版至少存在独立 Gate 与服务进程，并通过各自 Socket 连接。内部消息包含不同文本/二进制协议，但当前尚未完成所有链路的原始函数核对。

| 链路 | 原版工程 | 当前状态 |
|---|---|---|
| LoginGate ↔ LoginSrv | LoginGate / LoginSrv | 待核消息边界、命令、字段和心跳 |
| SelGate ↔ DBServer | SelGate / DBServer | 待核角色请求、会话票据和响应字段 |
| RunGate ↔ M2Server | RunGate / M2Server | 待核 TMsgHeader 传输、长度语义、校验与 GM_DATA |
| M2Server ↔ DBServer | M2Server / DBServer | 待核存档/加载二进制结构和校验 |

## RunGate ↔ M2Server 头部结构（记录声明已确认）

来源：`Common/Grobal2.pas:1014-1020, 1035-1043`

`TMsgHeader` 字段声明：

| 字段 | Delphi 类型 | 顺序 |
|---|---|---:|
| dwCode | DWord | 1 |
| nSocket | Integer | 2 |
| wGSocketIdx | Word | 3 |
| wIdent | Word | 4 |
| wUserListIndex | Word | 5 |
| nLength | Integer | 6 |

GM 命令编号：GM_OPEN=1、GM_CLOSE=2、GM_CHECKSERVER=3、GM_CHECKCLIENT=4、GM_DATA=5、GM_SERVERUSERINDEX=6、GM_RECEIVE_OK=7（Grobal2.pas:1014-1020）。

**重要布局风险：** 该 record 未声明 packed。不能仅将字段大小相加后就断言线上头长；Delphi 对齐规则、目标编译器和实际读写方式必须从 RunGate/M2Server 收发函数核验。头长/填充字节当前标记 `TODO_SOURCE_VERIFY`。


## EDcode 6-bit 算法逐步核验（源码行级补充）

本节依据固定提交中的实际文件 [GameOfMir/GameCenter/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/GameCenter/EDcode.pas)，不是根据协议名称推断。

- Encode6BitBuf：每轮读取一个源字节；按当前剩余位数将其拆分为 6-bit 值；输出字符值为 6-bit 值加 $3C。每累计 3 个源字节输出 4 个编码字符；末尾不足整组时按剩余位数输出尾字符。
- Decode6BitBuf：输入字符先减 $3C 得到 6-bit 值；通过 nBitPos、nMadeBit 和 Masks[2..6] 重组原始字节；遇到小于 $3C 的字符会将输出位置归零并退出当前解码。
- EncodeMessage：先将 TDefaultMessage 原始内存复制到临时缓冲，再按 SizeOf(TDefaultMessage) 字节编码；不是把字段逐个转成文本。
- DecodeMessage：解码后直接 Move 固定 SizeOf(TDefaultMessage) 字节到记录变量。
- EncodeString：使用 Delphi string 的 Length 作为输入字节数，随后编码；具体字符集取决于该 Delphi 工程的字符串运行时/编译设置，不能未经验证就指定 UTF-8。
- DecodeString：解码到固定缓冲区后用 StrPas 读取 NUL 终止字符串。
- EncodeBuffer：只有 bufsize < BUFFERSIZE 才编码，否则返回空串。

**移植约束：** Kotlin 实现必须以 ByteArray 为底层数据模型，显式复刻位运算、$3C 偏移、NUL 终止、长度限制和异常输入行为。不能用 Base64、标准 6-bit 字符集或 UTF-8 字符串处理替代。当前尚未建立 Delphi 与 Kotlin 的黄金向量，因此算法移植仍属于阶段 0 待完成项，不得标记为已通过。


## RunGate 客户端帧解析与转发（已按函数体核验）

来源：[RunGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/RunGate/Main.pas)，`SendServerMsg` 第 166-187 行，`ProcessUserPacket` 第 363-492 行。

- `SendServerMsg` 将 `RUNGATECODE`、Socket 句柄、Gate socket 索引、消息标识、用户列表索引和数据长度写入 `TMsgHeader`；总发送长度为 `nLen + SizeOf(TMsgHeader)`，头后紧跟原始数据字节。
- `ProcessUserPacket` 先按 Socket 索引范围、Socket 句柄一致性及错误计数校验会话；缓存上次未完成的文本片段，再与新收到片段拼接。
- 完整帧通过 `ArrestStringEx(sMsg, '#', '!', sData)` 提取。帧数据首字符作为包序号；重复序号增加错误计数。首字符剥离后，正文长度至少为 `DEFBLOCKSIZE` 才进入消息处理。
- 首次登录包（`boStartLogon`）作为完整 `#序号...!` 文本帧连同结尾 NUL 转发给 M2 侧；普通游戏包则先取前 `DEFBLOCKSIZE` 字节解码为 `TDefaultMessage`，剩余部分作为附加体。
- 对 `CM_SAY` 附加体，Gate 解码字符串、执行聊天过滤，再重新编码；其余消息附加体保持编码文本并与原始消息记录合并转发。
- 未提取完整帧的剩余文本保存在 `sSocData`，供下一次 Socket 读取继续拼接。超长缓存（超过 `MSGMAXLENGTH`）会被清空并将错误计数置为 99。

**移植边界：** 这是 RunGate 面向客户端的帧解析/转发逻辑；不可把它与 Gate↔M2Server 的二进制 `TMsgHeader` 混为一层。包序号的取值范围、回绕规则和服务端响应帧组装还需继续追踪。

## RunGate ↔ M2Server 二进制头实际写入点

`RunGate/Main.pas:166-186` 已确认 `TMsgHeader` 逐字段赋值并以 `Move` 原样复制整个 record 到发送缓冲区，后接 `nLen` 字节 payload；`nLength` 赋值为 payload 长度，不包含头部。由于 record 未 packed，线上头部仍需通过 Delphi 编译器布局或收发两端的实际长度校验确认，不能仅凭字段总和定案。
 心跳；超过 10 秒未收到有效上游心跳则关闭上游连接并置超时状态。未连接时按 1 秒间隔重连（该代码注释保留了旧的 30 秒值，但实际条件是 1000ms）。
- 客户端会话连接检查默认 `dwKeepConnectTimeOut=60*1000`；SendUserMsg 在累计发送长度达到 250 后插入 `*` 流控标记，达到 512 后暂停发送 3 秒。该阈值属于 LoginGate 当前实现行为，不等同于客户端协议包最大长度。

**当前冻结范围：** 以上仅冻结 LoginGate 外层控制帧的可见结构和定时行为。账号认证请求/响应的业务 payload 字段仍需追踪 LoginSrv 的解析函数，不能把 `%A` 外层封装误认为账号协议本身。

## 阶段 0 尚未冻结的协议项

- 账号消息的固定 record 字段布局、EncodeBuffer 精确长度和字符集；已核实的登录/注册/改密/选服字段说明见上文。
- 每条 CM/SM 的 Recog/Param/Tag/Series 语义。
- 字符串/二进制附加体长度、字符编码、终止符和边界情况。
- 6-bit 编译分支与所有解码异常行为。
- 客户端接收帧的粘包、半包和序列号回绕规则。
- Gate 与 DBServer/M2Server 的内部协议，以及 SelGate 后续角色业务消息（角色列表、创建、删除、选择）。
- TMsgHeader 的真实线上布局、校验和长度定义。
- 心跳间隔、超时和重复登录策略。

这些项目完成前，不生成共享协议 Kotlin 实现。


## LoginSrv 账号认证与选服业务链（源码函数体核验）

来源：[LoginSrv/LMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/LoginSrv/LMain.pas)，固定提交 `98711dad31567d9a7e272956f6c5a2487000848b`。

### 统一业务分发

- `DecodeUserData` 以 `#...!` 为帧边界提取数据；完整消息至少达到 `DEFBLOCKSIZE + 1` 后，去掉帧序号首字符，再交给 `ProcessUserMsg`。
- `ProcessUserMsg` 将前 `DEFBLOCKSIZE` 字符解码为 `TDefaultMessage`，剩余部分作为附加数据 `sData`。业务分派至少明确覆盖 `CM_SELECTSERVER`、`CM_PROTOCOL`、`CM_IDPASSWORD`、`CM_ADDNEWUSER`、`CM_CHANGEPASSWORD` 等；账号创建和改密有 5 秒操作间隔限制。
- 登录、注册、改密等消息编号来自消息头 `Ident`，而不是附加体字符串前缀。具体字段仍必须按每个处理函数单独解释。

### 账号登录 CM_IDPASSWORD

- 附加体先经 `DecodeString` 解码，再按 `/` 分隔为账号和密码；源码的 `GetValidStr3` 调用顺序是先取密码到 `sPassword`，再把账号写入 `sLoginID`。
- 账号记录通过账号索引读取；密码相同才成功。错误次数达到限制时按源码计时条件返回锁定错误；密码错误会递增错误次数并记录操作 tick。
- 同一账号已有在线会话时，服务端先执行 `SessionKick`，本次登录结果改为重复登录错误。
- 成功时分配 SessionID，登记账号/IP/付费状态，并发送 `SM_PASSOK_SELECTSERVER`。消息头的参数包含服务器数量及账号/IP 计费字段；消息头后附加 `EncodeString(GetServerListInfo)`。
- 服务器列表附加字符串按每项 `服务器名/状态/` 拼接。服务端列表内容来自当前 LoginSrv 的 `ServerNameList` 和 `FrmMasSoc.ServerStatus`，不是客户端硬编码列表。
- 如果账号记录缺少用户名称或第二组安全问答，服务端先发送 `SM_NEEDUPDATE_ACCOUNT`，并附加编码后的 `TUserEntry` 数据；这不是登录失败响应。

### 注册 CM_ADDNEWUSER

- 注册附加体不是简单的账号/密码文本。服务端先按 `GetCodeMsgSize(SizeOf(TUserEntry) * 4/3)` 将附加体拆成两段，再分别调用 `DecodeBuffer` 解码到 `TUserEntry` 和 `TUserEntryAdd`。
- 账号名通过 `CheckAccountName` 校验；账号数据库中不存在该账号才写入 `TAccountDBRecord`。
- 成功响应为 `SM_NEWID_SUCCESS`，失败响应为 `SM_NEWID_FAIL`，错误码来自数据库/账号名校验分支。
- 两段缓冲区的精确字节长度、record packing 和 Delphi 字符串字段布局仍需追踪 `LSShare.pas` 与 `GetCodeMsgSize/DecodeBuffer` 定义，当前不把它们猜成 UTF-8 JSON。

### 修改密码 CM_CHANGEPASSWORD

- 附加体经 `DecodeString` 后按制表符 `#9` 分成账号、旧密码、新密码（源码调用顺序依次写入 `sLoginID`、`sOldPassword`、`sNewPassword`）。
- 新密码长度至少 3；账号记录存在且旧密码匹配才更新密码。
- 成功响应 `SM_CHGPASSWD_SUCCESS`，失败响应 `SM_CHGPASSWD_FAIL`；失败码包括密码错误/频率锁定等分支。
- 处理入口还要求用户尚未登录，并受 5 秒操作间隔控制。

### 选服 CM_SELECTSERVER

- 附加体经 `DecodeString` 解码为服务器名称。
- 必须已有有效账号会话，且服务器名称非空；服务端从路由配置选择一个启用的 SelGate，选择索引按可用网关轮换。
- 服务端先向 GameCenter/M2 管理通信层发送 `SS_OPENSESSION`，附加内容为 `账号/SessionID/付费标志/计费模式/用户IP`。
- 成功响应 `SM_SELECTSERVER_OK` 的消息头参数包含 SessionID；后附加编码字符串 `SelGateIP/端口/SessionID`。若目标游戏服已满则返回 `SM_STARTFAIL` 并撤销选服状态。
- 该响应中的地址/端口是客户端后续连接游戏网关所需的路由数据，不是 M2 地图服务器地址。

### LoginSrv 对客户端的外层响应封装

- `SendGateMsg` 实际发送文本为 `%<sockIndex>/#<encoded-message>!$`。其中 `%.../$` 是 LoginGate 控制层路由封装，内部 `#...!` 才是客户端消息帧。
- 因此客户端登录阶段至少存在三层：LoginSrv 业务消息体、`#...!` 客户端消息帧、`%sockIndex/...$` LoginGate 会话转发封装。实现时必须分别处理，不能把整串当成一个普通字符串协议。

**阶段 0 冻结状态：** 登录账号解析、成功服务器列表响应、注册数据双 record 拆分、改密字段分隔、选服路由响应和 LoginSrv→LoginGate 封装已从函数体核实；尚未核实的 record 精确布局、缓冲编码字节长度、SelGate 后续角色选择/创建/删除消息及客户端收到响应后的状态迁移仍保持待核验。


## SelGate 角色网关外层转发（与 LoginGate 区分）

来源：[SelGate/Main.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/SelGate/Main.pas)，固定提交 `98711dad31567d9a7e272956f6c5a2487000848b`。

- SelGate 对客户端开放角色网关监听端口，同时主动连接上游 LoginSrv；连接成功后重置会话数组并标记 Gate/Server 就绪。
- 客户端数据由 `ServerSocketClientRead` 接收，按 Socket 索引定位会话；发现 `*` 流控标记时剥除标记并恢复该会话的发送可用状态，然后以 `%A<SocketHandle>/<payload>$` 转发到上游 LoginSrv。
- 上游数据由 `ClientSocketRead` 放入消息队列；`DecodeTimerTimer` 以 `%` 和 `$` 提取完整控制帧，`+-<SocketHandle>` 表示关闭指定客户端连接，其他 `+...` 控制帧刷新心跳。
- 普通上游响应先按第一个 `/` 拆出 SocketHandle，再映射到会话槽，进入该会话的发送队列。客户端发送仍由独立队列和 `SendUserMsg` 处理。
- SelGate 每 2 秒向上游发送 `%--$`；超过 10 秒没有收到有效上游心跳会关闭上游连接并置超时状态。客户端连接空闲超时按配置项 `KeepConnectTimeOut` 判断。
- 流控与 LoginGate 类似但属于 SelGate 自己的会话状态：累计发送计数达到 250 时在待发数据前插入 `*`，达到 512 时暂停发送 3 秒；收到客户端的 `*` 后恢复可发送状态。
- `StartService` 同时启动上游 ClientSocket 和面向客户端的 ServerSocket；配置包含 ServerAddr/ServerPort 与 GateAddr/GatePort。SelGate 是转发网关，不负责账号数据库认证或角色数据裁决。

**边界：** LoginGate 服务登录/选服前的账号连接转发；SelGate 是选服后角色连接转发。两者都复用 `%`、`$` 控制帧和 `*` 流控标记，但会话数组、Socket 连接和服务生命周期相互独立。


## 客户端角色操作请求格式（ClMain 发送端已核实）

来源：[Client/ClMain.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/ClMain.pas)，固定提交 `98711dad31567d9a7e272956f6c5a2487000848b`；消息 ID 定义见 `Common/Grobal2.pas:114-118,263-274)。

| 操作 | 消息 ID | 附加体（EncodeString 前的原始 Delphi 字符串） |
|---|---:|---|
| 查询角色 | `CM_QUERYCHR=100` | `LoginId/Certification` |
| 创建角色 | `CM_NEWCHR=101` | `uid/uname/shair/sjob/ssex` |
| 删除角色 | `CM_DELCHR=102` | `chrname` |
| 选择角色 | `CM_SELCHR=103` | `LoginId/chrname` |

- 四类请求均以 `MakeDefaultMsg(ID,0,0,0,0)` 创建消息头；发送内容为 `EncodeMessage(msg) + EncodeString(body)`，再由 `SendSocket` 加入客户端帧。
- 角色选择前客户端保存 `CharName`；查询角色在选服连接建立并等待开门动画后触发。重新连接选角时，客户端重置游戏变量、回到 `stSelectChr`，重连到保存的 SelChr 地址/端口，再查询角色。
- 共享消息定义同时列出响应 ID：`SM_QUERYCHR=520`、`SM_NEWCHR_SUCCESS/FAIL=521/522`、`SM_DELCHR_SUCCESS/FAIL=523/524`、`SM_STARTPLAY=525`、`SM_STARTFAIL=526`、`SM_QUERYCHR_FAIL=527`、`SM_OUTOFCONNECTION=528`。这些是 ID 常量证据；每个响应的参数字段、附加体布局和处理状态还需从客户端接收分发与 M2/DB 调用链逐个确认。
- `TQueryChr` 是 packed record：`btClass`、`btHair`、`btGender`、`btLevel` 四个 Byte，后接 `String[19]`（Delphi ShortString，占 20 bytes），记录总长度为 24 bytes。它是角色查询记录的候选结构定义；仍需找到具体发送/接收代码确认每条消息实际如何打包该记录。
- DBServer 的 `IDSocCli.pas` 不是角色列表业务处理器，而是 GameCenter/服务端全局会话管理连接：处理 `SS_OPENSESSION=100`、`SS_CLOSESESSION=101`、`SS_KEEPALIVE=104`，其内部帧为 `(<ident>/<body>)`。会话打开体拆为账号、SessionID、计费/状态字段、IP，并登记全局会话状态；不能把该内部会话协议误当作 CM_QUERYCHR/CM_NEWCHR 的角色业务协议。

**本轮边界：** 已冻结四种角色操作的客户端发送字段与消息 ID，以及响应 ID 常量；角色响应数据结构和服务端实际业务处理入口仍待继续追踪。特别是创建角色的 `uid/uname/shair/sjob/ssex` 各字段语义和取值编码尚未从服务端验证，不得自行赋予新含义。


## SelGate → DBServer 角色业务链（服务端处理函数已核实）

来源：[DBServer/UsrSoc.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/DBServer/UsrSoc.pas)，固定提交 `98711dad31567d9a7e272956f6c5a2487000848b`。

### 网关接收与消息拆分

- DBServer 的 `ProcessGateMsg` 解析 SelGate 上游控制帧：`%...$`。`%-` 为心跳，`%A<connId>/<payload>$` 按连接 ID 找到 UserInfo 并追加到客户端缓存，`%O<connId>/<clientIP>/<gateIP>$` 创建用户会话。
- 每个用户缓存按 `#...!` 提取完整客户端帧，去掉序号首字符后要求至少有 `DEFBLOCKSIZE=16` 字节，再由 `DeCodeUserMsg` 解码前 16 字节为 `TDefaultMessage`，余下部分作为附加体。
- 新建 UserInfo 时初始化账号为空、SessionID=0、`boChrSelected=False`、`boChrQueryed=False`，并记录 SelGate ID 与客户端/网关 IP。

### 角色操作鉴权和频率限制

- `CM_QUERYCHR`：首次查询可执行；之后需满足源码的 200ms 时间门槛。查询成功才将 `boChrQueryed=True`。
- `CM_NEWCHR`、`CM_DELCHR`：要求距离上次角色操作超过 1000ms，且账号非空、账号/IP/SessionID 通过 GameCenter 的全局会话检查；否则发出断线响应或计入超速操作。
- `CM_SELCHR`：要求角色尚未查询（源码以 `not boChrQueryed` 判断），且账号会话验证通过；成功后设置 `boChrSelected=True`。
- 角色列表、创建、删除、选择并非 M2Server 的普通游戏消息分发；这组流程由 DBServer 的 `UsrSoc.pas` 处理。M2Server 的 `UsrEngn.ProcessUserMessage` 是进入游戏后的玩法消息入口，不能用它替代角色选择业务处理。

### 查询角色 CM_QUERYCHR

- 附加体经 `DecodeString` 后按 `账号/SessionID` 拆分；服务端将 SessionID 写入 UserInfo，再调用 GameCenter 全局会话检查。
- 会话通过后，DBServer 按账号查角色索引，并只列出当前 SelGate ID 对应、未删除且有角色数据记录的角色；最多返回 2 个。
- 返回消息头为 `SM_QUERYCHR`，`Recog=nChrCount`；附加体为编码字符串，每个角色按 `角色名/职业/发型/等级/性别/` 顺序串接。如果角色记录标记为已选中，角色名之前会追加 `*`。
- 会话验证失败时返回 `SM_QUERYCHR_FAIL`，随后关闭该用户会话。

### 删除角色 CM_DELCHR

- 附加体解码为角色名；DBServer 查找角色记录，并要求记录所属账号等于当前 UserInfo 账号。
- 删除是软删除：设置 `boDeleted=True`、更新时间并更新记录，不是立即物理删除角色文件。
- 响应为 `SM_DELCHR_SUCCESS` 或 `SM_DELCHR_FAIL`，消息头不带额外字符串体。

### 创建角色 CM_NEWCHR

- 服务端按 `账号/角色名/发型/职业/性别` 拆分附加体；这与客户端参数变量名 `uid/uname/shair/sjob/ssex` 一一对应，服务端实际解释顺序已由解析代码确认。
- 名称经过长度、语言模式、禁用名、字符集/非法符号等校验；角色名必须至少 3 个字符。账号角色数量上限为 2，角色名还需全局唯一。
- 先写角色索引记录，记录账号、角色名、删除状态和当前 SelGate 归属；再通过 `NewChrData(name, sex, job, hair)` 建立角色数据。
- 成功响应为 `SM_NEWCHR_SUCCESS`；失败响应为 `SM_NEWCHR_FAIL`，错误码写在消息头 `Recog`（源码注释列出名称非法、重名、角色数超限、创建数据失败等分支）。

### 选择角色 CM_SELCHR 与进入游戏路由

- 附加体解码后按 `账号/角色名` 拆分，账号必须与当前 UserInfo 账号一致。
- 服务端更新该账号角色记录的选中标记，并从角色数据记录读取当前地图名。
- 找到有效角色数据后返回 `SM_STARTPLAY`，附加体为编码字符串 `路由IP/路由端口`。路由端口由 Gate 路由配置计算，并叠加地图索引；动态 IP 模式下改用用户连接时记录的 Gate IP。
- 角色数据无效时返回 `SM_STARTFAIL`。成功后 GameCenter 全局会话状态切换为正在游戏。
- 注意：`SM_STARTPLAY` 附加体并非地图名，而是客户端进入游戏阶段所需的下一跳路由地址。

### GameCenter 全局会话协议补充

来源：`DBServer/IDSocCli.pas`。
- M2/DB 与 GameCenter 会话管理之间使用 `(<ident>/<body>)` 控制帧；`SS_OPENSESSION=100` 创建会话，`SS_CLOSESESSION=101` 删除会话，`SS_KEEPALIVE=104` 心跳/在线状态。
- DBServer 的角色业务在查询角色时验证账号、IP 和 SessionID；角色创建/删除/选择也检查全局会话是否存在。
- 选角成功后切换全局会话的 `boStartPlay` 状态，连接断开时按会话状态决定是否发送软退出并清理全局会话。

**本轮确认范围：** 角色四项业务（查询/创建/删除/选择）的 DBServer 处理入口、鉴权、限频、请求字段、查询返回串、删除软删除、创建校验与错误码位置、进入游戏路由响应均已由源码函数体核实。仍待核实：Delphi record/字符串在 Kotlin 的逐字节兼容向量、Gate 路由表完整计算分支、客户端接收这些响应后的每个界面状态迁移，以及真实服务端运行环境验证。


## Delphi 客户端角色响应分发与状态迁移（已核实）

来源：固定提交 `98711dad31567d9a7e272956f6c5a2487000848b` 的 `GameOfMir/Client/ClMain.pas`。

- `SM_QUERYCHR` → `ClientGetReceiveChrs(body)`：先清空角色槽，解码附加字符串，循环读取两组 `角色名/职业/发型/等级/性别/`；角色名前缀 `*` 表示服务端标记的已选角色。随后调用 `SelectChrScene.AddChr` 填充角色槽并更新冻结/选中状态。
- `SM_NEWCHR_SUCCESS` → 立即调用 `SendQueryChr`，重新请求角色列表；`SM_NEWCHR_FAIL` 按消息头 `Recog` 显示错误提示，错误码 0/2/3/4 分别对应非法名称/重名/角色数上限/创建数据失败。
- `SM_DELCHR_SUCCESS` → 立即重新查询角色列表；`SM_DELCHR_FAIL` 显示删除失败提示。
- `SM_QUERYCHR_FAIL` → 关闭淡入淡出状态、提示获取角色信息失败并关闭客户端。
- `SM_STARTPLAY` → `ClientGetStartPlay(body)`：解码附加体并按 `IP/端口` 拆分，设置运行服务器地址/端口，关闭当前角色选择连接，切换连接阶段为 `cnsPlay`，然后连接下一跳游戏服务器。
- `SM_STARTFAIL` → 提示服务器满员并回到服务器选择流程。
- `SM_OUTOFCONNECTION` 在该分发分支中没有专用立即处理逻辑，继续由后续消息/连接处理流程承担。

这与 DBServer 返回结构闭环：角色列表是编码字符串而非 `TQueryChr` 数组；选角成功响应体是下一跳路由 `IP/端口`，客户端据此建立游戏连接。

**待继续：** 登录/选服场景各状态对象内部按钮、绘制与素材帧映射；连接下一跳后的认证/登录消息和地图初始化链。

## 游戏连接认证与首张地图初始化（新增核验）

证据固定为 Delphi 仓库 commit `98711dad31567d9a7e272956f6c5a2487000848b`，本节仅记录已在源码正文核实的行为。

### 客户端选角成功后的运行服认证包

来源：`GameOfMir/Client/ClMain.pas`

- `SendRunLogin`（约 2907-2924 行）生成文本 `**<LoginId>/<CharName>/<Certification>/<CLIENT_VERSION_NUMBER>/<RUNLOGINCODE>`，再调用 `EncodeString` 并通过 `SendSocket` 发送。
- 该运行服认证消息不是 `TDefaultMessage` 头加普通业务附加体的形式；当前源码函数直接发送编码字符串。不要把登录服/选角服业务包格式套用到此认证消息。
- `ClientGetStartPlay` 收到 `SM_STARTPLAY` 后解析服务端返回的运行服地址和端口，并切换到游戏服连接；具体地址字符串字段仍以该函数完整实现为准（此前角色选择链已核实）。

### RunGate 的认证与业务消息入口

来源：`GameOfMir/M2Server/RunSock.pas`

- `ExecGateMsg`（约 788-882 行）按 `TMsgHeader.wIdent` 分派网关控制消息。
- `GM_OPEN` 创建 Gate 用户槽并回送用户索引；`GM_CLOSE` 清理用户；`GM_CHECKCLIENT` 设置待回送 keepalive；`GM_RECEIVE_OK` 清除发送流控等待状态。
- `GM_DATA` 通过 socket 与用户列表索引定位会话。尚未认证的会话调用 `DoClientCertification`；已认证且消息长度至少为 `SizeOf(TDefaultMessage)` 时，将头部作为 `TDefaultMessage`，剩余字节作为附加体交给 `UserEngine.ProcessUserMessage`。
- `DoClientCertification`（约 396-480 行）先对文本帧去除 `#...!` 外壳，再 `DecodeString`；解码文本要求以 `**` 开头，依次拆出账号、角色名、SessionID、客户端版本和标志字段。随后通过 `FrmIDSoc.GetAdmission` 核验账号/IP/SessionID 与付费状态，并将认证信息交给 `FrontEngine.AddToLoadRcdList`。
- 因此游戏服认证链是：客户端编码认证文本 → RunGate 收到完整帧 → 解码并校验会话准入 → FrontEngine 加载角色 → 后续 GM_DATA 业务消息交给 M2 的 UserEngine。认证文本不能误判为角色业务消息。

### 客户端接收 SM_NEWMAP / SM_LOGON

来源：`GameOfMir/Client/ClMain.pas`（约 3835-3870 行）及 `GameOfMir/Client/PlayScn.pas`（约 2260-2310 行）。

- `SM_NEWMAP`：客户端对附加体调用 `DecodeString` 得到地图名；将消息参数 `Param`、`Tag`、`Series` 分别作为地图 X、Y、暗度传给 `PlayScene.SendMsg`。
- `TPlayScene.SendMsg` 对 `SM_NEWMAP` 与 `SM_CHANGEMAP` 共用处理：调用 `Map.LoadMap(mapName, x, y)`；根据暗度参数设置雾效；若启用小地图则请求小地图数据。首次新地图时还会同步更新自身角色当前坐标并从旧对象位置移除。
- `SM_LOGON`：客户端将附加体解码到 `TMessageBodyWL`，把角色识别号、坐标、方向、特征和状态交给 `PlayScene.SendMsg` 创建/定位自身 Actor；随后切换场景为 `stPlayGame`、请求背包物品，并应用组队权限位及用户配置。
- 首张地图和角色上线是两个不同消息职责：地图数据由 `SM_NEWMAP` 驱动，玩家实体登录由 `SM_LOGON` 驱动。不能仅收到 `SM_LOGON` 就假设地图文件已经加载。

### MAP 文件读取布局与局部窗口

来源：`GameOfMir/Client/MapUnit.pas`。

- `TMapHeader` 为 packed record：宽高 Word、标题 ShortString[16]、TDateTime、Reserved[0..22]；声明字段布局按 Delphi 实际类型计算，不以注释中的 Reserved 长度替代声明。
- `TMapInfo` 为 packed record，包含三个 Word 图像索引和六个 Byte 属性字段。
- `LoadMap` 设置当前地图名，重置当前加载窗口坐标，关闭分段地图标志，然后调用 `UpdateMapPos`。
- `LoadMapArr` 读取 `m_sMapBase + m_sCurrentMap + '.map'`。源码默认 `m_sMapBase='.\Map\'`；窗口范围以当前位置为中心，X/Y 分别取 `(nCurr-1)*LOGICALMAPUNIT` 到 `(nCurr+2)*LOGICALMAPUNIT` 并裁剪地图边界。
- 每列字节数为 `SizeOf(TMapInfo) * Header.wHeight`；读取偏移为 `SizeOf(TMapHeader) + X*每列字节数 + Y*SizeOf(TMapInfo)`。由此可确认 MAP 数据按 X 列连续、每列内 Y 连续读取。
- `CanMove` 根据当前窗口内格子的背景与前景图像索引最高位判断阻挡，并进一步检查门索引/门开关状态。Android 端必须保留此位语义，不能仅凭图块是否透明判断碰撞。

### 对 Kotlin 实现的约束

1. 运行服认证消息单独实现，保持 `**账号/角色名/SessionID/客户端版本/标志` 的字段顺序与 `EncodeString` 编码；不得包裹成未经源码证明的通用 JSON 或新协议。
2. RunGate 会话准入、角色加载与 M2 业务消息入口分层实现；会话准入成功前不接受普通玩法消息。
3. 地图加载与角色上线分离处理；先按 `SM_NEWMAP` 加载 MAP，再按 `SM_LOGON` 建立玩家 Actor，最终执行顺序以服务端实际发包顺序核验。
4. MAP 解析必须按 Delphi packed record 和列优先偏移复刻；当前尚无用户本地十周年 MAP 样本用于字节级黄金验证，因此该项属于“源码布局已核实、真实素材验证待完成”。

## EDcode 编码模式与确定性测试向量（新增核验）

来源：[Client/EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/EDcode.pas)，固定 commit `98711dad31567d9a7e272956f6c5a2487000848b`。

### 编译时编码模式

- 源文件常量明确设置 `ENDECODEMODE = OLDMODE`（`OLDMODE=0`、`NEWMODE=1`）；因此此提交的默认编解码路径不执行 `EncodeBitMasks/DecodeBitMasks` 与混淆常量变换分支。
- `USECODE=USEREMOTECODE` 条件分支仅在启用远程编码配置时改用函数指针；当前客户端工程 `.dproj` 的 RELEASE/DEBUG 定义没有显示该宏定义。Kotlin 复刻默认应按源码可见的本地 OLD 模式实现；若未来构建配置启用远程编码，必须另行核对，不能静默套用。
- OLD 模式编码每个源字节按 6-bit 分组，输出字符值为 6-bit 值加 `0x3C`；三字节编码为四字符。解码字符先减 `0x3C`，按 2-bit 递增的位窗口拼回原字节。遇到小于 `0x3C` 的字符时，解码输出位置归零并停止当前解码。
- `EncodeString` 传入 `PChar(Str)` 与 `Length(Str)`；`DecodeString` 先写入固定 `BUFFERSIZE` 缓冲，再用 NUL 终止语义 `StrPas` 生成字符串。ASCII 输入可构成无代码页歧义的首批向量；非 ASCII 字符仍需核实 Delphi 编译器字符串编码与 Kotlin 字符集转换。
- `EncodeMessage` 直接复制 `SizeOf(TDefaultMessage)` 原始内存后编码，不是按字段序列化；`DecodeMessage` 解码后直接 Move 固定记录字节数。

### OLD 模式源代码推导向量

以下向量由 `Encode6BitBuf/Decode6BitBuf` 的 OLD 分支逐步复算，算法往返一致；目前属于源码推导测试向量，尚未在 Delphi 可执行程序中实测，不能标记为 Delphi runtime 黄金向量。

| 原始输入字节（hex） | 编码输出字符 | 解码期望（hex） |
|---|---|---|
| `00` | `<<` | `00` |
| `00 01` | `<<@` | `00 01` |
| `00 01 02` | `<<@>` | `00 01 02` |
| `00 00 00` | `<<<<` | `00 00 00` |
| `FF FF FF` | `{{{{` | `FF FF FF` |
| ASCII `41 42 43` (`ABC`) | `LPE?` | `41 42 43` (`ABC`) |

### Kotlin 测试必须覆盖

1. 输入长度 0、1、2、3、4、5、6，验证尾部 6-bit 组与字符数。
2. 所有 256 个单字节值以及随机多字节数据往返。
3. 输入含 `0x3B` 以下字符时的解码停止行为；注意当前 Delphi 函数会把输出位置归零，不应自行改成“忽略非法字符继续”。
4. 目标缓冲区达到上限、编码输出缓冲区达到上限时的边界行为。
5. `EncodeMessage/DecodeMessage` 必须以原始记录内存布局作为测试输入；需先从 `Common/Grobal2.pas` 核实 `TDefaultMessage` 字段顺序、大小和 Delphi 对齐。
6. `EncodeString/DecodeString` 的 ASCII 向量可先落地；非 ASCII 字符集黄金向量需等待 Delphi 运行环境或明确编译配置。

### TDefaultMessage 记录布局补充核验

来源：[Common/Grobal2.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Common/Grobal2.pas)，固定 commit。

- `TDefaultMessage` 声明为普通 Delphi `record`，字段顺序是 `Recog: Integer`、`Ident: Word`、`Param: Word`、`Tag: Word`、`Series: Word`；没有 `packed` 修饰。
- 在该 Win32 客户端的 Delphi 常规对齐下，字段偏移依次为 0、4、6、8、10，总长度 12 bytes；这与 `DEFBLOCKSIZE=16` 不同。网关协议中常见的 16 字节消息块门槛不能误当作 `SizeOf(TDefaultMessage)`。最终 Kotlin `encodeMessage/decodeMessage` 固定复制/解析 12 bytes，Gate 的 16-byte 检查须按各自代码路径保留。
- `EncodeMessage` 使用 `SizeOf(TDefaultMessage)`，因此消息头编码原始长度为 12 bytes；OLD 6-bit 编码后应为 16 个字符（12 bytes 每 3 bytes 编 4 chars）。该长度关系是源代码算法推导值。
- 以上偏移按 Win32 Delphi 默认 record 对齐推导；实现前应以目标 Delphi 编译器或现成抓包再确认，不应把 Android/JVM 结构体内存布局直接当协议布局。

