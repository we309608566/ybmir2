# PC → Android 平台映射落地清单

基线：本文件按用户 2026-12-17 的详细要求制定。状态只代表仓库代码审查结果；“已实现”不等于设备验收通过。

## 1. 交付目录树（目标）

```text
app/src/main/
  AndroidManifest.xml
  java/com/mir2/android/
    MainActivity.kt
    client/
      lifecycle/       # ViewModel、SavedState、连接接管
      render/          # Choreographer、IRenderer、GLES/Canvas
      input/           # 320x200 热区、触摸语义转换
      transport/       # TransportFactory、LocalSocket/TCP/WebSocket
      config/          # 配置版本与缓存重建
    server/
      core/            # 前台 Service、HandlerThread、Looper、tick
      gate/            # LogGate、GameGate、SelGate
      login/           # 认证、一次性票据
      world/           # 权威状态、不可变快照
      db/              # 单写线程、事务与恢复
      transport/       # LocalSocket/TCP/WebSocket 接入
    resource/          # PathResolver、WIL/WIX、异步资源加载
  cpp/
    CMakeLists.txt
    mir2_jni.cpp       # 仅性能热点；所有导出函数带 ABI 版本和长度检查
core/src/main/kotlin/com/mir2/core/
  protocol/            # 显式小端协议编解码
  transport/           # Transport/Connection 契约
  security/            # 票据、限流、来源校验
  config/              # 不可变配置快照
  scene/               # 逻辑坐标、热区、场景数据契约
  time/                # 单调时钟接口
docs/
  architecture.md
  platform-mapping.md
  milestones.md
```

## 2. 线程与 Looper 模型

```text
Android Main Looper
  ├─ MainActivity / ViewModel / SavedState
  └─ startForegroundService()
       |
       v
ServerHostService
  └─ Mir2ServerHost HandlerThread + Looper
       ├─ Server Logic / World Tick（串行改权威状态）
       ├─ DB Worker（唯一写线程；事务/落盘）
       └─ LocalSocket Host
            └─ accept/IO workers（只收发字节、校验身份）
                 ⇅ LocalSocket（不共享堆对象）
Client Render Thread
  └─ Choreographer（帧驱动；只读不可变快照）
       ├─ IRenderer → GLES backend / Canvas backend
       └─ Input → 320×200 hotzone → PC semantic command
Resource Workers
  └─ 文件读取/解码/缓存；禁止在渲染线程执行磁盘 I/O
```

约束：World 状态只允许逻辑线程修改；DB 只写线程；渲染只读不可变快照。跨线程仅传消息、字节或不可变快照。所有计时用单调毫秒（服务端 tick 是权威时间）；渲染帧率不驱动游戏逻辑。

## 3. PC → Android 映射落地表

| # | PC 假设 → Android 映射 | 当前状态 | 缺口 / 落地要求 |
|---|---|---|---|
| 1 | 单进程多线程 → 单 APK；前台 Service + HandlerThread；Activity/渲染线程；LocalSocket 字节通信 | 部分实现 | Service 与 LocalSocket 骨架存在；六服务仅逻辑注册。补充真正消息分发、客户端连接管理及线程池限额；不得共享堆对象。 |
| 2 | 无生命周期 → Service 启停、事务回滚；ViewModel + SavedState 保持会话 | 部分实现 | onDestroy 已等待 HandlerThread 完成 socket/逻辑服务清理并等待线程退出；仍无持久化事务回滚；Activity 重建接管未实现。 |
| 3 | Windows 消息泵 → 服务端 Looper + elapsedRealtime tick；客户端 Choreographer | 部分实现 | HandlerThread 已有；固定 tick、elapsedRealtime 时钟、Choreographer 渲染循环均未落地。 |
| 4 | 直接 bind 固定端口 → 随机 TCP 端口 + 一次性票据 + 来源校验；同机 LocalSocket | 部分实现 | LocalSocket 随机名称、UID 校验、一次性票据骨架存在；TCP/WebSocket、随机端口公告/发现、完整 Transport 接口、来源校验策略未实现。 |
| 5 | PC 路径/注册表 → PathResolver；素材只读 /sdcard/mir2，写数据仅私有目录 | 部分实现 | 存储权限检查存在；多个类仍硬编码路径；私有目录持久化与统一 PathResolver 未实现。 |
| 6 | ANSI/GBK → 内部 UTF-8，边界集中转换 | 待实现 | 未发现集中编码边界适配器；新增协议和配置一律 UTF-8，旧数据 GBK 转换需单独封装。 |
| 7 | x86 小端 → 所有协议/素材显式 LE 读写 | 部分实现 | WIX/WIL 使用显式字节读取；完整网络协议编码/解码器及字段长度校验未实现。 |
| 8 | 混合 tick/秒 → int64 单调毫秒；服务端 tick 权威、客户端插值 | 部分实现 | 票据原先使用 wall clock（本提交改为 monotonic）；游戏 tick、快照时间戳、插值缓冲未实现。 |
| 9 | 全局变量/临界区 → World 单线程、DB 单写、快照只读 | 部分实现 | 有界消息队列与单调时钟令牌桶已实现基础类；World 串行状态机、DB Worker、不可变快照契约未实现；限流器尚未接入网络入口。 |
| 10 | GDI/DirectDraw → SurfaceView + GLES/Canvas 双后端 IRenderer | 待实现 | 当前无游戏场景渲染器、SurfaceView、GLES/Canvas 后端或 IRenderer。 |
| 11 | 鼠标键盘 → 触摸映射到 320×200 热区和 PC 点击/拖拽/右键语义 | 部分实现 | 320×200 坐标转换及热区表骨架存在；触摸事件接入、语义转换、三分辨率验收未实现。 |
| 12 | 内部 UTF-8、UI 文案资源表 | 待实现 | MainActivity 仍硬编码中文；需 strings 资源表和统一文本入口。 |

## 4. JNI 边界与导出签名（目标 ABI v1，尚未实现）

原则：JNI 只放经基准测试确认的素材解码、热区命中、CRC/加解密热点。JNI 调用只允许后台线程。所有输入均检查指针、长度、维度和 ABI 版本；错误返回状态码，不抛出未捕获异常。so 加载失败由 Kotlin 实现兜底。

建议 C ABI（长度使用 uint32_t，返回 int32_t 状态码）：

| 导出函数 | 签名 | 说明 |
|---|---|---|
| 版本 | `int32_t mir2_native_abi_version(uint32_t* out_version)` | 返回 ABI 版本 |
| WIL 帧解码 | `int32_t mir2_decode_wil_v1(const uint8_t* src, uint32_t src_len, uint8_t* dst, uint32_t dst_cap, uint32_t* out_len)` | 严格校验帧切片、宽高、palette、RLE 边界 |
| 热区命中 | `int32_t mir2_hit_test_v1(const uint8_t* table, uint32_t table_len, int32_t x, int32_t y, int32_t* out_id)` | 逻辑坐标命中；非法表返回错误 |
| CRC32 | `int32_t mir2_crc32_v1(const uint8_t* src, uint32_t src_len, uint32_t* out_crc)` | 校验和热点 |
| 加解密 | `int32_t mir2_crypt_v1(uint32_t algorithm, const uint8_t* key, uint32_t key_len, const uint8_t* src, uint32_t src_len, uint8_t* dst, uint32_t dst_cap, uint32_t* out_len)` | 仅在确认原协议算法后实现，禁止自创兼容算法 |

错误码建议：0 成功；-1 ABI 不匹配；-2 空指针；-3 长度非法；-4 输出缓冲区不足；-5 格式/维度非法；-6 解码失败；-7 不支持算法。上述为目标签名，不得标为现有导出函数。

## 5. T 验收命令与通过标准

执行前先运行纯 Kotlin 单元测试；下列 Android 端验收需要真实设备，当前不使用模拟器。

```bash
./gradlew --no-daemon :core:test :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am force-stop com.mir2.android
adb shell monkey -p com.mir2.android 1
adb logcat -d -s Mir2Server Mir2Client Mir2Transport Mir2Config
```

| 用例 | 用户定义 | 自动化/设备验收口径 | 当前状态 |
|---|---|---|---|
| T2 | 进场景 | 登录/选角流程成功后进入测试地图；服务端创建唯一会话与角色快照；客户端绘制首帧并记录 sceneId/tick | 未实现 |
| T4 | 重连接管（Activity 重建不重连） | 记录连接 ID；旋转/折叠触发 Activity 重建；连接 ID 不变、LocalSocket 不重新握手、SavedState 恢复 UI；真正断线后才执行接管 | 未实现 |
| T5 | 令牌桶限流 | 配置容量/补充速率；突发不超过桶容量，持续速率符合配置；超限拒绝并计数，逻辑线程不卡顿 | 部分实现（单调时钟 TokenBucketRateLimiter 与单元测试已提交；尚未接入网络入口/日志计数） |
| T8 | 三分辨率热区一致 | 对 320×200 逻辑表，在三种屏幕尺寸/密度下使用同一逻辑点命中同一 action；黑边点击必须返回 miss | 部分实现（坐标换算有单测；三档完整验收未执行） |
| T10 | 配置热更 | 原子替换 JSON 配置；版本号递增并广播；客户端收到版本后重建受影响缓存；非法配置保留 last-known-good | 部分实现（热区 JSON reload 骨架存在；版本广播/缓存重建未实现） |

禁止将未执行的设备测试标记为通过。每次报告附命令退出码、对应测试名和关键日志行；未取得日志就标记“未执行/无证据”。

## 6. 已知风险与决策边界

- 320×200 是输入热区逻辑空间；场景画布可独立采用 640×480，二者通过明确变换接口衔接，不可共用未经定义的坐标。
- Android 前台 Service 不能保证进程永不被系统回收；必须实现可恢复状态和幂等启动。
- MANAGE_EXTERNAL_STORAGE 是特殊权限，不应假定用户已授权；无权限时必须显示可操作的目录/权限引导。
- LocalSocket 只适用于同机；远端 TCP/WebSocket 必须另做 TLS、认证、随机端口与来源限制。
- JNI 是热点优化，不是首轮业务前置条件；先有 Kotlin 参考实现和一致性测试，再引入 C++。
