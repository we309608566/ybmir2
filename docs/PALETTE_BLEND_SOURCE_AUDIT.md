# Delphi indexed blend source audit

Implementation: `internal/gameassets/palette_anti.go` and `internal/client/indexed_effect.go`

Authoritative reference:
- Repository: `lzxsz/MIR2`
- Commit: `98711dad31567d9a7e272956f6c5a2487000848b`
- Files: `GameOfMir/MirClient/cliUtil.pas`, `GameOfMir/MirClient/Share.pas`, `GameOfMir/MirClient/ClMain.pas`

## Verified palette construction

- `ClMain.pas` assigns `DxDraw.DefColorTable := g_WMainImages.MainPalette`, then `DxDraw.ColorTable := DxDraw.DefColorTable`, updates the palette, and calls `BuildNearestIndex(DxDraw.ColorTable)`.
- `cliUtil.pas / BuildNearestIndex / BuildAnti` builds `Color256Anti[sourceIndex, destinationIndex]`.
- Each RGB channel is calculated as `Round(source + (255-source)/255 * destination)`, capped at 255.
- The nearest palette entry is selected by Manhattan RGB distance. The strict less-than comparison retains the first index on ties.
- Delphi `Round` uses ties-to-even rounding. Palette index zero in the source is skipped by `DrawBlendEx`.

## Verified DrawBlendEx behavior for the active SWH800 build

- `Share.pas` sets `SWH800 = 0`, `SWH = SWH800`, and `SCREENWIDTH = 800`; the alternative 1024 branch is not active.
- `DrawBlend` calls `DrawBlendEx` with source rectangle `(0, 0, ssuf.Width, ssuf.Height)`.
- Negative destination X/Y clips the source's left/top edge. Right-edge clipping truncates width to a multiple of four bytes.
- After clipping, `DrawBlendEx` rejects source widths greater than `SCREENWIDTH + 100` (900) in this build.
- The MMX loop computes `srcwidth` pixels, but the final `rep movsd` writes only `srcwidth div 4` complete 4-byte words per row. Therefore the effective write width is `floor(srcwidth/4)*4`; a 1–3 byte tail is not copied to the destination.
- The source byte value zero is transparent and leaves the destination byte unchanged.
- The original routine also contains a temporary area-based vertical clipping guard. The Go port preserves that branch rather than replacing it with generic rectangle clipping.

## Implementation boundary

The Go implementation is a CPU-side indexed scene mirror used to reproduce this palette operation without GPU readback. The SWH800-specific 900-pixel source-width limit must not be reused for a future SWH1024 build without checking that build's source constants and buffer bounds. This audit does not claim that all world effects, lighting, or the complete renderer are finished.
