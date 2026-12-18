# WZL / WZX resource layout

The primary local resource path is a same-name pair:

- `LibraryName.wzl`: image data records.
- `LibraryName.wzx`: frame index and byte offsets into the WZL file.

## WZX index

The current parser reads a 48-byte little-endian index header:

| Offset | Size | Meaning |
|---:|---:|---|
| 0 | 40 | Title bytes |
| 40 | 4 | Frame count |
| 44 | 4 | Version flag |
| 48 | count × 4 | Signed little-endian frame offsets |

An offset of zero denotes an empty frame. Nonzero offsets are validated against the paired WZL file. The next greater nonzero offset bounds the current frame's payload region.

## WZL frame record

Each nonempty frame uses a 16-byte record at its WZX offset:

| Relative offset | Size | Meaning |
|---:|---:|---|
| 0 | 1 | Pixel-format code |
| 1 | 3 | Reserved/format flags not yet fully identified |
| 4 | 2 | Width, little-endian |
| 6 | 2 | Height, little-endian |
| 8 | 2 | X drawing offset, little-endian |
| 10 | 2 | Y drawing offset, little-endian |
| 12 | 4 | Payload byte count |
| 16 | variable | Pixel payload |

Recognized pixel-format codes are 4 (indexed 8-bit), 5 (RGB565), 6 (BGR24 or RGB565 with packed 4-bit alpha, distinguished by decoded payload size), and 7 (BGRA32). A nonzero payload byte count is treated as zlib-compressed data. A zero byte count means raw pixel bytes; the next WZX offset bounds the available data.

Rows are decoded bottom-up. Tightly packed and four-byte-aligned row layouts are accepted. Indexed color zero is transparent, and frame X/Y offsets are retained for sprite placement.

## Runtime behavior

- WZL/WZX pairs are discovered recursively under the local `data/` and `map/` folders.
- The companion index must be in the same directory and have the same base filename.
- Missing pairs, invalid offsets, malformed frame headers, out-of-range payloads, and decompression failures are logged.
- `.wix` files are diagnostic-only; the primary resource path requires `.wzx`.

The parser does not modify, repack, or copy the user's local resource files.

## Validation status

Synthetic tests cover the supported frame modes and payload layouts. Rendering against the actual `/sdcard/mir2/data` and `/sdcard/mir2/map` resources on the target Android device is still required before calling the assets fully validated.

For the implementation's current assumptions and known ambiguities, see [wzl-format.md](wzl-format.md).
