# Original MAP / TMapInfo layout

This layout is verified against the Delphi client definition in `MapUnit.pas` from the reference client.

## File header

The MAP header is exactly 52 bytes:

| Offset | Size | Field |
|---:|---:|---|
| 0 | 2 | Width, unsigned little-endian |
| 2 | 2 | Height, unsigned little-endian |
| 4 | 17 | Pascal short string title (`String[16]`, including length byte) |
| 21 | 8 | Delphi `TDateTime` |
| 29 | 23 | Reserved bytes |

The dimensions are therefore the first two little-endian words.

## Map cells

Cells are stored column-major: all Y cells for X=0, then all Y cells for X=1. A cell is a packed 12-byte `TMapInfo`, not a 10-byte record:

| Relative offset | Size | Field |
|---:|---:|---|
| 0 | 2 | `wBkImg` |
| 2 | 2 | `wMidImg` |
| 4 | 2 | `wFrImg` |
| 6 | 1 | `btDoorIndex` |
| 7 | 1 | `btDoorOffset` |
| 8 | 1 | `btAniFrame` |
| 9 | 1 | `btAniTick` |
| 10 | 1 | `btArea` |
| 11 | 1 | `btLight` |

The runtime stores these cells in row-major memory after decoding the source column-major stream.

## Rendering rules confirmed in the reference client

- Background tile IDs use `wBkImg & 0x7fff`, are one-based, and are drawn only on even X/Y anchors from the `Tiles` library.
- Middle tile IDs use `wMidImg`, are one-based, and use `SmTiles`.
- Foreground IDs use `wFrImg & 0x7fff`, are one-based, and select an object library using `btArea`.
- `btAniFrame` high bit selects the blended foreground path; its lower seven bits carry the animation frame count.
- `btAniTick` controls the animation frame interval.
- An open door is marked by the high bit of `btDoorOffset`; its lower seven bits offset the foreground frame when `btDoorIndex & 0x7f` is nonzero.

## Collision semantics

The 12-byte MAP cell does **not** contain a general-purpose walkability byte. The server must not interpret animation tick or area bytes as passability. The implemented collision layer currently blocks cells that contain a closed door (door-present high bit set and door-open high bit clear). Full terrain/object blocking requires the original server's movement/collision rules or its separate blocking data and remains a distinct follow-up task.
