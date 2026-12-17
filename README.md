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
- WZL/WZX decoder for the 10th-anniversary profile plus legacy WIL/WIX fallback decoding (8-bit palette and 16-bit RGB565), frame-origin preservation, and bounded library/frame/bitmap caches.
- MAP header/title parsing, strictly validated 12/14/20-byte cell records, block reads, collision checks, map-layer routing, animated foreground frames, door frame offsets, Delphi additive-effect blending/anchors, player animation, camera following, joystick, walk/run toggle, and mobile attack/skill/interaction controls; active joystick input is cancelled when Android pauses the Activity.
- Local mock CM/SM protocol flow for account login, registration, password change, server selection, character query/create/delete/select, RunGate login, BiQi map entry, movement responses, and basic CM_HIT/CM_HEAVYHIT attack actions.
- Scene-attached local combat model with bounded monster actors, normal/heavy damage, experience and level progression, range/mana/cooldown-checked fireball/lightning/poison/heal skills, ground-item pickup and stack inventory, NPC dialogue, and server-authoritative player vitals. Mock monsters, loot and NPCs are represented by depth-sorted world markers; these are local simulation semantics, not original resource sprites, wire IDs or live RunGate integration.
- Bounded Android SoundPool WAV effects from the external `wav` directory, `sound.lst` index mapping, safe relative-path validation, lazy loading, and Activity pause/resume/release handling; login, selection, attack, and terrain-aware alternating walk/run footsteps trigger indexed sounds.
- Separate looping WAV BGM channel using the original login and character-selection tracks when those files exist; BGM follows scene transitions and pauses/resumes with the Activity. A separate looping MP3 map-music channel resolves `Music/<SM_MAPDESCRIPTION.Recog>.mp3` independently and also follows Activity lifecycle. The audio channel and View callback are implemented; live TCP `SM_MAPDESCRIPTION` event dispatch is still pending.
- Original human basic-attack and heavy-hit frame bands with one-shot animation completion back to standing.
- Synthetic unit tests for protocol framing, registration buffers, resource parsing, WZL/WZX and WIL/WIX decoding, `sound.lst` parsing, terrain footstep mapping, scene transforms, map records, collision, movement, attack frame timing, and touch zones.

## Remaining validation and integration

- Compare decoder output and frame offsets with the actual 10th-anniversary `data` archives on the target Android device.
- Verify the exact original login/selection/creation artwork and hit areas against those assets.
- Wire the TCP session backend into the interactive UI when the real server endpoint/protocol configuration is supplied; the current UI uses the local mock backend.
- Compare WIL/WIX fallback output and palette/origin behavior against any older real resource archives if those sets are required.
- Add original-resource monster/NPC/item sprite mapping and interactive target/skill/inventory controls; current mock entities render as simple world markers and the local combat model is exposed through scene APIs.
- Connect real RunGate combat messages and asynchronous world-entity updates after the TCP session event pump and server endpoint/protocol configuration are available.
- Live TCP `SM_MAPDESCRIPTION` event dispatch, server-backed combat/skill/entity updates, and original-resource monster/NPC/item sprite mapping remain outstanding.

See [docs/canvas-contract.md](docs/canvas-contract.md) and [docs/resource-loading.md](docs/resource-loading.md).
