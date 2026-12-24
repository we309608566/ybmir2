# World map base-layer renderer source audit

Implementation: `internal/client/world_renderer.go`

Authoritative reference:
- Repository: `lzxsz/MIR2`
- Commit: `98711dad31567d9a7e272956f6c5a2487000848`
- File: `GameOfMir/MirClient/PlayScn.pas`
- Methods: `TPlayScene.DrawTileMap` and the `m_MapSurface.Draw` crop in `TPlayScene.PlayScene`

Verified behavior copied into the renderer:
- Delphi logical map step is 48x32 pixels (`Grobal2.pas`: `UNITX=48`, `UNITY=32`).
- Ground/background pass draws only even/even map cells.
- Ground pass uses `nY=-UNITY*2`; middle pass uses `nY=-UNITY`.
- Both passes start at `nX=AAX+14-UNITX`, where `AAX=16`.
- The map surface is cropped at `(UNITX*3+ShiftX, UNITY*2+ShiftY)`.
- The ground pass is completed before the middle pass.

The renderer currently covers only these two base layers. It intentionally does not claim to implement foreground object animation/doors, painter sorting with actors, light/fog, effects, camera/player synchronization, or the complete in-game scene. Those require separate source-backed integration.
