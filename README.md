# ybmir2 — Stage 1 (Dart core + Kotlin Android host)

This branch follows `ybmir2_dev_detail.md`. It is an incremental Stage 1 implementation, not an original Mir2-compatible playable client yet.

## Implemented in this branch
- Flutter/Dart Android shell with MANAGE_EXTERNAL_STORAGE request and checks for `/storage/emulated/0/mir2/{data,map,wav,server}`.
- Kotlin Android host endpoint and bidirectional Flutter MethodChannel for host lifecycle events, ping and diagnostic log forwarding.
- Shared protocol enum (IDs 1–7 and 100–109), serializable message model and queued message bus with snapshot dispatch.
- Mock data source using the documented `test / 123456` credentials and one sample role.
- Authority timer loop, login/role selection handlers, movement/attack acknowledgement packets.
- Presentation sync subscriptions and a five-layer renderer skeleton with a grid test layer.
- External resource path resolver and bounded LRU cache skeleton. No resource format is guessed or parsed in Stage 1.
- Contract tests for protocol IDs, message dispatch, mock credentials and resource root.

## Explicitly not complete
- JNI/liblua bridge, Lua VM and Lua sandbox (Stage 2; Lua must remain inactive in Stage 1).
- OriginalFileServerDataSource, DB/TXT parsing, WIL/WIX/MAP/WAV decoding, original login assets and original UI.
- Actual five-layer game rendering; Entity/Effect/UI layers are currently placeholders.
- Original Mir2 movement/collision/combat rules and verified Tick rate/tile size.
- Device-side acceptance by the user.

## Important path mapping
The manual names the device root as `/mir2`. On Android shared storage this project maps it to `/storage/emulated/0/mir2`. It does not interpret `/mir2` as the Linux filesystem root.

## Stage 1 acceptance
CI must pass static analysis, contract tests and Android APK build. The user must then install and verify the APK on a real Android device. Build success alone does not complete Stage 1.
