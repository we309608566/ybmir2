# 协议与服务间消息契约（草案）

状态：PROVISIONAL。没有参考仓库或抓包证据前，不得称为原版 Mir2 协议。

## 1. 初始包头候选

| 字段 | 长度 | 暂定字节序 | 备注 |
|---|---:|---|---|
| length | 2 | LE | 暂定整个包总长度；待核实 |
| opcode | 2 | LE | 工程内部操作码 |
| sequence | 2 | LE | 请求序号/去重候选语义，待核实 |
| checksum | 1 | byte | 算法未定 |
| payload | 可变 | — | 消息体 |

固定头候选长度 7 bytes。正式冻结前必须核验长度含义、字节序、校验算法、序号回绕、最大包长、压缩/加密和不同 Gate 的封包差异。

## 2. Opcode 分配原则

- 只追加，不复用已发布编号。
- 请求与响应方向明确。
- 未知 opcode 按协议错误计数并断开，不崩溃。
- 具体字段布局必须以参考仓库或抓包确认。
- 当前编号是新工程临时编号，不代表原版编号。

见同目录 opcode.csv。

## 3. 服务间消息枚举

| 名称 | 生产者 | 消费者 | 语义 |
|---|---|---|---|
| CLIENT_CONNECTED | Gate | LoginSrv | 连接建立 |
| CLIENT_DISCONNECTED | Gate | LoginSrv/GameSrv | 连接关闭 |
| AUTH_REQUEST | LogGate | LoginSrv | 认证命令 |
| AUTH_RESULT | LoginSrv | LogGate | 认证结果 |
| TICKET_ISSUED | LoginSrv | SelGate | 票据签发事件 |
| CHARACTER_LIST_REQUEST | SelGate | DBSrv | 角色列表查询 |
| CHARACTER_SELECTED | SelGate | GameSrv | 角色选择结果 |
| SCENE_ENTER_REQUEST | SelGate | GameSrv | 请求进入场景 |
| PLAYER_MOVE_INTENT | GameGate | GameSrv | 移动意图 |
| WORLD_STATE_CHANGED | GameSrv | GameGate | 权威状态变化 |
| PERSIST_REQUEST | GameSrv | DBSrv | 持久化命令 |
| PERSIST_RESULT | DBSrv | GameSrv | 持久化结果 |
| SERVER_SHUTDOWN | ServerRuntime | All Services | 停服通知 |

服务间消息通过有界队列传递。队列容量、可靠性等级、超时和背压策略在阶段 B 实现时写入配置与测试。

## 4. 错误处理类别

- MALFORMED_PACKET：包头/长度不合法。
- UNSUPPORTED_PROTOCOL：协议版本不支持。
- UNKNOWN_OPCODE：未知操作码。
- AUTH_FAILED：认证失败。
- TICKET_EXPIRED：票据过期。
- TICKET_REPLAYED：票据重复使用。
- RATE_LIMITED：限频拒绝。
- QUEUE_FULL：可靠命令无法入队。
- RESOURCE_MISSING：关键资源缺失。
- RESOURCE_CORRUPT：资源损坏。
- RESOURCE_VERSION_MISMATCH：资源版本不兼容。

错误码数值与 wire 编码留待协议实现轮确定。
