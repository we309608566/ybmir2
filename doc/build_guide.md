# YBMir2 构建说明

## Android 构建特殊规则（重要）

1. 仓库不保存、不提交 `android/` 目录。该目录是构建时临时生成的 Android 平台工程，必须在仓库根目录的 `.gitignore` 中忽略。
2. 构建顺序：
   - 删除旧的临时 `android/` 目录。
   - 执行 `flutter create --platforms=android --project-name ybmir2 <项目根目录>`，临时生成 Android 平台文件。
   - 由 `scripts/build_android.sh` 自动修补 `android/app/src/main/AndroidManifest.xml`：声明 `READ_EXTERNAL_STORAGE`、`WRITE_EXTERNAL_STORAGE`，并将 `MainActivity` 固定为横屏。
   - 执行 `flutter pub get`。
   - 执行 `flutter build apk --release`。
3. 权限说明：
   - `READ_EXTERNAL_STORAGE`、`WRITE_EXTERNAL_STORAGE`：用于旧版 Android 上访问游戏资源目录 `/storage/emulated/0/mir2/`。
   - Android 版本较高时，传统存储权限受到系统分区存储规则限制。后续如需访问共享存储中的全部文件，再单独实现 `MANAGE_EXTERNAL_STORAGE` 的权限申请流程（包括 Dart 层引导用户进入系统设置）；仅在清单声明权限并不代表用户已授予该特殊访问权限。
   - 本构建脚本当前只注入上述传统读写权限，不擅自加入高版本 Android 的特殊权限申请流程。
4. 横屏：游戏强制横屏，以适配传奇原始画面比例。
5. 风险点：
   - 每次重新执行构建脚本都会删除并重新生成临时 `android/`。
   - 所有必须保留的 Android 侧配置都要写入 `scripts/build_android.sh` 的自动补丁逻辑，不能依赖手工修改或本机缓存。
   - 不要执行 `git add android`，也不要把临时 Android 工程提交到仓库。

## 构建操作

在仓库根目录执行：

```bash
bash scripts/build_android.sh
```

构建成功后 APK 位于：

```text
build/app/outputs/flutter-apk/app-release.apk
```

## 业务代码边界

本构建方案只负责临时生成 Android 平台工程、修补 Manifest 并构建 APK。既有 `lib/` Dart 业务代码、坐标模型、WIL 资源处理、GUI、状态机和网络代码保持原样；本方案不要求修改或迁移这些业务代码。

## GitHub Actions 工作流说明
APK 构建工作流仅在下面场景触发：
- push 到 `main` 分支
- push 到 `build/current-batch-a-apk` 分支
- 仓库内手动触发工作流（GitHub 网页端）

拉取请求（PR）所在分支的推送，不会自动触发 APK 构建。
本工具链路无法发起工作流手动触发。PR 自测请使用本地脚本 `scripts/build_android.sh`；如需 CI 产出 APK，将变更推送到 `build/current-batch-a-apk`。

## CI 阻塞说明
APK 构建工作流仅对 push 至 `main`、`build/current-batch-a-apk` 自动触发。
PR 分支推送不会自动触发打包；当前可用工具不支持调用 `workflow_dispatch` 手动运行。

测试包获取方式：
- 开发自测：本地执行 `scripts/build_android.sh`
- CI 构建测试包：将变更推送至 `build/current-batch-a-apk`
- 如果后续需要 PR 自动构建，需要修改 workflow 增加 `pull_request` 触发规则。

## Workflow 修改授权状态

当前未获得修改 `.github/workflows/build-apk.yml` 的授权，CI 流程维持原有内嵌逻辑不变。两套构建流程暂时分开维护，直到另行通知授权统一。

- `scripts/build_android.sh` 当前位于 PR #28，尚未并入 `main`，作为本地开发自测脚本。
- `main` 分支的 `build-apk.yml` 继续使用原有内嵌的 `flutter create`、清单补丁和 APK 打包逻辑。
- 收到明确授权之前，不发起、不执行该 workflow 的修改。
- 后续获得明确授权后，再提交 workflow 改动方案，将 CI 切换为调用 `bash scripts/build_android.sh`，实现本地与 CI 构建流程收敛。

## 当前流程卡点记录

- PR #28（引入 `scripts/build_android.sh`）尚未合并至 `main`；统一构建脚本目前只存在于 PR 分支。
- 当前最新提交没有自动对应的 CI APK 产出；PR 分支推送不会触发 `build-apk.yml`。
- `.github/workflows/build-apk.yml` 未获准变更，保持原有内嵌的 `flutter create`、清单补丁和 APK 打包逻辑。
- 真机验证尚未执行，暂无存储权限、资源加载、界面渲染、按钮热区及登录流程的验证结果；验收流程停留在真机验证前置步骤。

推进顺序：先完成 PR #28 评审并合并至 `main`；再按需推送至 `build/current-batch-a-apk` 或 `main` 触发 CI 产出 APK；取得 APK 后执行真机验证；全部验证通过后，再另行讨论是否授权修改 workflow，使 CI 调用 `scripts/build_android.sh`。

没有新的明确授权或 PR 合并通知前，不修改 workflow，也不宣称本地与 CI 构建流程已经统一。
