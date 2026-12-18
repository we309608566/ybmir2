# WZL / WZX resource decoding notes

This document records the current Kotlin decoder contract. It is explicit about assumptions that still require validation against the local 10th-anniversary resource set.

## WZX index

- 48-byte header: 40-byte title, 32-bit little-endian format/version word at offset 40, then 32-bit little-endian frame count at offset 44.
- Followed by count 32-bit little-endian WZL offsets.
- Offset zero denotes an empty frame.
- The next greater non-zero offset bounds a frame's payload region; this is also used to read raw, uncompressed frames safely.

## WZL frame record

Each indexed frame starts with a 16-byte record:

| Offset | Size | Field |
|---:|---:|---|
| 0 | 1 | Pixel-format code |
| 1 | 1 | Frame flag |
| 2 | 2 | Reserved |
| 4 | 2 | Width, little-endian |
| 6 | 2 | Height, little-endian |
| 8 | 2 | X draw offset, little-endian |
| 10 | 2 | Y draw offset, little-endian |
| 12 | 4 | Payload size, little-endian |

The current decoder recognizes these pixel-format codes:

| Code | Interpretation |
|---:|---|
| 4 | 8-bit palette index |
| 5 | 16-bit RGB565 |
| 6 | 24-bit BGR, or even-width RGB565 plus packed 4-bit alpha |
| 7 | 32-bit BGRA |

A non-zero payload size is treated as a zlib stream. A zero payload size means the frame pixels are stored raw and the next WZX offset bounds the available bytes.

## Pixel layout

- Rows are decoded bottom-up.
- Both tightly packed rows and four-byte-aligned row strides are accepted.
- 8-bit palette index zero is transparent.
- RGB565 expands 5/6/5 channel values to 8-bit channels.
- Format 6 supports BGR24 and the packed RGB565 + 4-bit alpha variant.
- Format 7 preserves the stored BGRA alpha channel.
- Frame X/Y draw offsets are retained and used by sprite placement.

## Validation status

Synthetic unit tests cover WZX offsets, WZL frame headers, pixel formats 4-7, zlib and raw payloads, row padding, palette transparency, and frame-boundary checks.

**Not yet verified:** rendering against the actual /sdcard/mir2/data files on the target Android device. The decoder should not be called fully asset-validated until those original resources have been loaded and visually checked.

## Reference used for format clues

A public WZL writer example shows the 16-byte frame record, format codes 5/6/7, zlib payloads, and the zero-size raw-payload path. Its author explicitly notes that its read implementation is incomplete, so it is treated as a format clue rather than a definitive specification:

- https://gist.github.com/gudqs7/6c0a585a740bd1ea30201e1d80db7397
