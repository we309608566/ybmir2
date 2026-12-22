# YBMir2 批次 A 构建说明

Flutter 3.16.9 / Dart 3.2。资源根目录固定为 `/storage/emulated/0/mir2/`，子目录为 `data/`、`map/`、`wav/`、`server/`。SQLite 仅作本地框架自检，测试账号 `test/123456`。TCP、消息编号及 WIL/WIX 解码均不接真实服务端或真实素材格式，留待后续阶段核验。

构建：`flutter pub get && dart format . && flutter analyze && flutter test && flutter build apk --release`。
