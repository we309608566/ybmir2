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

An offset of zero denotes an empty frame. Every nonzero offset is checked against the paired WZL file before the frame is exposed.

## WZL frame record

Each nonempty frame uses a 16-byte record at its WZX offset:

| Relative offset | Size | Meaning |
|---:|---:|---|
| 0 | 1 | Pixel mode flag; value 5 selects 16-bit RGB565, otherwise indexed 8-bit |
| 1 | 3 | Reserved bytes |
| 4 | 2 | Width, signed little-endian |
| 6 | 2 | Height, signed little-endian |
| 8 | 2 | X drawing offset |
| 10 | 2 | Y drawing offset |
| 12 | 4 | Compressed payload byte count |
| 16 | variable | Zlib-compressed pixel bytes |

The decoder validates dimensions, payload bounds, decompressed size, and row stride. Rows are stored bottom-up and each source row is padded to a 4-byte boundary. Indexed frames use the 256-entry WZL palette; 16-bit frames use RGB565 conversion. X/Y frame offsets are retained and applied by the map renderer.

## Runtime behavior

- WZL and WZX files are discovered recursively under the local `data/` and `map/` folders.
- The companion index must be in the same directory and have the same base filename.
- Missing pairs, invalid offsets, malformed frame headers, and decompression failures are logged; no synthetic 1×1 image is substituted.
- `.wix` files are identified for diagnostics only; the primary WZL path requires `.wzx`.

The parser does not modify, repack, or copy the user's local resource files.
