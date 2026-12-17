# ybmir2 — Android native Mir2 client rebuild

Native Android client project for the Mir2 10th-anniversary resource and protocol profile.

## Runtime contract

- Landscape, fullscreen Android activity; startup opens the login canvas directly.
- Authoritative logical canvas: **640 × 480** with centered aspect-fit scaling and inverse hit testing.
- Original game resources remain external at:
  - `/storage/emulated/0/mir2/data`
  - `/storage/emulated/0/mir2/map`
  - `/storage/emulated/0/mir2/wav`
  - `/storage/emulated/0/mir2/Music` (optional map MP3 tracks)
- The APK contains application code and the dragon-stone launcher icon, not the user's original resource archives.

## Prepared remote login-gate configuration (not active yet)

The parser and TCP backend are ready for integration, but the current Activity does not read this file or connect to a live gate. Session operations still run synchronously in the Canvas UI; wiring live networking before moving them to a worker thread risks blocking the UI and triggering Android's network-on-main-thread protection. Once asynchronous session dispatch is integrated, the expected file at `/storage/emulated/0/mir2/server.cfg` is:

```ini
host=your-login-gate-host
port=7000
server_name=your-server-selection-name
connect_timeout_ms=5000
response_timeout_ms=10000
```

The host, port, and server-selection name must match the actual server configuration. Credentials are entered on the login screen and are not stored in this file. The example values above are placeholders, not a working public server; creating the file alone does not enable remote connections.

## Implemented in code

- Native Android Canvas adapter and four-pass scene renderer (ground, decor, y-sorted objects, overlay).
- WZL/WZX decoder for the 10th-anniversary profile plus legacy WIL/WIX fallback decoding, including the original Delphi Pascal-string headers, version-dependent index offsets, 8-bit palette frames, and the compact RGB565 profile; frame origins and bounded library/frame/bitmap caches are preserved.
- MAP header/title parsing, strictly validated 12/14/20-byte cell records, block reads, collision checks, map-layer routing, animated foreground frames, door frame offsets, Delphi additive-effect blending/anchors, player animation, camera following, joystick, walk/run toggle, and mobile attack/skill/interaction controls; active joystick input is cancelled when Android pauses the Activity.
- Local mock CM/SM protocol flow for account login, registration, password change, server selection, character query/create/delete/select, RunGate login, BiQi map entry, movement responses, and basic CM_HIT/CM_HEAVYHIT attack actions.
- Scene-attached local combat model with MAP-bounded monster actors, tap-to-select targets, normal/heavy damage, experience and level progression, range/mana/cooldown-checked fireball/lightning/poison/heal skills, ground-item pickup and stack inventory, NPC dialogue, and a player-vitals HUD. Source-derived MA9–MA47 action families plus appearance-dependent race-50 variants use per-family action frame bands, direction strides, hit reactions, and death timing; the local strawman (race 18 / appearance 27) resolves to Mon3 WZL and the deer (race 52 / appearance 0) resolves to Mon1 WZL when those assets exist. Unsupported monster families and entities without usable appearance/look indexes retain diagnostic world markers; NPC sprites are rendered from `Npc.wzl`, while ground drops use the original `DnItems.wzl` library indexed directly by `Looks`. These are local simulation semantics, not original wire IDs or live RunGate integration.
- Bounded Android SoundPool WAV effects from the external `wav` directory, `sound.lst` index mapping, safe relative-path validation, lazy loading, and Activity pause/resume/release handling; login, selection, attack, and terrain-aware alternating walk/run footsteps trigger indexed sounds.
- Separate looping WAV BGM channel using the original login and character-selection tracks when those files exist; BGM follows scene transitions and pauses/resumes with the Activity. A separate non-looping MP3 map-music channel resolves `Music/<SM_MAPDESCRIPTION.Recog>.mp3` independently and also follows Activity lifecycle. The TCP backend validates the map-description start packet and forwards the received music ID. A validated `server.cfg` parser and injectable TCP backend are implemented, but the interactive Activity deliberately remains on the local mock session until all gate operations are moved off the UI thread. The config file is not active yet.
- Original human basic-attack, heavy-hit, and spell (`ActSpell`) frame bands with one-shot animation completion back to standing; monster MA9–MA47 action families and race-50 appearance variants use per-family frame counts, tick intervals, direction strides, hit reactions, and bounded death poses.
- The local combat world is retained across temporary Android View detach/reattach, including player tile/facing, vitals, monster health/actions, selected target, ground items, and inventory; a deliberate resource reload resets the local session.
- Synthetic unit tests for protocol framing, registration buffers, resource parsing, WZL/WZX and WIL/WIX decoding, `sound.lst` parsing, terrain footstep mapping, scene transforms, map records, collision, movement, attack frame timing, and touch zones.

## Remaining validation and integration

- Compare decoder output and frame offsets with the actual 10th-anniversary `data` archives on the target Android device.
- Verify the exact original login/selection/creation artwork and hit areas against those assets.
- Move gate operations to a background worker, wire the prepared `server.cfg` and TCP backend into the interactive session, then validate the handshake against the actual server; no real host/port is assumed or embedded in the APK.
- Compare WIL/WIX fallback output and palette/origin behavior against any older real resource archives if those sets are required.
- Compare source-derived MA9–MA47 and race-50 monster frame offsets plus NPC/item appearance indexes against the actual 10th-anniversary archives before treating them as visually verified. NPC and ground-item frame lookup is implemented when the server supplies appearance/look indexes; mock entities without those indexes retain diagnostic markers.
- Connect real RunGate combat messages and asynchronous world-entity updates through a persistent TCP event pump; current combat, skills, loot, and NPC dialogue are local mock simulation only.

See [docs/canvas-contract.md](docs/canvas-contract.md), [docs/resource-loading.md](docs/resource-loading.md), and [docs/server-config.md](docs/server-config.md).
