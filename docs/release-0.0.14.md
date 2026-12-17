# ybmir2 Android 0.0.14

## Included

- All 0.0.13 features: native login-to-BiQi, WZL/WZX resource loading, joystick walk/run, source-layout remote spells, tagged NPC dialogue, merchant buy/sell/repair requests, bag/equipment windows, item use/drop/equip/unequip, gold balance/drop, and server item catalog.
- Delphi CM_OPENDOOR request layout: Recog=door ID, Param=tile X, Tag=tile Y.
- Remote interaction button selects nearby server-known closed doors after nearby ground items and NPCs.
- Server door open/close/locked events retain door IDs, update collision state, and prevent automatic interaction with known locked/open doors.
- Tests cover door-ID coordinate packing and nearest-door filtering.

## Verification

- Unit tests and Android debug APK assembly are required to pass in the 0.0.14 release workflow.
- APK is debug-signed for sideload installation.

## Runtime requirements and remaining integration

- Place the original 10th-anniversary archives under /storage/emulated/0/mir2/data, /map, and /wav; the APK does not bundle these user-owned archives.
- Configure /storage/emulated/0/mir2/server.cfg with the operator-provided login-gate host, port, and server selection name for live server testing.
- Live-server acceptance of door, merchant, inventory, movement, and spell commands still requires validation against the target server.
- Full inventory synchronization, remaining authoritative skill/effect variants, uncommon MagicFire/map-object events, and original artwork/hit-area comparison remain integration work.