# Source Audit — v2 Implementation Baseline

Date: 2026-12-17

This document records facts verified from the public Delphi source snapshot:
- Repository: https://github.com/lzxsz/MIR2
- Commit: 98711dad31567d9a7e272956f6c5a2487000848b
- Client source directory: `GameOfMir/MirClient`

This is a source-code audit only. It does **not** establish that the user's local `mir2/` directory or local executable is the same asset/client revision. No game assets are downloaded or copied into this repository.

## Verified source facts

| Area | Verified in source | Implementation consequence |
|---|---|---|
| Map header | `MapUnit.pas`: packed `TMapHeader`; the declared fields total 52 bytes (including Delphi `String[16]` length byte). | Do not substitute a guessed map header. Validate against the local map files before accepting them. |
| Map cell | `MapUnit.pas`: `TMapInfo` contains `wBkImg`, `wMidImg`, `wFrImg` (three 16-bit fields), followed by `btDoorIndex`, `btDoorOffset`, `btAniFrame`, `btAniTick`, `btArea`, `btLight` (six bytes). Packed size is 12 bytes. | The prompt's proposed 10-byte `SmTile` record does not match this P0 snapshot. Do not implement either layout as universal until the local files/executable settle the target revision. |
| Map storage | `MapUnit.pas`: map data is read by column using `sizeof(TMapInfo) * Header.wHeight`; the local in-memory map window is updated around the current map position. | Preserve original indexing and map-window update behavior; do not assume row-major ordering. |
| Scene map rendering | `PlayScn.pas`: `TPlayScene.DrawTileMap` reads `wBkImg` and `wMidImg` and draws them from separate image libraries. | The original scene includes map-cell image drawing. Do not remove this behavior under a broad interpretation of “not a tilemap engine”; this is not permission to replace the original renderer with a third-party tilemap framework. |
| WIL/WIX image library | `WIL.pas`: `TWMImages.Initialize` opens the configured image file and derives a same-name `.WIX`; `LoadIndex` reads `IndexCount` 32-bit offsets. | Index parsing must follow the target file header/version branch and the actual index offsets. |
| Palette and pixels | `WIL.pas`: `LoadPalette` reads 256 `TRgbQuad` entries after the image header; `LoadDxImage` reads image metadata and raw 8-bit pixel rows, applying row pitch handling and transparent color 0. | This source path shows raw indexed pixels and palette expansion, not an `Inflater` step. Confirm local asset revision before deciding whether another format branch exists. |
| Login/character scenes | `IntroScn.pas`: explicit scene states include login, select-country, select-character, create-character, loading, login-notice, and play-game. Character selection/start/create actions are separate methods. | Preserve scene transitions and action semantics rather than collapsing the entire pre-game flow into one screen. |
| Login/server selection | `ClMain.pas`: `SendLogin` sends `CM_IDPASSWORD`; `SendSelectServer` sends `CM_SELECTSERVER`; server selection and character receive are handled in separate response paths. | The actual P0 client flow is multi-stage; exact payloads must be read from the corresponding encoder/decoder and server handlers. |
| Network framing | `ClMain.pas`: `SendSocket` wraps encoded message data with sequence/check characters; `DecodeMessagePacket` reads a fixed-size `DEFBLOCKSIZE` message header plus body. | The prompt's 4-byte big-endian header is not established by this P0 source snapshot. Do not label it original-compatible without local executable/source confirmation. |
| UI controls | `DWinCtl.pas` defines a control tree with parent/child controls and mouse event callbacks; `FState.pas` declares the login, server, character, inventory and skill controls. | Hot-zone geometry and dispatch order must be traced through the concrete control methods and DFM layout, not inferred from image IDs. |

## Local evidence required before finalizing binary formats

The v2 specification explicitly makes the local `mir2/` assets and executable authoritative for details not conclusively settled by source. Those local files are not present in this repository or available in the current build workspace. The following therefore remain unverified:

- Actual presence and revision of `Mir.dat`, `Mir2.dat`, `*.wil`, `*.wix`, `*.map`, `MapInfo.txt`, `*.Lib`, and palette files.
- Whether the local image library uses a 40-byte Title header, a WIL/WIX header, or multiple formats.
- Whether local frames contain compressed payloads, raw indexed pixels, or multiple image types.
- Actual local map-cell record size, field semantics, and map draw order.
- Actual local client packet framing, command IDs, byte order, and login-to-game transitions.
- The local UI DFM/control geometry and any version-specific hit-test rules.

No fallback decoder, packet header, scene order, or hot-zone rule should be marked complete until it is supported by the local target evidence or explicitly treated as a separate custom-server protocol.

## Next implementation gate

1. Obtain the local target asset inventory and relevant file headers from the user's `mir2/` directory (without downloading assets).
2. Finish source tracing for `TWMImages`, `TDControl`, login/server/character transitions, and the client/server message definitions.
3. Freeze the target binary layouts and protocol contract.
4. Only then implement the C# 10/.NET 8 solution and run the Windows x64 self-contained publish.

