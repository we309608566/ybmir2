# Mir2 Android Kotlin Client + Kotlin Server

This repository contains the pure-Kotlin Android client, shared protocol module, and standalone Kotlin/JVM gate/world server.

## Local resources

- Android client reads the original resources from `/sdcard/mir2/`.
- The client resolves `data/`, `map/`, and `wav/` directories case-insensitively; `music/` is optional.
- The client scans `data/` and `map/` recursively for matching `.wzl` + `.wzx` pairs; `.wix` files are detected as legacy indexes but are not used for the primary WZL path.
- The app does not download, repack, or bundle game assets.
- WZL/WZX frame parsing, supported pixel formats, raw/compressed payload handling, and remaining asset-validation caveats are documented in [docs/wzl-format.md](docs/wzl-format.md).
- The server resolves map ID 0 from `mir2/map/0.map`, `../mir2/map/0.map`, or `/storage/emulated/0/mir2/map/0.map` (case-insensitive folder/file lookup).
- MAP files use a 52-byte header and column-major 12-byte `TMapInfo` records. Both sides block background/foreground high-bit terrain cells and use cell-local closed-door checks for ordinary movement. The client mirrors `TMap.CanMove`; the server also models `TEnvirnoment.CanWalk`. The separate server map-gate check `ArroundDoorOpened` excludes the surrounding 3×3 area around a closed door. Active-player occupancy is enforced by the world session layer; NPC/monster occupancy still needs the world object layer.

## Server

From the repository root:

```bash
gradle :server:run
```

The server listens on TCP port 7100 and initializes the test account `123456 / 123456` plus the test character `测试勇者` in its SQLite database. New and changed passwords are stored using PBKDF2-HMAC-SHA256; the seeded legacy test password is upgraded after its first successful login.

## Android client

- Emulator default endpoint: `10.0.2.2:7100`.
- A physical device can use the login screen's server settings to enter the PC's LAN IP and port.
- The app requests access to `/sdcard/mir2/` before loading local resources.
- The login screen supports account registration, password changes, and editable credentials (default test login `123456 / 123456`).
- Character selection lists up to three account characters (including persisted gender) and supports selecting, creating and deleting them before entering map ID 0; the in-scene create overlay uses the original class and gender frames, and new accounts start with empty character slots.
- The in-game HUD includes an eight-direction virtual joystick and a WALK/RUN toggle; touch pointers are tracked independently for multi-touch.

## Build

```bash
gradle :app:assembleDebug :server:build
gradle :app:assembleRelease
```

The release signing configuration is kept separate from source control. Do not commit private keystore passwords or signing keys.
