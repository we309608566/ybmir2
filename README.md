# ybmir2 — Stage 1 (Dart / Kotlin Android shell)

This branch starts the current Dart-first implementation line and does not reuse the obsolete C++/NDK A0 scaffold.

## Current scope
- Flutter/Dart presentation shell and Android host generation.
- Local mock authority and request/response loop for login, role list, role selection, move and attack acknowledgements.
- Scene-canvas placeholder and virtual joystick / walk-run / attack controls.
- Debug message panel.
- Stage 1 Android CI builds a debug APK and uploads it as an Actions artifact.

## Not yet implemented
- Native Android all-files permission gate and strict external resource directory validation.
- Full bidirectional Kotlin ↔ Dart message bridge and independent authority tick loop.
- Production renderer, original resource parsing, original server data source and Lua.
- Real-device acceptance.

Mock login accepts any non-empty account and password. This is a development scaffold, not an original Mir2 login implementation.
