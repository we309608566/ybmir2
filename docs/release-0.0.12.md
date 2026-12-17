# ybmir2 Android 0.0.12

## Included

- Native Android startup directly into the account login canvas.
- Local mock account flow: login, registration, password change, server selection, character create/delete/select, and entry to BiQi.
- External 10th-anniversary resource loading using WZL/WZX as primary and legacy WIL/WIX fallback; MAP parsing, collision, layered scene rendering, camera, joystick and walk/run toggle.
- TCP RunGate movement, basic attack, pickup, NPC click, source-layout merchant dialogue link selection, and learned-magic selection with source-layout CM_SPELL requests.
- Asynchronous server event handling for map music, actors, ground drops, struck HP, merchant dialogue and spell effects.
- Unit-test suite and Android debug APK assembly must pass before release publication.

## Install / runtime requirements

- Debug-signed APK for sideload testing.
- Copy the original game resources to `/storage/emulated/0/mir2/data`, `/storage/emulated/0/mir2/map`, and `/storage/emulated/0/mir2/wav`.
- Optional remote server settings belong in `/storage/emulated/0/mir2/server.cfg`; use values supplied by the server operator. Without a valid file the app uses the local mock session.

## Validation boundary

The CI suite validates code contracts and synthetic fixtures. Exact visual output against the user's actual 10th-anniversary archives, device-specific storage access, and the full live-server handshake still require installation and testing with the user's real assets and server configuration. Full merchant buy/sell/repair, complete inventory synchronization, and remaining authoritative combat/effect families are not claimed as complete in this release.