# Legacy 登录与选角流程核验记录

状态：参考源码已核验部分客户端消息形态；目标十周年客户端/服务端的全部差异仍待样本或抓包确认。本文件用于指导移植，不代表登录业务已经接入。

## 参考源码

- Delphi/VC 客户端：`lzxsz/MIR2`、`we309608566/LegendOfMir2_VC`
- Go 客户端/服务端交叉实现：`pyq0109/mirgo`
- 关键文件：`ClientSocket.cpp`、`Protocol.h`、`EDcode.pas`、`cmd/server/main.go`、`internal/protocol/message.go`

## 已确认的客户端消息形态

| 阶段 | 消息 | 已观察到的 body |
|---|---|---|
| 账号登录 | CM_IDPASSWORD (2001) | `account/password` |
| 修改密码 | CM_CHANGEPASSWORD (2003) | `account<TAB>oldPassword<TAB>newPassword` |
| 选择服务器 | CM_SELECTSERVER (104) | VC 示例使用固定字符串 `ktest`；不可直接当作通用服务器名 |
| 查询角色 | CM_QUERYCHR (100) | `account/certification` |
| 删除角色 | CM_DELCHR (102) | 角色名 |
| 选择角色 | CM_SELCHR (103) | `account/characterName` |

普通字符串 body 在客户端中独立做 6-bit 编码，再拼在 16 字符的 TDefaultMessage 编码后。注册/资料更新不是普通分隔字符串：参考服务端按两个独立编码段解码 UserEntry 与 UserEntryAdd，不能先把两个段合并后只解码一次。

- `TUserEntry` 固定 148 字节，编码段 198 字符；字段宽度依次为 11/11/21/15/15/21/13/41 字节（含每个 Delphi 短字符串的长度字节）。
- `TUserEntryAdd` 固定 143 字节，编码段 191 字符；字段宽度依次为 21/13/11/16/41/41 字节。
- Kotlin `LegacyUserEntryCodec` 已按两个编码段分别编码/解码，并验证每个短字符串长度不超过字段容量；默认使用 GBK，可显式传入其他字符集。`LegacyLoginBodyCodec` 已解析账号/密码、账号/证书、账号/角色名、角色名、tab 分隔修改密码及 `**account/characterName/certification/version/flag` raw login。`LegacyLoginSessionStateMachine` 已实现认证、查询角色、建/删角色后重新查询、选角及 raw login 的顺序约束，但仍未接入业务 handler。`LegacyStreamSessionRegistry` 已提供独立 legacy 会话容量、帧分发和限流；尚未接入 TCP listener 或登录业务 handler。
- `LegacyPacket.rawBody` 保留消息头之后的原始编码 body；`encodeClientRawBody`/`encodeServerRawBody` 用于已经分段编码的结构。业务 handler 尚未接入。

## 版本差异与禁止猜测项

- VC 客户端的 CM_NEWCHR 示例只拼接 `id/hair/job/sex`；Go 服务端参考实现却按 `loginID/characterName/hair/job/sex` 解析。当前存在明确差异，不能擅自选一方作为目标十周年协议。
- 选择服务器的 VC 示例将 body 写死为 `ktest`，只能视为该示例的行为，不足以确定生产服务器的请求字段。
- 认证成功、选服成功、选角成功后的状态切换与证书字段依赖服务端分支；不同 Gate 的连接/重连顺序必须逐项验证。
- 选角响应中 SM_STARTPLAY (525) 可携带游戏服务器地址信息；客户端随后连接游戏服务器并发送独立 raw login 命令。

## 游戏服 raw login

参考 VC 客户端构造：
`**account/characterName/certification/version/1`

该字符串整体经 6-bit 编码后，放入客户端带同步数字的 `#...!` 帧；它不是普通 TDefaultMessage。Go 服务端也单独识别 `**` 开头的 raw login 消息，并校验证书与会话关联。

## 下一阶段实现约束

1. 先以目标十周年客户端的真实调用/抓包冻结每个 body 字段及编码。
2. 将 LoginSrv、SelGate、GameGate 的会话状态分别实现；不能把登录服认证状态直接当作游戏服已进场。
3. 账号口令校验、票据/证书消费、角色归属、重复登录与限流必须由服务端权威处理。
4. 任何未核实的字段布局保持未接入，不允许使用临时数据冒充原版协议。
