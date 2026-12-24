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


## Server-side login and gateway handoff evidence (pinned Delphi revision)

The following server behavior was subsequently verified from the same fixed
Delphi commit:

- `GameOfMir/LoginSrv/LMain.pas`, `ProcessUserMsg` dispatches
  `CM_IDPASSWORD` to `AccountLogin` and `CM_SELECTSERVER` to
  `AccountSelectServer`. Login is accepted only while the session account is
  empty.
- `AccountLogin` decodes the body string and splits account/password on
  `/`. On success it sets the account and session ID, then sends
  `SM_PASSOK_SELECTSERVER` with the server-list string. On failure it sends
  `SM_PASSWD_FAIL`. The implementation also checks password, login lockout,
  duplicate login, and creates/updates the login session.
- `AccountSelectServer` decodes the selected server name, verifies the
  account/session, resolves an enabled SelGate route, updates the session,
  sends the internal `SS_OPENSESSION` message, and returns
  `SM_SELECTSERVER_OK` with encoded `gateIP/gatePort/sessionID`.
- `GameOfMir/Client/ClMain.pas`, `ClientGetPasswdSuccess`, decodes that
  response string and reconnects the client socket to the returned gate IP
  and port. It stores the returned session ID as `Certification`.
- `GameOfMir/Client/ClMain.pas`, `SendQueryChr` sends message 100 with
  `LoginId/Certification`; `SendSelChr` sends message 103 with
  `LoginId/characterName`.
- `GameOfMir/Client/ClMain.pas`, `ClientGetStartPlay`, decodes the
  `SM_STARTPLAY` body as `runServerAddress/runServerPort` and reconnects
  the socket to the run server.
- After the run-server connection, `SendRunLogin` sends an encoded string
  beginning `**`, followed by slash-separated account, character name,
  certification/session ID, client version, and run-login code.
- `GameOfMir/M2Server/RunSock.pas`, `DoClientCertification`, decodes that
  `**` string and validates the account, character name, session ID
  (minimum 2), client version, and trailing flag field. It then calls
  `FrmIDSoc.GetAdmission(account, clientIP, sessionID, ...)`. Only when an
  admission/session record is returned and payment is valid does it mark the
  gate user certified and enqueue the user for loading through
  `FrontEngine.AddToLoadRcdList`. Invalid certification or admission closes
  the user connection.

### Phase 1 interpretation constraint

This proves that the original client uses at least three distinct connection
contexts: login service, selected-character gateway, and run/game gateway.
It also proves that the game-gateway certification string is separate from
the earlier account login packet and from the character-selection message.

The current evidence does **not** yet establish the complete server-side
handler and response body for message 103 (`CM_SELCHR`) or the exact
server-side construction and delivery of message 525 (`SM_STARTPLAY`).
Those handlers must be located before implementing a compatible end-to-end
character-selection/start-play flow. Do not map the project-specific
`ENTER_GAME_REQ/RSP` names to any Delphi message ID until that mapping is
explicitly specified and verified.


## RunGate-to-game-server certification dispatch (additional server trace)

At the pinned Delphi revision, `GameOfMir/M2Server/RunSock.pas`,
`TRunSocket.ExecGateMsg`, handles the internal `GM_DATA` message. It
locates the client session and branches on whether the gate user already has
a `PlayObject`:

- When a `PlayObject` exists, the received fixed-size
  `TDefaultMessage` (and any trailing body) is dispatched to
  `UserEngine.ProcessUserMessage`.
- Before a `PlayObject` exists, the received payload is passed to
  `DoClientCertification` as a string instead of being treated as an
  ordinary gameplay message.
- `DoClientCertification` decodes the string, requires the `**` prefix,
  extracts account, character name, session ID, client version, and trailing
  flag, validates the admission through `FrmIDSoc.GetAdmission`, and queues
  the character load through `FrontEngine.AddToLoadRcdList`.
- `GameOfMir/M2Server/FrnEngn.pas`, `TFrontEngine.LoadHumFromDB`, then
  performs the asynchronous character-record load and checks the global
  session/admission state before proceeding.

This confirms the RunGate pre-authentication dispatch boundary and that the
run-login certification string is not a `TDefaultMessage` gameplay packet.

## Remaining server-side evidence gap

The inspected pinned files do not yet identify the exact server-side
implementation that receives client message 103 (`CM_SELCHR`) and emits
message 525 (`SM_STARTPLAY`). The login service source contains account
login and server-selection handlers, while the run server source contains
post-handoff certification and character loading. The intervening
character-selection/start-play handler must still be located in the
corresponding gateway/service source or verified against the exact server
revision before implementing that transition. No response body or handler
for message 103/525 is inferred here.


## Character-selection message ownership check (pinned Delphi source)

The client implementation in `GameOfMir/Client/ClMain.pas` sends
`CM_SELCHR` with an encoded body of `LoginId/characterName`. The same
client handles `SM_STARTPLAY` by decoding the body as
`runServerAddress/runServerPort`, closing the current connection, and
connecting to that RunGate endpoint.

The inspected `GameOfMir/LoginSrv/LMain.pas` path is a gateway/account
service, not the character-selection implementation:

- `DecodeGateData` receives SelGate's `%A<socketIndex>/<payload>$`
  forwarding records and appends the payload to the corresponding user
  receive buffer.
- `DecodeUserData` extracts the client's `#...!` frame and calls
  `ProcessUserMsg`.
- The complete `ProcessUserMsg` dispatch in this pinned file handles
  `CM_SELECTSERVER`, `CM_PROTOCOL`, `CM_IDPASSWORD`,
  `CM_ADDNEWUSER`, `CM_CHANGEPASSWORD`, `CM_UPDATEUSER`, and
  `CM_GETBACKPASSWORD`. It has no `CM_SELCHR` branch.

The inspected `GameOfMir/M2Server/UsrEngn.pas` dispatch is only reached by
RunGate after a certified `PlayObject` exists; it handles gameplay messages,
not the pre-game character-selection request. The pinned RunGate source
routes pre-`PlayObject` payloads to `DoClientCertification`, which expects
the separate `**account/character/session/version/flag` certification
string. This does not explain the client's preceding `CM_SELCHR` /
`SM_STARTPLAY` exchange.

Accordingly, the character-selection/start-play exchange remains unresolved
in this source snapshot. No message ID, alternate service, or server-side
response construction is inferred. Phase 1 implementation must remain
blocked from claiming a Delphi-compatible enter-game handshake until this
handler is found or the project explicitly defines and approves a separate
gateway abstraction with a documented mapping.


## Post-certification character admission and PlayObject attachment

The pinned server code provides additional evidence for the post-certification
path, without resolving the earlier `CM_SELCHR` / `SM_STARTPLAY` gap:

1. `RunSock.pas / DoClientCertification` validates the decoded
   `**account/character/session/version/flag` credential and obtains the
   matching global admission through `FrmIDSoc.GetAdmission`.
2. On successful admission it calls
   `FrontEngine.AddToLoadRcdList(account, character, clientIP, ...)`,
   recording the account, character, session, payment/version metadata, and
   RunGate socket identifiers.
3. `FrnEngn.pas / TFrontEngine.AddToLoadRcdList` creates a
   `TLoadDBInfo` record and queues it. The front-engine worker later calls
   `LoadHumFromDB`; a failed character-record read schedules an
   `SM_OUTOFCONNECTION` notification back through RunGate, while a successful
   read creates `TUserOpenInfo` and passes it to
   `UserEngine.AddUserOpenInfo`.
4. `UsrEngn.pas / TUserEngine.AddUserOpenInfo` places that record in
   `m_LoadPlayList`. `ProcessHumans` processes this list on its periodic
   load cycle, creates the `TPlayObject`, adds it to the online-player list,
   and records it in `m_NewHumanList`.
5. The subsequent `RunSocket.SetGateUserList(gateIndex, socket, PlayObject)`
   attaches the created `PlayObject` to the matching RunGate user. The
   RunGate `ExecGateMsg` path then permits normal
   `UserEngine.ProcessUserMessage` dispatch only when the gate user has a
   `PlayObject`, a `UserEngine`, and certification state.

This establishes the asynchronous character-load and gate-attachment
sequence **after** RunGate certification. It does not establish where the
client's earlier `CM_SELCHR` request is handled or how
`SM_STARTPLAY` is generated. These remain separate, unresolved protocol
steps; do not collapse them into the run-login certification request.


## Client-side socket phases: account login, character selection, RunGate

Pinned `GameOfMir/Client/ClMain.pas` confirms the normal (non-one-click)
connection sequence:

1. On the initial `cnsLogin` connection, `SendLogin` sends
   `CM_IDPASSWORD` with encoded `account/password`.
2. After `SM_PASSOK_SELECTSERVER`, the client displays the server list.
   `SendSelectServer` sends `CM_SELECTSERVER` with the selected server name.
3. `ClientGetPasswdSuccess` decodes the `SM_SELECTSERVER_OK` body as
   `address/port/certification`, closes the current socket, sets
   `g_ConnectionStep := cnsSelChr`, and opens a new socket to that address
   and port.
4. On that new socket's connect event, `SelChrWaitTimerTimer` eventually
   invokes `SendQueryChr`. That sends `CM_QUERYCHR` with
   `LoginId/Certification`. The character list response is decoded as two
   fixed five-field character slots.
5. `SendSelChr` sends `CM_SELCHR` with encoded
   `LoginId/characterName` through the current socket. Thus the client
   demonstrably sends character selection on the **character-selection
   connection**, not on the later RunGate connection.
6. When `SM_STARTPLAY` arrives, `ClientGetStartPlay` decodes
   `RunGateAddress/RunGatePort`, closes the character-selection socket,
   switches `g_ConnectionStep := cnsPlay`, and connects to the returned
   RunGate endpoint. On that new connection's connect event,
   `SendRunLogin` sends the encoded `**account/character/certification/
   clientVersion/runLoginCode` authentication string.
7. The client frames socket messages as `#<sequence><encoded message>!`,
   with sequence values cycling 1 through 9; `CSocketRead` handles the
   `*` keepalive marker and appends received data to the receive buffer.

This proves the client-side separation between the character-selection
socket and the RunGate authentication socket. It still does not identify
the server executable/module that accepts `CM_QUERYCHR` and `CM_SELCHR`,
nor the code that emits `SM_STARTPLAY`. The selected-server address and
port are supplied dynamically by `SM_SELECTSERVER_OK`; do not assume that
the endpoint is the LoginSrv listener or RunGate without matching server
configuration/connection evidence.


## Resolved: CM_QUERYCHR / CM_SELCHR / SM_STARTPLAY are handled by DBServer

The earlier search was incomplete because the character-selection handler is not
in LoginSrv, M2Server, RunGate, or SelGate. It is in
`GameOfMir/DBServer/UsrSoc.pas` at the pinned Delphi commit.

### Dispatch and request bodies

- `TFrmUserSoc.DeCodeUserMsg` decodes the fixed `TDefaultMessage` header
  and dispatches `CM_QUERYCHR`, `CM_NEWCHR`, `CM_DELCHR`, and
  `CM_SELCHR`.
- `CM_QUERYCHR` body is `EncodeString(account + '/' + sessionID)`.
  `QueryChr` decodes it, checks the global session with
  `FrmIDSoc.CheckSession(account, clientIP, sessionID)`, marks the session
  as no-play, records account/session on the user connection, and queries
  the character database. It returns `SM_QUERYCHR` with
  `EncodeString(name/job/hair/level/sex/...)`; the source limits the list to
  two character slots and filters by the current selection-gate ID.
- `CM_SELCHR` body is `EncodeString(account + '/' + characterName)`.
  The dispatcher requires a prior character query and a valid global
  session, then calls `SelectChr`.
- `SelectChr` checks that the supplied account matches the account recorded
  on the connection, updates the selected-character flag in the character
  index, loads the character record to obtain its current map, and resolves
  the RunGate route for the current SelGate.
- On successful character-record lookup, `SelectChr` sends
  `SM_STARTPLAY` with body `EncodeString(runGateIP + '/' +
  (configuredRunGatePort + mapIndex))`, marks the global session as play,
  and returns success. If the character record cannot be found, it sends
  `SM_STARTFAIL`.

### Network path

- The client gets its character-selection address/port and certification from
  `SM_SELECTSERVER_OK`, reconnects in `cnsSelChr`, then sends
  `CM_QUERYCHR` and `CM_SELCHR` on that connection.
- `DBServer/UsrSoc.pas` receives the SelGate control frames. Its
  `ProcessGateMsg` recognizes the forwarded `%A<socketHandle>/<payload>$`
  data and feeds the payload into that socket's user buffer; `ProcessUserMsg`
  extracts the client's `#...!` frames and invokes `DeCodeUserMsg`.
- The DBServer `SendUserSocket` helper returns the encoded response through
  the associated gate session as `%<sessionID>/#<message>!$`.
- `SelectChr` chooses the RunGate endpoint through `GateRouteIP`, matching
  `CurGate.sGateaddr` against the configured route table loaded by
  `LoadServerInfo`. The map index is added to the configured RunGate port.

This resolves the previous handler-ownership gap: the correct authority for
the character-list and character-selection protocol is DBServer, not LoginSrv
or M2Server. The exact numeric constants remain the shared Delphi protocol
constants (`CM_QUERYCHR=100`, `CM_SELCHR=103`, `SM_QUERYCHR=520`,
`SM_STARTPLAY=525`); retain the original six-bit message/string encoding and
`#<sequence>...!` / SelGate `%...$` framing. Do not use the legacy
length-prefix test protocol.

The remaining implementation task is to map these proven Delphi messages
and their separate LoginSrv → SelGate/DBServer → RunGate socket transitions
onto the project's Phase 1 client/server interfaces. The previous
`ENTER_GAME_REQ/RSP` names may be used only as project-level wrappers around
the proven `CM_SELCHR` / `SM_STARTPLAY` exchange, not as invented wire IDs.

## Resolved character-selection handler: DBServer

This section supersedes the earlier unresolved-handler statements. The complete handler is in `GameOfMir/DBServer/UsrSoc.pas` at the pinned Delphi commit. `TFrmUserSoc.DeCodeUserMsg` dispatches `CM_QUERYCHR`, `CM_NEWCHR`, `CM_DELCHR`, and `CM_SELCHR`. `CM_QUERYCHR` body is `EncodeString(account + '/' + sessionID)`; it validates the global session, queries up to two character slots, and returns `SM_QUERYCHR`. `CM_SELCHR` body is `EncodeString(account + '/' + characterName)`; it requires a prior query and valid session. `SelectChr` verifies the account, updates selected-character state, loads the character map, resolves the RunGate route for the current SelGate, then sends `SM_STARTPLAY` with `EncodeString(runGateIP + '/' + (configuredRunGatePort + mapIndex))`. Missing character records return `SM_STARTFAIL`. DBServer unwraps SelGate `%A<socketHandle>/<payload>$` frames, extracts client `#...!` frames, and returns responses as `%<sessionID>/#<message>!$`. The route is resolved through `GateRouteIP` and the configured route table. Preserve message IDs 100, 103, 520, 525, six-bit encoding, `#<sequence>...!` and `%...$` framing. This resolves the earlier handler-ownership gap but does not prove the current Go implementation has completed the live multi-gateway exchange.
