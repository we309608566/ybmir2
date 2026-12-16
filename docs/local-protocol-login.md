# 本地模拟登录协议

本地模拟端位于 Android 进程内，不连接外部服务器。它不直接跳过场景状态，而是通过与原版相同的 `TDefaultMessage` 消息编号、6Bit 编码和 `#...!` 帧结构驱动状态迁移。

## 登录到主城的消息顺序

| 阶段 | 客户端 CM | 模拟服务端 SM | 关键消息体 |
|---|---:|---:|---|
| 账号认证 | 2001 `CM_IDPASSWORD` | 529 `SM_PASSOKSELECTSERVER` | `111111/111111`；返回 `本地模拟区/1` |
| 选择区服 | 104 `CM_SELECTSERVER` | 530 `SM_SELECTSERVEROK` | `127.0.0.1/7000/1357911` |
| 选服后重连 | 新建 SelGate:7100 TCP 会话 | — | 不重复登录认证；直接使用 `CM_QUERYCHR` 的账号/认证码 |
| 查询角色 | 100 `CM_QUERYCHR` | 520 `SM_QUERYCHR` | `111111/1357911`；默认角色 `*Hero/0/0/1/0` |
| 创建角色（可选） | 101 `CM_NEWCHR` | 521 `SM_NEWCHRSUCCESS` | `账号/角色名/发型/职业/性别` |
| 删除角色（可选） | 102 `CM_DELCHR` | 523 `SM_DELCHRSUCCESS` | 角色名 |
| 确认选角 | 103 `CM_SELCHR` | 525 `SM_STARTPLAY` | `账号/角色名`；返回 RunGate 地址 |
| RunGate 登录 | 原始 `**账号/角色名/认证码/120040918/9` | 658 `SM_SENDNOTICE` | 原始 RunLogin 通过 6Bit 编码后封帧 |
| 公告确认 | 1018 `CM_LOGINNOTICEOK` | 51 `SM_NEWMAP` + 50 `SM_LOGON` | 地图名 `Biqi`；玩家坐标、方向放在消息头字段 |
| 主城移动 | 3011 `CM_WALK` / 3013 `CM_RUN` | 11 `SM_WALK` / 13 `SM_RUN`；阻挡返回 28 `SM_MOVEFAIL` | 方向在请求 Param；服务器响应带权威 X/Y/方向；先校验 MAP 碰撞 |

## 编码与传输

- `TDefaultMessage` 为 12 字节小端结构：Recog、Ident、Param、Tag、Series。
- 消息头编码后 16 个字符；正文单独使用 Delphi EDcode 6Bit 编码。
- 客户端帧为 `#<序号><编码负载>!`；服务端帧为 `#<编码负载>!`。序号按 TCP 连接分别从 1 开始并在 1..9 循环：LoginGate、SelGate、RunGate 各自重置，RunGate 的 RunLogin 使用 `#1`，公告确认使用 `#2`。
- RunLogin 为 `**loginID/charName/cert/version/code` 格式，当前模拟版本号 `120040918`、校验码 `9`。
- 移动请求按方向写入 `CM_WALK/CM_RUN.Param`；服务端按地图碰撞返回 `SM_WALK/SM_RUN` 的 `Recog/Param/Tag/Series`，并附 `+GOOD` 或 `+FAIL` 控制响应。参考服务端默认走/跑间隔均为 600ms；摇杆持续按住时按该节奏重复发送。
- LoginGate 收到 `SM_SELECTSERVEROK` 后断开；SelGate 是新的 TCP 会话，按参考客户端时序直接发送 `CM_QUERYCHR(account/cert)`，不虚构第二次 `CM_PROTOCOL` 或 `CM_IDPASSWORD`。
- 选角高亮仅改变本地 UI；只有按“开始”才发送 `CM_SELCHR`，避免选角阶段提前消费服务端状态。

## 默认测试路径

1. 登录框预填账号 `111111`、密码 `111111`（密码掩码显示）。
2. 点击登录后，收到模拟区服列表。
3. 点击“本地模拟区”后，收到默认角色 `Hero`。
4. 点击“开始”后，完成 `CM_SELCHR → SM_STARTPLAY → RunLogin → SM_SENDNOTICE → CM_LOGINNOTICEOK → SM_NEWMAP + SM_LOGON`。
5. 本地 RunGate 先从外置比奇 MAP 的真实碰撞数据选取可行走出生格，再将坐标写入 `SM_NEWMAP` 与 `SM_LOGON`；场景严格采用服务端返回的位置，不在客户端静默挪动人物。
6. 摇杆发送 `CM_WALK` / `CM_RUN`；本地模拟服务端校验地图阻挡后返回 `SM_WALK` / `SM_RUN`，客户端仅应用服务端确认的坐标。

模拟消息收发记录可通过 `Mir2MockLoginSession.protocolTrace()` 获取。此实现是进程内协议模拟器，不宣称等同于真实 TCP Gate/服务端部署。
