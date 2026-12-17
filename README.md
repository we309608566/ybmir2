# ybmir2 — Android native Mir2 client rebuild

Native Android client project for the Mir2 10th-anniversary resource and protocol profile.

Current Android app version: **0.0.14** (versionCode 30). The latest CI build passed unit tests and Android APK assembly; its debug APK is available as a [workflow artifact](https://github.com/we309608566/ybmir2/actions/runs/49977521848). No v0.0.14 GitHub Release has been published yet. The APK is debug-signed for sideload testing.

Version 0.0.14 adds source-layout CM_OPENDOOR requests, nearest-door interaction, automatic open requests when movement reaches a closed door, and server-authoritative door open/close updates to both MAP rendering and collision; locked-door responses are surfaced to the player. It retains the world-HUD bag and gold balance panel, gold drop, Delphi standard-item and 13-slot equipment snapshots, consumable use/drop/equip/unequip requests with follow-up authoritative bag refresh, coalesced snapshot refreshes that preserve in-flight item changes, merchant buy/sell/repair operations with inventory refresh, remote spell selection, tagged NPC dialogue, struck reactions, and native login-to-BiQi movement. Source-derived spell effect routing includes Magic2, Mon21, Mon22, and Dragon libraries, with bounded animation advancement for large elapsed times.

## Runtime contract

- Landscape, fullscreen Android activity; startup opens the login canvas directly.
- Authoritative logical canvas: **640 × 480** with centered aspect-fit scaling and inverse hit testing.
- Original game resources remain external at:
  - `/storage/emulated/0/mir2/data`
  - `/storage/emulated/0/mir2/map`
  - `/storage/emulated/0/mir2/wav`
  - `/storage/emulated/0/mir2/Music` (optional map MP3 tracks)
- The APK contains application code and the dragon-stone launcher icon, not the user's original resource archives.

## Optional remote login-gate configuration

At startup, if `/storage/emulated/0/mir2/server.cfg` exists and passes validation, the Activity installs the TCP login-gate backend. If the file is absent or invalid, the deterministic local mock remains active. All blocking gate operations and world movement requests run on a serial worker rather than the Android UI/render thread.

```ini
host=your-login-gate-host
port=7000
server_name=your-server-selection-name
connect_timeout_ms=5000
response_timeout_ms=10000
```

Replace the host, port, and server-selection name with values supplied by the server operator. Credentials are entered on the login screen and are not stored in this file. The example values are placeholders, not a working public server. The RunGate address is negotiated through the login protocol; it is not guessed or embedded in the APK. See [docs/server-config.md](docs/server-config.md).

## Implemented in code

- Native Android Canvas adapter and four-pass scene renderer (ground, decor, y-sorted objects, overlay).
- WZL/WZX decoder for the 10th-anniversary profile plus legacy WIL/WIX fallback decoding, including the original Delphi Pascal-string headers, version-dependent index offsets, 8-bit palette frames, and the compact RGB565 profile; frame origins and bounded library/frame/bitmap caches are preserved.
- MAP header/title parsing, strictly validated 12/14/20-byte cell records, block reads, collision checks, map-layer routing, animated foreground frames, door frame offsets, Delphi additive-effect blending/anchors, player animation, camera following, joystick, walk/run toggle, and mobile attack/skill/interaction controls; active joystick input is cancelled when Android pauses the Activity.
- Local mock CM/SM protocol flow for account login, registration, password change, server selection, character query/create/delete/select, RunGate login, BiQi map entry, movement responses, and basic CM_HIT/CM_HEAVYHIT attack actions.
- Scene-attached local combat model with MAP-bounded monster actors, tap-to-select targets, normal/heavy damage, experience and level progression, range/mana/cooldown-checked fireball/lightning/poison/heal skills, ground-item pickup and stack inventory, NPC dialogue, and a player-vitals HUD. Source-derived MA9–MA47 action families plus appearance-dependent race-50 variants use per-family action frame bands, direction strides, hit reactions, and death timing; the local strawman (race 18 / appearance 27) resolves to Mon3 WZL and the deer (race 52 / appearance 0) resolves to Mon1 WZL when those assets exist. Unsupported monster families and entities without usable appearance/look indexes retain diagnostic world markers; NPC sprites are rendered from `Npc.wzl`, while ground drops use the original `DnItems.wzl` library indexed directly by `Looks`. These are local simulation semantics, not original wire IDs or live RunGate integration.
- Bounded Android SoundPool WAV effects from the external `wav` directory, `sound.lst` index mapping, safe relative-path validation, lazy loading, and Activity pause/resume/release handling; login, selection, attack, and terrain-aware alternating walk/run footsteps trigger indexed sounds.
- Confirmed RunGate world events: `SM_MAPDESCRIPTION` updates map music; `SM_ITEM_SHOW` inserts or refreshes a ground drop by server object ID and `Looks` frame in `DnItems.wzl`; `SM_ITEM_HIDE` removes that exact object. Remote `CM_PICKUP` is sent as a one-way request and waits for server-owned item removal; nearby NPCs send source-confirmed `CM_CLICKNPC`. `SM_MERCHANTSAY` is parsed into NPC name, lines, centered text, and tagged links; selected links are sent unchanged with `CM_MERCHANTDLGSELECT`. Remote skill controls send source-layout `CM_SPELL` magic and target coordinates. `CM_QUERY_BAG_ITEMS` retrieves the Delphi 10-byte slot records; the authoritative server bag snapshot is stored separately from the local mock inventory. `SM_STD_ITEMS` decodes the 38-byte item-definition records and supplies original item names/stats for bag actions and merchant display. The world HUD bag panel supports server-backed item use and one-item drop; equipment take-on/off packet methods are wired. Source-confirmed Delphi `TCharDesc` messages now update non-human actor movement, direction, appearance, hit/death animation, HP, name, and hide/despawn state; race-0 remote humans render through original `Hum.wzl`, `Hair.wzl`, and `Weapon.wzl` frame bands and follow server movement, turn, normal/heavy/big-hit, struck, sit, death, spell-cast, and space-move visibility events. `SM_MAGICFIRE` supports Delphi and packed RunGate layouts, resolves caster/target positions, and renders source-mapped Magic/Magic2/WMon21/WMon22 flight, ground, explosion, lightning, and monster-magic frames in the Y-sorted world pass; failed casts/world cleanup discard stale effects. `SM_STRUCK` decodes the Delphi 16-byte `TMessageBodyWL`, updates monster HP, and starts the source-mapped struck reaction; remote-human struck events update their appearance and reaction. Race-50 `TNpcActor` records are discovered and rendered through `Npc.wzl`, with movement, appearance, name, hide, and cleanup updates; `SM_MERCHANTSAY` text is surfaced to the player. `SM_CLEAROBJECTS` clears remote actors while preserving the local player and ground drops. TCP `CM_WALK`/`CM_RUN` uses the original one-way Delphi action layout (`Recog=MakeLong(destination X,Y)`, `Tag=direction`); local movement starts immediately, and an asynchronous self `SM_MOVEFAIL` restores the authoritative tile. `SM_WALK`/`SM_RUN` are remote-actor broadcasts, not self acknowledgements.
- Separate looping WAV BGM channel using the original login and character-selection tracks when those files exist; BGM follows scene transitions and pauses/resumes with the Activity. A separate non-looping MP3 map-music channel resolves `Music/<SM_MAPDESCRIPTION.Recog>.mp3` independently and also follows Activity lifecycle. The TCP backend validates the map-description start packet and forwards the received music ID. A validated `server.cfg` parser is wired into Activity startup; a valid file selects the TCP login/session backend, while an absent or invalid file keeps the local mock. Login, registration, password change, server selection, character creation/deletion/selection, world entry, and walk/run movement use the serial background command worker. The RunGate receiver uses its own bounded worker thread.
- Original human basic-attack, heavy-hit, big-hit, struck, sit-down, death, and spell (`ActSpell`) frame bands with source-derived timings and terminal poses; monster MA9–MA47 action families and race-50 appearance variants use per-family frame counts, tick intervals, direction strides, hit reactions, and bounded death poses.
- The local combat world is retained across temporary Android View detach/reattach, including player tile/facing, vitals, monster health/actions, selected target, ground items, and inventory; a deliberate resource reload resets the local session.
- Synthetic unit tests for protocol framing, registration buffers, resource parsing, WZL/WZX and WIL/WIX decoding, `sound.lst` parsing, terrain footstep mapping, scene transforms, map records, collision, movement, attack frame timing, and touch zones.

## Remaining validation and integration

- Compare decoder output and frame offsets with the actual 10th-anniversary `data` archives on the target Android device.
- Verify the exact original login/selection/creation artwork and hit areas against those assets.
- Validate the TCP handshake and full login/character/world sequence against the actual server using its supplied `server.cfg`; no real host/port is assumed or embedded in the APK.
- Compare WIL/WIX fallback output and palette/origin behavior against any older real resource archives if those sets are required.
- Compare source-derived MA9–MA47 and race-50 monster frame offsets plus NPC/item appearance indexes against the actual 10th-anniversary archives before treating them as visually verified. NPC and ground-item frame lookup is implemented when the server supplies appearance/look indexes; mock entities without those indexes retain diagnostic markers.
- Core authoritative inventory code is implemented: bag/equipment snapshots, standard-item catalog, item mutation invalidation, ground-item show/hide, post-mutation refresh, and coalesced refresh with timeout/retry. Remaining integration is to compare target-server stack/loot semantics and merchant transaction acceptance.
- Source-confirmed Magic/Magic2/Mon21/Mon22/Dragon effect resource routing and local/remote hit/death animation updates are implemented. Remaining code work includes additional server-authoritative skill-effect variants and uncommon MagicFire/map-object event families. The TCP event pump preserves unknown packets as bounded opaque events. Non-human actor movement, hit/death state, and ground-item show/hide are applied; server-authoritative player vitals/death and monster struck HP are applied. TCP `CM_HIT`/`CM_HEAVYHIT` uses the original one-way Delphi layout (`Recog=MakeLong(current X,Y)`, `Tag=direction`) and starts the local attack animation without waiting for a self echo. Remote spell requests use the server's `SM_SENDMYMAGIC` learned-magic list and source-layout `CM_SPELL` fields; merchant dialogue links are parsed and submitted unchanged with `CM_MERCHANTDLGSELECT`.

See [docs/release-0.0.14.md](docs/release-0.0.14.md), [docs/canvas-contract.md](docs/canvas-contract.md), [docs/resource-loading.md](docs/resource-loading.md), and [docs/server-config.md](docs/server-config.md).
