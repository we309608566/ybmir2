# app.json 运行配置

运行配置统一从 `/sdcard/mir2/app.json` 读取。配置缺失或字段无效时，服务端不会启动网络监听，也不会猜测协议参数。

当前接入的最小结构：

```json
{
  "packetSession": {
    "maxSessions": null,
    "maxPacketLength": null,
    "outboundQueueCapacity": null,
    "inboundRateCapacity": null,
    "inboundRateRefillPerSecond": null
  }
}
```

上述 `null` 是待填写占位符，不是可运行配置。所有字段必须由经确认的部署/协议参数填写：

| 字段 | 类型 | 说明 |
|---|---|---|
| maxSessions | integer | 同时允许的最大 Packet 会话数 |
| maxPacketLength | integer | 单包最大字节数；不得小于 7，且不得超过 u16 长度上限 |
| outboundQueueCapacity | integer | 每会话待发送队列容量 |
| inboundRateCapacity | number | 每会话入站令牌桶容量 |
| inboundRateRefillPerSecond | number | 每会话每秒补充令牌数 |

目前只完成上述 packetSession 配置的读取与校验；其他服务器、客户端、数据库、资源和网络参数尚未接入本配置入口。不得把临时协议包头解释为原版 Mir2 协议。
