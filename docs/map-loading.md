# Delphi MAP loading and scene integration

## Verified MAP record layout

The client reference `lzxsz/MIR2` at commit `98711da`, file `GameOfMir/MirClient/MapUnit.pas`, declares:

- 52-byte packed map header.
- 12-byte cell record: three 16-bit image values followed by six one-byte fields.
- Cell file order is column-major: the byte offset for cell (x,y) is `52 + (x * mapHeight + y) * 12`.
- The high bit of back/front image values is a blocking flag; the lower 15 bits carry the image number.
- The middle image value is read separately as the small-tile layer.
- A door is marked by bit 7 of `doorIndex`; bit 7 of `doorOffset` indicates open state.
- Original movement checks both back and front blocking bits and rejects a closed door. Fly movement checks the front blocking bit and door state.
- `Grobal2.pas` defines `UNITX=48`, `UNITY=32`, and `LOGICALMAPUNIT=40`.

The current `Mir2MapFile` reader preserves all nine cell fields and exposes those movement predicates. It reads requested map blocks by columns rather than loading the full map file into memory.

## Original map image routing

The `pyq0109/mirgo` client reference documents the original library routing in `internal/mapformat/map.go` and `internal/engine/resourcemanager.go`:

- Back image -> `Tiles.wzl`.
- Middle/small image -> `SmTiles.wzl`.
- Front object -> `Objects.wzl` for area 0; `Objects{area+1}.wzl` for positive areas.

`Mir2OriginalMapFrameResolver` implements these routes. File-pair discovery is case-insensitive, so the library names are not dependent on case. Object areas outside the supported original library range fail explicitly rather than silently using the wrong file.

## Layer conversion

`Mir2MapScene` turns MAP cell channels into render commands:

1. Back tile -> Ground pass. Original base tiles are stored only at even X/even Y map coordinates and cover a 2x2 cell area.
2. Middle/small tile -> Decor pass.
3. Front object -> Object pass, bottom-aligned to the 48x32 cell baseline and sorted by world Y by `SceneRenderer`.

Front-object frame selection preserves the MAP animation count/tick rule and the open-door frame offset. WZL frame origin offsets are not recomputed by the scene; the Android draw surface applies the frame's original offsets after the scene's layer anchor is selected.

## Runtime and collision

`Mir2WorldMapRuntime` owns the external MAP file and bounded WZL asset store. It reads only the visible map-cell rectangle plus a one-cell margin based on the camera center, then converts that block to scene commands. `Mir2MapCollision` converts world pixels to 48x32 cell coordinates and applies the original walk/fly/door flag rules.

## Remaining validation boundary

Implemented: MAP parsing, column-block reads, world-pixel collision queries, original layer-to-library routing, 2x2 base tile placement, front-object Y sorting and bottom alignment, animation/door frame selection, WZL origin-aware drawing, visible-block runtime, bounded asset caches, and map selection from the server's SM_NEWMAP payload. The world scene now starts from SM_LOGON coordinates/direction; joystick movement sends CM_WALK/CM_RUN and applies SM_WALK/SM_RUN acknowledgements or SM_MOVEFAIL; walk/run animation uses the original six-frame one-shot ranges and the reference 600ms default action cadence.

Still required before visual/gameplay acceptance: validate the exact `Tiles.wzl`, `SmTiles.wzl`, `Objects*.wzl`, and human sprite frame indices against the user's actual ten-anniversary `data` directory; compare BiQi output and collision behavior against the original client; verify WZL origin/transparency behavior against real frames; implement the remaining account registration/change-password screens and their original binary account payloads; and complete on-device testing. Synthetic MAP/WZL fixtures validate adapter contracts only and are not a substitute for real-asset verification.
