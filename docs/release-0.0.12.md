# ybmir2 Android 0.0.12

## Included

- Native Android startup directly to the account login canvas.
- Local mock account flow: login, registration, password change, server/zone selection, character create/delete/select, and BiQi entry.
- 640×480 logical scene, WZL/WZX primary resource loading, legacy WIL/WIX fallback, MAP parsing/collision, camera, joystick, and walk/run.
- RunGate one-way CM_WALK / CM_RUN with asynchronous SM_MOVEFAIL correction.
- Remote ground-item pickup (CM_PICKUP) and NPC click (CM_CLICKNPC).
- Delphi SM_MERCHANTSAY parsing: NPC name, line breaks, centered text, and clickable tagged links; selected link tags are submitted with CM_MERCHANTDLGSELECT.
- Server learned-magic list (SM_SENDMYMAGIC) and source-layout CM_SPELL requests.
- SM_STRUCK 16-byte Delphi body decoding, monster HP update, and struck reaction; remote-human struck updates.
- Bounded event processing and background network command execution.

## Verification

- Full Gradle unit-test suite passed.
- Android debug APK assembly passed.
- The APK is debug-signed for sideload installation.

## Runtime requirements and remaining integration

- Place the original 10th-anniversary archives on the device under /storage/emulated/0/mir2/data, /map, and /wav; the APK does not bundle these user-owned archives.
- Configure /storage/emulated/0/mir2/server.cfg with the actual server operator's login-gate host, port, and server selection name to use a live server. No public server endpoint is embedded.
- Visual comparison of frame offsets and original UI hit areas still requires the actual device archives and user-side testing.
- Live merchant buy/sell/repair transactions, complete authoritative inventory/loot synchronization, and remaining server-authoritative skill/effect families are not claimed complete by this release.
