# WZL / WZX resource layout

The primary local resource path is a same-name pair:

- `LibraryName.wzl`: image data records.
- `LibraryName.wzx`: frame index and byte offsets into the WZL file.

## WZX index

The current parser reads a 48-byte little-endian index header:

| Offset | Size | Meaning |
|---:|---:|---|
| 0 | 40 | Title bytes |
| 40 | 4 | Format/version word |
| 44 | 4 | Frame count |
| 48 | count × 4 | Nonnegative little-endian WZL offsets |

An offset of zero denotes an empty frame. Nonzero offsets are validated against the paired WZL file. The next greater nonzero offset bounds the current frame's payload region.

## WZL frame record

Each nonempty frame uses a 16-byte record at its WZX offset:

| Relative offset | Size | Meaning |
|---:|---:|---|
| 0 | 1 | Pixel-format code |
| 1 | 3 | Compression/format flags and reserved bytes |
| 4 | 2 | Width, little-endian |
| 6 | 2 | Height, little-endian |
| 8 | 2 | X drawing offset, little-endian |
| 10 | 2 | Y drawing offset, little-endian |
| 12 | 4 | Payload byte count |
| 16 | variable | Pixel payload |

Recognized modes are 4 (indexed 8-bit), 5 (RGB565), 6 (BGR24 or RGB565 with packed 4-bit alpha, selected by decoded payload size), and 7 (BGRA32). A nonzero payload size is treated as zlib-compressed data. A zero payload size means raw pixel bytes; it does not make a nonempty WZX frame blank. Only a zero WZX offset is an empty frame.

Rows are decoded bottom-up. Tightly packed and four-byte-aligned row layouts are accepted. Indexed color zero is transparent, and frame X/Y offsets are retained for sprite placement.

## Runtime behavior

- WZL/WZX pairs are discovered recursively under the local `data/` and `map/` folders.
- The companion index must be in the same directory and have the same base filename.
- Missing pairs, invalid offsets, malformed frame headers, out-of-range payloads, and decompression failures are logged.
- `.wix` files are diagnostic-only; the primary resource path requires `.wzx`.

The parser does not modify, repack, or copy the user's local resource files.

## Validation status

Synthetic tests cover WZX header ordering, offsets, WZL frame headers, pixel modes, zlib and raw payloads, row padding, palette transparency, and frame-boundary checks. Rendering against the actual `/sdcard/mir2/data` and `/sdcard/mir2/map` resources on the target Android device is still required before calling the assets fully validated.

For the implementation's current assumptions and known ambiguities, see [wzl-format.md](wzl-format.md).
