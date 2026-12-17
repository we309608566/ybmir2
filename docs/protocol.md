# 协议与服务间消息契约

状态：双协议分层。内部 LocalSocket PacketFrame 为工程内协议草案；外部经典 Mir2 TCP wire format 已按参考源码建立独立 legacy codec。登录/游戏业务字段仍需逐条核验。

## 1. 外部经典 Mir2 TCP 封包（源码证据）

参考实现：
- [Delphi EDcode.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/EDcode.pas)
- [Delphi JSocket.pas](https://github.com/lzxsz/MIR2/blob/98711dad31567d9a7e272956f6c5a2487000848b/GameOfMir/Client/JSocket.pas)
- [VC Protocol.h](https://github.com/we309608566/LegendOfMir2_VC/blob/HEAD/LegendOfMir2_Client/Common/Protocol.h)
- [VC ClientSocket.cpp](https://github.com/we309608566/LegendOfMir2_VC/blob/HEAD/LegendOfMir2_Client/Common/ClientSocket.cpp)
- [Go EDcode port](https://github.com/pyq0109/mirgo/blob/HEAD/internal/protocol/edcode.go)
- [Go frame scanner](https://github.com/pyq0109/mirgo/blob/HEAD/internal/protocol/frame.go)

已由上述源码交叉确认的结构：
- TCP 是字节流，不能把一次 read 当成一条消息。
- 外层帧以 ASCII `#` 开始、`!` 结束。
- 客户端帧在 payload 前带一个 ASCII 同步数字；参考实现使用 1..9 循环。服务端帧没有这个数字。
- `*` 是 keepalive 字节。
- `TDefaultMessage` 原始结构为 12 字节：LE int32 Recog + 四个 LE uint16（Ident、Param、Tag、Series）。
- 12 字节消息经旧版 6-bit 编码后为 16 个 ASCII 字符；Delphi 源码当前选择 `OLDMODE`，不应用 NEWMODE 的掩码变换。
- 普通字符串消息体可继续拼接在 16 字符 DefaultMessage 后并独立 6-bit 编码；固定结构消息必须遵循各自编码段边界，例如注册资料的 TUserEntry 与 TUserEntryAdd 是两个独立 6-bit 段，不能合并后整体解码。具体消息 body schema 仍需逐 opcode 核验。

登录/选角相关 opcode（参考 VC Protocol.h 与 mirgo internal/protocol/message.go）：
| 方向 | 名称 | 值 |
|---|---|---:|
| C→S | CM_QUERYCHR | 100 |
| C→S | CM_NEWCHR | 101 |
| C→S | CM_DELCHR | 102 |
| C→S | CM_SELCHR | 103 |
| C→S | CM_SELECTSERVER | 104 |
| C→S | CM_PROTOCOL | 2000 |
| C→S | CM_IDPASSWORD | 2001 |
| C→S | CM_ADDNEWUSER | 2002 |
| C→S | CM_CHANGEPASSWORD | 2003 |
| C→S | CM_UPDATEUSER | 2004 |
| S→C | SM_CERTIFICATION_FAIL | 501 |
| S→C | SM_ID_NOTFOUND | 502 |
| S→C | SM_PASSWD_FAIL | 503 |
| S→C | SM_QUERYCHR | 520 |
| S→C | SM_NEWCHR_SUCCESS / FAIL | 521 / 522 |
| S→C | SM_DELCHR_SUCCESS / FAIL | 523 / 524 |
| S→C | SM_STARTPLAY / FAIL | 525 / 526 |
| S→C | SM_PASSOK_SELECTSERVER | 529 |
| S→C | SM_SELECTSERVER_OK | 530 |

上述值只确认常量名/数值；不同服务端分支的握手先后、Recog/Param/Tag/Series 含义、body 字段、账号认证与票据流程，不能仅凭 opcode 表推定。

## 2. Android 工程内部 LocalSocket 协议（非原版 wire format）

`PacketFrameCodec` 当前采用 7 字节候选头：
| 偏移 | 字节数 | 字段 |
|---:|---:|---|
| 0 | 2 | length（LE，候选定义为整个包总长度） |
| 2 | 2 | opcode（LE，工程内部编号） |
| 4 | 2 | sequence（LE） |
| 6 | 1 | checksum（算法尚未冻结） |
| 7 | N | payload |

该格式仅为 Android 进程内 LocalSocket session 的工程内部传输层，不是经典 Mir2 外部 TCP 协议。禁止把该 7 字节头直接发送给原版 Gate/客户端，也不得将内部 opcode 说成原版 opcode。正式 checksum、length 语义与版本兼容策略尚未冻结。

## 3. 当前代码映射

- `com.mir2.core.protocol.legacy.LegacySixBitCodec`：旧版 6-bit 编解码。
- `LegacyDefaultMessage`：12 字节小端 TDefaultMessage 与 16 字符编码。
- `LegacyFrameDecoder`：`#...!` 流式切帧、客户端同步数字与 keepalive。
- `LegacyPacketCodec`：标准消息头与独立编码 body 的组包/拆包；另提供 raw payload 解码入口以承载 `**runlogin` 一类特殊消息。
- `LegacyStreamSession`：将 legacy 帧解码接入共享 ByteStreamSession，并按完整帧执行入站限流。
- `LegacyStreamSessionRegistry`：独立于内部 PacketFrame 的 legacy 会话注册表，具备容量限制、帧分发、关闭清理和独立限流配置；尚未接入 TCP listener。
- `LegacyUserEntryCodec`：按 198/191 字符两个独立编码段处理 148/143 字节 TUserEntry/TUserEntryAdd，默认 GBK。
- `LegacyLoginBodyCodec`：解析已核实的账号登录、查询角色、选择角色、删除角色、tab 分隔修改密码和 `**runlogin` raw payload；不解析存在版本差异的建角 body。
- `LegacyLoginSessionStateMachine`：按 CONNECTED → AUTHENTICATED → CHARACTER_LIST_READY → PLAY_PENDING → IN_WORLD 管理逻辑流程，要求单个 in-flight 请求与匹配完成回调；仅为状态基础设施，尚未连接业务 handler。
- `PacketFrameCodec` / `PacketStreamSession`：Android 内部 PacketFrame 通道，不替代 legacy codec。
- 外部 TCP listener、Gate 分流、登录业务处理器尚未接入；当前 LocalSocket packet dispatcher 仍只记录收到的内部 PacketFrame。

## 4. 尚待核实

1. 目标十周年客户端与参考 Delphi 源码的版本差异及具体 Gate 连接顺序。
2. 每个登录 opcode 的 DefaultMessage 字段值、附加 body 的分隔符/编码和最大长度。
3. 客户端同步数字校验/回绕规则在目标服务器分支中的精确语义。
4. `**runlogin` 等 raw login payload 的处理位置、认证码生命周期与加密/版本检查。
5. 服务端响应是否存在额外封包、压缩或版本分支。
6. 需要用真实抓包或目标客户端/服务端配对测试验证，不得以单一参考实现替代目标素材/服务端版本。

## 5. 错误处理原则

- 不完整帧保留到后续 TCP read；超出 64 KiB 接收缓冲上限时断开并记录。
- 未知/非法消息不得导致进程崩溃。
- 未核实的 opcode/body 不得进入业务 handler。
- LocalSocket 的同 UID + 一次性票据只用于同机进程间鉴权，不可复用为远端 TCP 安全方案。
