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

## 阶段 0 尚未冻结的协议项

- CM_IDPASSWORD、注册、改密等账号消息的完整编号和消息体。
- 每条 CM/SM 的 Recog/Param/Tag/Series 语义。
- 字符串/二进制附加体长度、字符编码、终止符和边界情况。
- 6-bit 编译分支与所有解码异常行为。
- 客户端接收帧的粘包、半包和序列号回绕规则。
- Gate 与 LoginSrv/DBServer/M2Server 的内部协议。
- TMsgHeader 的真实线上布局、校验和长度定义。
- 心跳间隔、超时和重复登录策略。

这些项目完成前，不生成共享协议 Kotlin 实现。
