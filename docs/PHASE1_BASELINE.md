# Phase 1 native login baseline

This branch is an independent Android + C++17 + Go gateway baseline. It does not merge the historical Flutter implementation.

## Added
- Android application module and JNI/CMake C++17 library.
- Strict packet framing codec and TCP worker.
- Android GBK conversion through Charset; each encoded credential is limited to 16 bytes.
- Strict INI parsing with independent frameRef, controlBaseAnchor, spriteOrigin, and hotRect fields. hitTest only reads hotRect after viewport inverse transform.
- Go test gateway with length-checked framing and GBK credential decoding.

## Blocked pending original source/assets
- WIL/WIX parser deliberately returns false with a diagnostic. No guessed header, index, palette, compression, or pixel layout is accepted.
- WMainImages rendering is not yet implemented; the Android view currently displays a diagnostic placeholder.
- The supplied /mir2 raw path is not yet connected. Android scoped-storage/SAF integration is required.
- The test gateway is bound to port 5000. The client currently uses 127.0.0.1, which only works when gateway and client share the same Android device/network namespace.

## Protocol status
The test gateway uses 2-byte little-endian length + 1-byte packet ID + body. This is the supplied test contract, not a verified claim about the original Delphi production protocol.
