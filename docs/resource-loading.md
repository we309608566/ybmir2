# External resource loading contract

## Storage contract

The client reads original assets from:

- `/storage/emulated/0/mir2/data`
- `/storage/emulated/0/mir2/map`
- `/storage/emulated/0/mir2/wav`

The application requests the Android storage access required to read this fixed external directory. Original archives are not copied into the APK, and missing game artwork is not silently replaced with generated placeholders.

## Image/index discovery

`Mir2ResourceCatalog` recursively inventories paired files under `data`:

- Primary candidate pair: `.wzl` + `.wzx`
- Compatibility candidate pair: `.wil` + `.wix`

Matching is case-insensitive. Missing indexes and orphan indexes are reported separately. Empty index files are not considered usable pairs. Symbolic links resolving outside the data directory are ignored.

## Implemented WZL/WZX profile

`WzlWzxLibrary` currently supports the observed Shanda-style profile:

- WZL header: minimum 64 bytes; frame data begins no earlier than byte 64. Header metadata at byte offset 44 is not used as a mandatory frame-count gate because this field is not yet confirmed across the target client's archive variants.
- WZX index: current supported profile is a 44-byte title area, little-endian 32-bit count at offset 44, then one little-endian 32-bit WZL offset per frame from offset 48. The validated WZX table is authoritative for frame count; each offset and decoded frame payload is still checked against WZL file bounds.
- Frame header: 16 bytes: bit depth, compression flag, reserved bytes, width, height, signed X/Y origin offsets, and payload size.
- Pixel depths implemented: 5 (RGB565), 6 (BGR888), and 7 (BGRA8888).
- Compression flag 1 uses zlib; flag 0 reads raw pixel bytes.
- Scanlines are converted from bottom-up file order into top-down frame pixels.
- Frame origin offsets are preserved and exposed to the renderer.

The reader validates counts, dimensions, payload sizes, offsets, decompressed lengths, and file bounds before returning pixel data. Empty frames use a zero index offset. Unsupported depths or malformed frames fail explicitly.

Format research references:
- [WZL/WZX Java format example](https://gist.github.com/gudqs7/6c0a585a740bd1ea30201e1d80db7397) shows the 44-byte WZX header area, count followed by offsets, 64-byte WZL header, 16-byte frame header, origin fields, pixel-depth variants, and zlib payloads. Its own read path is marked incomplete, so it is used as a format clue and not treated as a complete decoder specification.
- [WIX legacy parser](https://github.com/XadillaX/wix-parser) independently documents the 44-byte title area, 32-bit count, and 32-bit image-offset array for the legacy index layout.

## Legacy WIL/WIX

`WilWixLibrary` implements the legacy image/index pair and is used automatically when a requested `.wzl` library has no matching WZL/WZX pair but a same-name WIL/WIX pair is present.

Implemented layouts and decoding behavior:

- Standard title-header WIL/WIX files and the `#ILIB` / `#INDX` header variants.
- Both legacy bit-version layouts, including the optional four-byte per-frame flags area.
- WIX little-endian 32-bit frame offsets, count matching, sparse zero-offset frames, and bounds validation.
- Eight-bit indexed frames using the 256-entry BGR palette (palette index zero is transparent).
- Sixteen-bit RGB565 frames when the WIL color-count metadata exceeds 256; zero-valued pixels are transparent.
- DWORD-aligned scanlines, bottom-up source row order, and signed frame hot-origin offsets.
- Dimension, pixel-count, offset, next-frame boundary, and truncated-payload checks before allocating or decoding frame pixels.

The shared asset store caches either format through the same immutable ARGB frame contract and applies the same bounded library/frame LRU policies. A WZL/WZX pair remains preferred whenever it exists; the WIL/WIX pair is a compatibility fallback, not a replacement for the 10th-anniversary profile.

## Renderer integration

Ground drops use the original `DnItems` library, indexed directly by the server-provided `Looks` value (`DnItems.wzl` with WIL/WIX fallback through the shared resource store). NPC body frames use `Npc.wzl` and the source-derived `GetNpcOffset` appearance table; appearances 42–47 use the MA46 20-frame non-directional stand band at 100 ms per frame. Both paths retain diagnostic markers when the supplied index or corresponding resource is unavailable.

`SceneRenderer.DrawSurface.drawFrame` accepts decoded frames from either image format without exposing Android Canvas to game commands. The Android adapter converts immutable ARGB pixels into cached bitmaps and draws at `anchor + (offsetX, offsetY)`. The asset store has bounded LRUs for open WZL/WZX or WIL/WIX libraries and decoded frames; the Android bitmap cache is separately bounded by bytes.

## Decoder acceptance requirements

The implementation has synthetic-fixture unit tests, but compatibility with the user's actual ten-anniversary archives is not yet established. Target-asset acceptance must include:

1. Header and index count matching for actual ChrSel/Prguse files.
2. Pixel output comparisons for representative pixel depths actually present in the target assets.
3. Correct origin offsets for known UI frames and character sprites.
4. Correct transparency and compression behavior for every pixel depth used by those assets.
5. Regression tests for malformed/truncated files and cache lifetime.

Do not infer unsupported format variants from an unrelated implementation. The target client's own sample files remain the authority.

## Current implementation boundary

Implemented: fixed external directory resolution, Android storage permission flow, canonical-path traversal protection, recursive WZL/WZX and WIL/WIX pair discovery, bounded WZL/WZX frame decoding for the listed profile, legacy WIL/WIX frame decoding, decoded-frame and Android bitmap caches, login/server/character UI scene rendering, source-derived monster/NPC frame lookup, ground-item look-index rendering, and synthetic-fixture unit tests.

Not yet implemented or validated: verification against the actual ten-anniversary asset files, comparison of legacy WIL/WIX fallback output against older real archives, exact on-device visual comparison of original login screens, and real-server TCP integration into the interactive UI. The current interactive flow uses the in-process mock protocol backend.

## Remote login-gate module (not enabled in the current UI)

The TCP session backend and validated `server.cfg` parser are implemented as injectable modules, but the current Canvas UI performs session operations synchronously on the main thread. The Activity therefore remains on the in-process local mock backend until those operations are moved to a worker thread. The current app does not activate a remote connection from `server.cfg`.

The prepared UTF-8 configuration format is:

```ini
host=login.example.com
port=7000
server_name=一区
connect_timeout_ms=5000
response_timeout_ms=10000
```

When remote login is enabled after the UI is made asynchronous, this file will be placed directly in `/storage/emulated/0/mir2`, next to `data`, `map`, and `wav`. Only `host`, `port`, `server_name`, `connect_timeout_ms`, and `response_timeout_ms` are accepted. The first three are required; timeout values are optional and bounded. Lines beginning with `#` or `;` are comments. Do not put account passwords or other secrets in this file.
