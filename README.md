# ybmir2 — Android native Mir2 client rebuild

Native Android client project for the Mir2 10th-anniversary resource and protocol profile.

## Runtime contract

- Landscape, fullscreen Android activity; startup opens the login canvas directly.
- Authoritative logical canvas: **640 × 480** with centered aspect-fit scaling and inverse hit testing.
- Original game resources remain external at:
  - `/storage/emulated/0/mir2/data`
  - `/storage/emulated/0/mir2/map`
  - `/storage/emulated/0/mir2/wav`
- The APK contains application code and the dragon-stone launcher icon, not the user's original resource archives.

## Implemented in code

- Native Android Canvas adapter and four-pass scene renderer (ground, decor, y-sorted objects, overlay).
- WZL/WZX decoder for the currently implemented profile, frame-origin preservation, bounded library/frame/bitmap caches, and WIL/WIX index discovery.
- MAP header/title parsing, strictly validated 12/14/20-byte cell records, block reads, collision checks, map-layer routing, player animation, camera following, joystick, and walk/run toggle; active joystick input is cancelled when Android pauses the Activity.
- Local mock CM/SM protocol flow for account login, registration, password change, server selection, character query/create/delete/select, RunGate login, BiQi map entry, and movement responses.
- Synthetic unit tests for protocol framing, registration buffers, resource parsing, scene transforms, map records, collision, and movement.

## Remaining validation and integration

- Compare decoder output and frame offsets with the actual 10th-anniversary `data` archives on the target Android device.
- Verify the exact original login/selection/creation artwork and hit areas against those assets.
- Wire the TCP session backend into the interactive UI when the real server endpoint/protocol configuration is supplied; the current UI uses the local mock backend.
- Complete WIL/WIX frame decoding if older resource sets must be supported.
- Audio, combat, skills, item pickup, and NPC interaction are outside the current login-to-BiQi-movement milestone.

See [docs/canvas-contract.md](docs/canvas-contract.md) and [docs/resource-loading.md](docs/resource-loading.md).
