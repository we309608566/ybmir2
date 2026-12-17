# Mir2 Android

Kotlin / Android native migration foundation. First-stage implementation is in progress.

## Locked baseline
- 48x32 map cells.
- 1024×600 logical design canvas with centered letterboxing.
- OpenGL ES 2.0.
- Same-process server and client, separate threads, loopback TCP only.
- Resource format: paired official `*.WIL` + `*.WIX` only; Crystal `.Lib` and PNG fallback providers are disabled. External `/storage/emulated/0/mir2` access is the next integration task.

## Current implementation boundary
WIL/WIX header/index and image decoding, frame packet framing, loopback handshake, A* grid pathfinding and core scene types are present. Full map record decoding, full Crystal packet payload coverage, sprite rendering, original UI layouts, character creation/deletion, movement packet authority, and in-game map startup are not yet complete. The project must not be described as first-stage complete until these are implemented and the acceptance checks pass.

Test credentials for the current local handshake: `demo / demo`.


## Rendering pipeline

The GLES2 renderer now allocates fixed 1024×600 logical FBOs for floor (L1), scene/UI (L2), and lighting (L3), then composites them into a centered letterboxed viewport. Scene update and draw callbacks execute on the GL thread. EGL context recreation resets stale program/FBO handles before rebuilding GPU resources.

The current map floor/object/light passes and original login/character artwork are still being implemented; a successful debug build is not an in-game acceptance result.
