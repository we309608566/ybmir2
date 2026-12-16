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

The current `Mir2MapFile` reader preserves all nine cell fields and exposes those movement predicates. It reads requested map blocks by columns rather than loading the full map file into memory.

## Layer conversion

`Mir2MapScene` turns the three cell image channels into render commands:

1. Back tile -> Ground pass.
2. Middle/small tile -> Decor pass.
3. Front object -> Object pass, sorted by world Y by `SceneRenderer`.

The scene uses the project's 48x32 map-cell spacing. Decoded WZL frame origin offsets are not recalculated by the scene; the Android draw surface applies the frame's original offsets.

## Asset routing is deliberately explicit

The reference client routes back tiles, middle tiles, and front objects through distinct image collections. Front objects are further selected by the cell's area/object group. Therefore the renderer does not guess a single WZL filename for all three fields. A target-client asset manifest must supply a `Mir2MapScene.FrameResolver` that maps each layer/cell to its correct library and frame. This resolver must be validated against the actual ten-anniversary `data` assets before the map is considered visually accepted.

## Current boundary

Implemented: MAP parsing, block reads, original movement-bit predicates, three-layer draw-command generation, Y-sorted front objects, and WZL origin-aware drawing.

Still required: identify and verify the exact ten-anniversary WZL libraries and object-group routing, compare rendered BiQi tiles against the original client, wire the map scene into the running game state, implement original player animation/movement timing and touch joystick, and connect the original login/character screens. A synthetic MAP/WZL test validates the adapter contract only; it is not a substitute for real-asset verification.
