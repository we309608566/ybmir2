# External resource loading contract

## Storage contract

The client reads original assets from:

- `/storage/emulated/0/mir2/data`
- `/storage/emulated/0/mir2/map`
- `/storage/emulated/0/mir2/wav`

The application must not copy these files into the APK or silently synthesize replacement images.

## Image/index discovery

`Mir2ResourceCatalog` recursively inventories paired files under `data`:

- Primary candidate pair: `.wzl` + `.wzx`
- Compatibility candidate pair: `.wil` + `.wix`

Matching is case-insensitive. Missing indexes and orphan indexes are reported separately. Empty index files are not considered usable pairs. Symbolic links resolving outside the data directory are ignored.

## Implemented WZL/WZX profile

`WzlWzxLibrary` currently supports the observed Shanda-style profile:

- WZL header: 64 bytes; image count at byte offset 44; frame data begins no earlier than byte 64.
- WZX index: 44-byte title area, little-endian 32-bit count at offset 44, then one little-endian 32-bit WZL offset per frame from offset 48.
- Frame header: 16 bytes: bit depth, compression flag, reserved bytes, width, height, signed X/Y origin offsets, and payload size.
- Pixel depths implemented: 5 (RGB565), 6 (BGR888), and 7 (BGRA8888).
- Compression flag 1 uses zlib; flag 0 reads raw pixel bytes.
- Scanlines are converted from bottom-up file order into top-down frame pixels.
- Frame origin offsets are preserved and exposed to the renderer.

The reader validates counts, dimensions, payload sizes, offsets, decompressed lengths, and file bounds before returning pixel data. Empty frames use a zero index offset. Unsupported depths or malformed frames fail explicitly.

The format layout is corroborated by the public WZL/WZX writer example linked in the source research. That example's read path is explicitly incomplete, so the implementation is treated as a supported profile, not proof that every ten-anniversary asset variant is covered.

## Legacy WIL/WIX

`WilWixIndexReader` supports the 44-byte-title WIX index layout and validates each nonzero image offset against the companion WIL file length. Full legacy WIL frame decoding is not yet implemented.

## Decoder acceptance requirements

Before the login UI is connected, the parser still needs fixture validation against actual files from the target ten-anniversary `data` directory. Acceptance must include:

1. Header and index count matching for actual ChrSel/Prguse files.
2. Pixel output comparisons for representative 8/16/24/32-bit frames actually present in the target assets.
3. Correct origin offsets for known UI frames and character sprites.
4. Correct transparency, palette and compression behavior for every pixel depth used by those assets.
5. Regression tests for malformed/truncated files and cache lifetime.

Do not infer unsupported format variants from an unrelated WIL/WIX implementation. The target client's own sample files remain the authority.

## Current implementation boundary

Implemented: fixed external directory resolution, canonical-path traversal protection, recursive WZL/WZX and WIL/WIX pair discovery, bounded WZL/WZX frame decoding for the listed profile, WIL/WIX index parsing, and unit tests using synthetic fixtures.

Not yet implemented: verification against the user's actual ten-anniversary asset files, full WIL/WIX frame decoding, Android all-files access flow, image cache, login resource manifest, and original login UI rendering.
