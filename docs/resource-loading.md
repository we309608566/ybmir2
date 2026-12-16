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

Discovery is not decoding: a pair being present does not prove that its binary format, compression mode, frame metadata, or pixel format is supported.

## Decoder acceptance requirements

A decoder must be implemented against verified ten-anniversary client samples before it is used by the login UI. It must:

1. Validate header signatures/fields and file bounds before allocating.
2. Validate index count and every image offset against the companion file length.
3. Preserve frame width, height, x/y origin offsets, and any format-specific metadata.
4. Keep image data decoding separate from rendering and cache policy.
5. Reject malformed/truncated entries without crashing the render loop.
6. Have fixture tests for known frames, including pixel output and origin offsets.

Do not infer a WZL/WZX header solely from an unrelated WIL/WIX implementation. Public Mir2 codebases expose multiple header layouts and version variants; the actual target client's sample files remain the authority.

## Current implementation boundary

Implemented: fixed external directory resolution, canonical-path traversal protection, recursive pair discovery, legacy pair identification, and unit tests.

Not yet implemented: WZL/WZX frame decoder, WIL/WIX decoder fallback, image cache, Android all-files access flow, login resource manifest, and original login UI rendering.
