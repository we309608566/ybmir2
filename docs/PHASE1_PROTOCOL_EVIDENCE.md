# Phase 1 protocol evidence audit

## Scope and authority

This note records only facts read from the Delphi source repository
`lzxsz/MIR2`, fixed commit
`98711dad31567d9a7e272956f6c5a2487000848`.

Client source: `GameOfMir/MirClient/ClMain.pas`,
`GameOfMir/MirClient/Grobal2.pas`.
Codec source: `GameOfMir/GameCenter/EDcode.pas`.

This is an evidence note, not an implementation. No message fields or server
behavior absent from these files are inferred.

## Wire framing and message codec

- `TDefaultMessage` is a Delphi record with fields, in order:
  `Recog: Integer`, `Ident: Word`, `Param: Word`, `Tag: Word`,
  `Series: Word`. Source: `MirClient/Grobal2.pas`, around lines 492-501.
- `EncodeMessage` copies the record bytes and encodes them through
  `Encode6BitBuf`; it is not a 2-byte-length + message-ID binary frame.
  Source: `GameCenter/EDcode.pas`, around lines 200-210.
- `EncodeString` uses the same 6-bit encoder on the string bytes;
  `DecodeString` reverses it. Source: `GameCenter/EDcode.pas`,
  around lines 222-242.
- The 6-bit encoder emits printable symbols by adding hexadecimal `0x3C`
  to each 6-bit value. Source: `GameCenter/EDcode.pas`, around lines 35-72.
- Client `SendSocket` wraps each payload as `#<sequence><payload>!`;
  sequence cycles from 1 through 9. Source: `MirClient/ClMain.pas`,
  lines 3373-3384.
- `CSocketRead` removes/answers the `*` keepalive marker and appends
  received data to `SocStr`. `Timer1Timer` accumulates it in
  `BufferStr` and extracts complete `#...!` frames with
  `ArrestStringEx`. Sources: `ClMain.pas`, lines 3353-3369 and 4050-4077.

## Verified client-originated login and character-selection messages

| Operation | Message ID | Payload construction |
|---|---:|---|
| Account/password login | `CM_IDPASSWORD = 2001` | `EncodeMessage(MakeDefaultMsg(...)) + EncodeString(uid + '/' + passwd)` |
| Select server | `CM_SELECTSERVER = 104` | `EncodeMessage(...) + EncodeString(serverName)` |
| Query characters | `CM_QUERYCHR = 100` | `EncodeMessage(...) + EncodeString(LoginId + '/' + IntToStr(Certification))` |
| Select character | `CM_SELCHR = 103` | `EncodeMessage(...) + EncodeString(LoginId + '/' + chrname)` |

Sources: `ClMain.pas`, lines 3395-3404, 3424-3430,
3448-3454, 3464-3473; constants in `MirClient/Grobal2.pas`,
around lines 100-110 and 150-165.

## Verified server-to-client response identifiers and client handling

- `SM_PASSOK_SELECTSERVER = 529`: client decodes the response body as a
  string; `Msg.Series` is used as the server count, capped at six. The body
  is parsed as repeated server-name/server-status slash-delimited pairs.
  Source: `ClMain.pas`, lines 5617-5664; constant in
  `Grobal2.pas`, around lines 252-263.
- `SM_SELECTSERVER_OK = 530`: client processes it as server-selection
  success and continues to the character-selection connection/scene.
  Source: `ClMain.pas`, lines 4317-4322 and 5560-5615.
- `SM_QUERYCHR = 520`: client decodes the body as a string containing two
  character slots, each parsed as five slash-delimited values:
  name, job, hair, level, sex. A leading `*` on the name marks selection.
  Source: `ClMain.pas`, lines 4323-4325 and 5682-5726.
- `SM_STARTPLAY = 525`: client decodes the body as `address/port`, closes
  the current socket, and reconnects to the run server. Source:
  `ClMain.pas`, lines 4362-4365 and 5729-5763.
- After the start-play handoff, the normal (non-one-click) client changes
  connection step to play and reconnects to the run server. The actual
  gameplay logon response is separately handled as `SM_LOGON = 50`.
  Source: `ClMain.pas`, lines 5729-5763 and 4437-4465.

## Phase 1 boundary clarification

The Delphi client source above does **not** define message names
`ENTER_GAME_REQ` or `ENTER_GAME_RSP`. It shows a multi-step login/server/
character-selection flow and a run-server handoff. Therefore those two names
must be treated as a project-specific Phase 1 abstraction until the matching
server-side mapping is proven. Do not encode guessed numeric IDs or body
layouts for them.

## Still required before implementation

1. Trace the server-side handlers for IDs 2001, 104, 100, and 103, plus
   response construction for 529, 530, 520, and 525, at the same fixed
   source revision.
2. Verify which part of the multi-gateway flow the project's Phase 1
   `ENTER_GAME_REQ/RSP` is intended to represent.
3. Only then define the Go gateway contract and Android/C++ client adapter.

## Additional gateway-side transport evidence

The pinned Delphi server source also confirms the gateway transport boundary:

- `SelGate/Main.pas` receives client frames from its connected clients, then
  forwards the payload to its upstream service as
  `%A<socketHandle>/<clientFrame>$`. Source: lines 290-326.
- Its upstream receive loop extracts `%...$` frames, reads the socket handle,
  and queues the enclosed client message for the matching session. Source:
  lines 472-525.
- `RunGate/Main.pas` independently parses client `#<sequence>...!` frames,
  validates/records the sequence, decodes the fixed-size
  `TDefaultMessage`, and forwards message bytes through its internal
  `GM_DATA` mechanism. Source: lines 363-429.
- `RunGate` reconstructs outbound client frames using
  `# + EncodeMessage(TDefaultMessage) + encoded body + !`. Source:
  lines 1230-1257.

These are gateway transport observations, not proof of account-authentication
or character-selection business logic. The exact login authentication handler
and SelGate's upstream database response construction remain unlocated in the
inspected files. No server-side response body layout is claimed here.
