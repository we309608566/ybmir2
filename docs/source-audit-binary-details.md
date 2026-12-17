# Source Audit Addendum — Binary and Packet Details

Reference snapshot: `lzxsz/MIR2` commit `98711dad31567d9a7e272956f6c5a2487000848b`, under `GameOfMir/MirClient`.

## Image library records

Verified in `wmUtil.pas` and `WIL.pas`:

- `TWMImageHeader` declares `Title: String[40]`, then `ImageCount`, `ColorCount`, `PaletteSize`, `VerFlag`.
- `TWMIndexHeader` declares `Title: String[40]`, then `IndexCount`, `VerFlag`.
- `TWMImageInfo` declares `nWidth: SmallInt`, `nHeight: SmallInt`, `px: SmallInt`, `py: SmallInt`, and a pointer field `bits`. The loader reads a version-dependent record byte count rather than trusting the pointer value as image payload.
- `LoadIndex` reads `IndexCount` 32-bit integer positions from the WIX file after its version-dependent header.
- `LoadPalette` reads 256 `TRgbQuad` entries after the version-dependent WIL image header.
- `WidthBytes(w)` is `(((w * 8) + 31) div 32) * 4`. The DirectDraw path reads row-padded indexed data and copies rows while honoring destination pitch.
- In the shown loader, image pixels are read directly from the file. No zlib/Inflater call is present in this path.

Important: Delphi record alignment and the version branch affect serialized byte counts. C# must use explicit, verified byte offsets and explicit endianness; it must not use default CLR struct layout as a substitute.

## Map records

Verified in `MapUnit.pas`:

- `TMapHeader` is declared as a packed record with width, height, a Delphi short string title, update date, and reserved bytes. The source comment identifies the header as 52 bytes.
- `TMapInfo` is a packed record with three 16-bit image fields plus six 8-bit metadata fields: total 12 bytes.
- The source loads map columns by seeking to `SizeOf(TMapHeader) + (SizeOf(TMapInfo) * Header.wHeight * X) + (SizeOf(TMapInfo) * Y)`.
- `PlayScn.pas` has an explicit `DrawTileMap` pass using `wBkImg` and `wMidImg` from separate image libraries.

The 10-byte cell layout in the implementation prompt is therefore not compatible with this source snapshot. It remains possible that the local client/asset set is a different revision; local evidence is required before freezing the C# parser.

## Network records

Verified in `Grobal2.pas` and `ClMain.pas`:

- `DEFBLOCKSIZE = 16`.
- `TDefaultMessage` declares `Recog: Integer`, then `Ident`, `Param`, `Tag`, `Series` as `Word` fields.
- Client sends are built with `MakeDefaultMsg` and `EncodeMessage`, then passed through `SendSocket`.
- `SendSocket` adds a sequence/check wrapper around the encoded message; the receive path accumulates stream data before decoding.
- `SendLogin` uses `CM_IDPASSWORD`; `SendSelectServer` uses `CM_SELECTSERVER`.

This is materially different from a simple 4-byte length+command big-endian frame. The v2 custom server may intentionally define a new protocol, but it must not be described as byte-compatible with this P0 client protocol unless the local executable confirms it.

## Local target confirmation

The user's local `mir2/` folder and local executable are still the required final authority for this target. This workspace currently contains no local game resource files, and no game assets have been downloaded. The next parser implementation must be gated on an inventory/header report from the target folder.
