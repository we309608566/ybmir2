# 数据库 schema 与持久化范围

状态：第一阶段代码已实现；尚未接入 ServerHostService 或完整登录业务。

## 存储位置与线程模型

- 使用 Android SQLiteOpenHelper，数据库名为 `mir2.db`，由 Android 放在应用私有 databases 目录。
- 所有公开的账号/角色读写入口通过 `Mir2DatabaseWriter` 提交到有界 FIFO 单写线程。
- 队列满时返回失败，不阻塞 UI、World Tick 或网络 reader。
- 关闭时停止接收新命令，排空已接受命令，再由后台关闭 SQLite helper；不在 Android 主线程等待。
- 队列容量必须由后续统一 app.json 的数据库配置明确提供；当前构造器要求调用方显式传入，不提供猜测默认值。

## 当前 schema

| 表 | 用途 | 当前字段范围 |
|---|---|---|
| accounts | 账号与注册资料 | username、password_hash、user_name、ss_no、phone、quiz/answer、email、birthday、mobile_phone、memo 等 |
| characters | 角色档案 | account_id、name、job、sex、hair、level、map、x/y、hp/mp、exp、gold、selected |
| character_items | 角色物品数据 | character_id、slot_type、slot_index、item_data |

字段名、初始角色坐标/属性及账号注册资料列参考 `pyq0109/mirgo/internal/storage/sqlite.go` 的公开实现。它是参考实现，不是官方旧数据库文件格式证明。

## 已实现 repository 操作

- 创建账号（调用方必须提供 password_hash；此层不接收或保存明文密码）。
- 查询账号及注册资料。
- 修改密码哈希、整条更新账号注册资料；legacy `TUserEntry`/`TUserEntryAdd` 已有字段映射。
- 创建角色、列出账号角色。
- 删除角色时在同一事务中删除关联 character_items。
- 在同一事务中清除旧 selected 并设置指定角色 selected，且验证角色属于该账号。
- 更新角色地图与坐标。

## 尚未实现

- 密码哈希算法与原版账号认证策略；不得把明文密码直接传给 passwordHash 参数。
- 账号修改密码/注册资料完整更新流程。
- 官方旧 DB 文件兼容导入、版本迁移与备份恢复。
- guilds、castle、npc_upgrades、npc_data 等服务端表。
- 物品背包/装备的业务结构与完整存取 API。
- app.json 数据库参数接入、ServerHostService 生命周期托管及 LoginSrv/DBSrv handler。
- 多进程并发写策略；当前目标是单 APK 内单写线程。

## 安全与一致性约束

1. 账号名与角色名使用 SQLite 唯一约束；角色归属由外键约束。
2. 删除与选角使用 SQLite transaction，避免只更新一半。
3. 远端请求不能直接持有 SQLiteDatabase 或绕过 writer。
4. schema 变更必须新增明确版本迁移；当前不执行破坏性自动升级。
