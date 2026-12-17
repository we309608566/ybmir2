# v0.0.11 — Android client migration milestone

This release packages the first playable client-side migration milestone:

- Native Android startup opens directly into the account login canvas; no launcher shell is required.
- Pre-game flow includes account login, registration, password change, server/zone selection, character query/create/delete/select, and world entry.
- The scene uses a 640×480 logical canvas and original-coordinate input mapping.
- External 10th-anniversary resources are loaded from the device resource directory, with WZL/WZX as the primary archive format and legacy WIL/WIX fallback.
- The BiQi world scene includes map/collision loading, player rendering, camera follow, joystick movement, and walk/run switching.
- Local mock protocol flow supports offline testing; optional TCP gate configuration is read from server.cfg.
- TCP movement follows Delphi's one-way CM_WALK/CM_RUN semantics, with asynchronous SM_MOVEFAIL correction. RunGate event polling no longer holds the session monitor while waiting.
- Unit tests cover protocol framing, resources, UI hit zones, scene transforms, collision, movement, and world-event handling.

## Scope notes

This milestone targets the login-to-BiQi-and-movement path. Visual comparison against the user's actual 10th-anniversary archives and live-server handshake still require device/server-specific testing. Live merchant trading, authoritative server-side attack/skill effects, and inventory/loot operations remain later integration work; local mock gameplay is available for the current client-side test flow.
