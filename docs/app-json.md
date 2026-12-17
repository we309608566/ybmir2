# app.json 运行配置

运行配置统一从 `/sdcard/mir2/app.json` 读取。配置缺失或字段无效时，服务端不会启动 LocalSocket 监听，也不会猜测协议、流量或数据库队列参数。

当前接入结构：

```json
{
  "packetSession": {
    "maxSessions": null,
    "maxPacketLength": null,
    "outboundQueueCapacity": null,
    "inboundRateCapacity": null,
    "inboundRateRefillPerSecond": null
  },
  "database": {
    "writerQueueCapacity": null
  }
}
```

上述 `null` 是待填写占位符，不是可运行配置。所有字段必须由经确认的部署/协议参数填写：

| 字段 | 类型 | 说明 |
|---|---|---|
| packetSession.maxSessions | integer | 同时允许的最大 Packet 会话数 |
| packetSession.maxPacketLength | integer | 单包最大字节数；不得小于 7，且不得超过 u16 长度上限 |
| packetSession.outboundQueueCapacity | integer | 每会话待发送队列容量 |
| packetSession.inboundRateCapacity | number | 每会话入站令牌桶容量 |
| packetSession.inboundRateRefillPerSecond | number | 每会话每秒补充令牌数 |
| database.writerQueueCapacity | integer | 单写者数据库命令队列容量 |

Android 宿主现在会在读取配置后创建 `Mir2DatabaseWriter`，并在服务关闭时停止接收命令、排空已接受任务后关闭 SQLite。数据库 writer 目前已纳入服务生命周期，但 LoginSrv/DBSrv 业务 handler 尚未接入。

目前服务器/客户端/资源/TCP 的其他配置仍未接入本配置入口。不得把临时协议包头解释为原版 Mir2 协议。