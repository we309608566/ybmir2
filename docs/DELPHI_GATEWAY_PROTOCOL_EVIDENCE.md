# Delphi login and character gateway protocol evidence

Source of truth: `lzxsz/MIR2`, commit `98711dad31567d9a7e272956f6c5a2487000848`.

This document records only behavior verified in the pinned Delphi source. It does not claim that the Flutter app has completed the network integration.

## Transport framing

- `GameOfMir/MirClient/ClMain.pas` lines 3353-3384: received TCP bytes are accumulated across callbacks; a received `*` is echoed; the client buffers until a complete `#...!` packet exists; outgoing packets are wrapped as `#<sequence><payload>!`, with the one-digit sequence cycling from 1 through 9.
- `GameOfMir/Common/Grobal2.pas` line 58: `DEFBLOCKSIZE = 16`.
- `GameOfMir/MirClient/ClMain.pas` lines 4179-4242: the first 16 encoded characters are the default-message header; the remaining characters are the encoded body.
- `GameOfMir/Common/Grobal2.pas` lines 497-505: `TDefaultMessage` fields are `Recog: Integer`, then `Ident`, `Param`, `Tag`, `Series` as Word. The record is 12 bytes in this Win32 Delphi build; the encoded header is 16 six-bit characters.
- `GameOfMir/MirClient/EDcode.pas` lines 8-12: `ENDECODEMODE = OLDMODE`. Lines 91-141 and 153-197 define the active six-bit bit-packing transform. Each output character is a six-bit value offset by `$3C`. The NEWMODE lookup-mask transforms are not active in this build.
- `EDcode.pas` lines 291-326: header and string bodies are encoded separately and concatenated. `EncodeBuffer` lines 329-338 handles fixed binary buffers.

## Verified request identifiers and bodies

Identifiers are declared in `GameOfMir/Common/Grobal2.pas` lines 114-118 and 171-174.

| Request | ID | Body construction in `ClMain.pas` |
|---|---:|---|
| Query characters | 100 | `account/certification` |
| Create character | 101 | `account/name/hair/job/sex` |
| Delete character | 102 | `characterName` |
| Select character | 103 | `account/characterName` |
| Select server | 104 | `serverName` |
| Login | 2001 | `account/password` |
| Register account | 2002 | Binary `TUserEntry + TUserEntryAdd` |
| Change password | 2003 | `account<TAB>oldPassword<TAB>newPassword` |
| Update account | 2004 | Binary `TUserEntry + TUserEntryAdd` |

Evidence: `GameOfMir/MirClient/ClMain.pas` lines 3395-3475. Registration and account update are fixed binary records declared in `Grobal2.pas` lines 592-610. Their Delphi short-string fields require the original Windows ANSI code page and exact record packing; the Flutter codec therefore accepts raw record bytes and does not fabricate a UTF-8 substitute.

The pinned field declarations sum to `TUserEntry=148` bytes and `TUserEntryAdd=143` bytes (291 bytes combined). `IntroScn.pas` lines 1050-1099 validates birthday as `year/month/day` with year >1890 and <=2101, month 1-12 and day 1-31. The non-English branch also validates SSNo as six digits, a hyphen, and seven digits, checking month/day and the first digit of the second segment as sex (lines 634-660). `NewAccountOk` lines 1103-1138 fills the fixed records and sends them. The Flutter record builder mirrors these byte widths and checks; it requires an SSNo value for the Chinese registration path.

## Verified response identifiers and transition data

Response IDs are declared in `Grobal2.pas` lines 250-270.

- `SM_ID_NOTFOUND=502`, `SM_PASSWD_FAIL=503`, `SM_NEWID_SUCCESS=504`, `SM_NEWID_FAIL=505`.
- `SM_CHGPASSWD_SUCCESS=506`, `SM_CHGPASSWD_FAIL=507`.
- `SM_QUERYCHR=520`, `SM_NEWCHR_SUCCESS=521`, `SM_NEWCHR_FAIL=522`, `SM_DELCHR_SUCCESS=523`, `SM_DELCHR_FAIL=524`.
- `SM_STARTPLAY=525`, `SM_STARTFAIL=526`, `SM_QUERYCHR_FAIL=527`, `SM_OUTOFCONNECTION=528`, `SM_PASSOK_SELECTSERVER=529`, `SM_SELECTSERVER_OK=530`.

Evidence in `ClMain.pas` lines 4245-4380 and 5581-5755:

1. `SM_PASSOK_SELECTSERVER`: the header's `Series` indicates the number of server entries (capped at six); the decoded body contains server-name/status pairs separated by `/`.
2. `SM_SELECTSERVER_OK`: body contains `runAddress/runPort/certification`; the client closes the current socket and reconnects to the returned character-selection endpoint.
3. After connecting to the character-selection endpoint, the login scene's stone-door transition begins; the character query follows the source's wait/connection sequence.
4. `SM_QUERYCHR`: body contains two character slots, each represented by `name/job/hair/level/sex` fields separated by `/`; a leading `*` marks the selected character.
5. Character creation/deletion success triggers another character query.
6. `SM_STARTPLAY`: body contains the run-gateway address and port. The client reconnects to that endpoint and sends the run-login string `**account/character/certification/clientVersion/runLoginCode`.

## Initial login endpoint

`ClMain.pas` lines 976-1002 reads the initial login host and port from `Lmir.ini` section `[Setup]`, keys `ServerAddr` and `ServerPort`. Command-line parameters can override the endpoint (lines 1188-1223). The current ybmir2 app maps these source keys into `mir2.ini [Setup].ServerAddr` and `ServerPort`; the display/game-server list in `servers.ini` is not treated as the initial LoginGate. The Flutter bootstrap now reads this endpoint explicitly and refuses to pretend a connection exists when the keys are absent. The pinned source constants are `CLIENT_VERSION_NUMBER=120040918` and `RUNLOGINCODE=9`; these are passed into the run-login payload.

The corresponding ybmir2 configuration entries are:

```ini
[Setup]
ServerAddr = 127.0.0.1
ServerPort = 7000

[Encoding]
WindowsAnsiCodePage = GBK
```

Replace the sample host/port with the actual LoginGate endpoint. The Android host also exposes a configurable Windows ANSI encoder/decoder. The app setting is `[Encoding].WindowsAnsiCodePage` (default `GBK`, overrideable as `GB18030` or another Android-supported charset). Raw response name bytes are retained until decoded with this configured code page; registration and character names are encoded through the same adapter. This is a deployment locale setting, not a claim that every Windows installation uses GBK.

## Current Flutter implementation boundary

- `delphi_legacy_protocol.dart` implements the 12-byte message structure, active OLDMODE six-bit transform, source-compatible packet wrapper, and ASCII request-body builders.
- `delphi_gateway_session.dart` binds those packets to the raw TCP socket and dispatches decoded response packets.
- The Windows ANSI conversion for non-ASCII server/character/account text, fixed short-string record construction for register/update, endpoint config mapping, server-response business routing, reconnect sequencing, and UI/coordinator integration remain outstanding.
- No live Delphi server interoperability test has been run. No APK was built or device-tested.
