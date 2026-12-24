# MarfaGo server embedding audit

Audit baseline: `guozi9999/marfa-go` master tree inspected on 2026-12-23.
This is an architecture/dependency audit, not a claim that the server has been
ported or that its protocol is authoritative. Delphi behavior remains governed
by `lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848`.

## Findings

- Upstream `cmd/server/` contains 118 Go source files in `package main`.
  The ybmir2 migration branch now vendors all 68 non-test server `.go` files
  and converts their package declaration to `package server`; 27 non-test
  `.go` files from the upstream `internal/` dependencies are vendored unchanged.
  The original upstream source remains unchanged.
- `cmd/server/main.go` owns the process entry point and performs the complete
  world bootstrap before creating the TCP listener.
- The bootstrap includes config loading, GM command/permission setup, admin
  list loading, SQLite open, map loading, routes/minimaps/map flags, item/magic/
  monster databases, drop tables, safe zones, session manager, user engine,
  item ID recovery, world initialization, guild loading, castle state, drug
  recipes, deny/block lists, word filter, and notice loading.
- The TCP server is configured with connect/disconnect callbacks and a raw
  message handler. The raw handler implements `**` run-login processing and
  restores player/world state. This behavior cannot be replaced by a bare
  listener wrapper.
- `main.go` currently calls `flag.Parse`, installs OS signal handling, and
  owns shutdown behavior. An in-process Android host needs an explicit
  `Start(ctx, Options) (*Runtime, error)` / `Close(ctx) error` API and must not
  parse process flags, call `os.Exit`, or own process-wide signals.
- Current desktop defaults are `serverconfig` and `asset/server/Map`.
  They do not match the Android resource contract. Android paths must be
  explicitly injected:
  - server configuration/database/NPC/item/monster/etc. assets from
    `/storage/emulated/0/mir2/server`
  - map files from `/storage/emulated/0/mir2/map`
  - client UI/character/monster resources from `.../data`
  - audio from `.../wav`
  No cross-directory fallback is allowed.
- The server imports `internal/storage`, `internal/netserver`,
  `internal/protocol`, `internal/gmconfig`, `internal/log`, and
  `internal/password`. The SQLite implementation uses CGO-backed
  `mattn/go-sqlite3`; Android NDK/ABI compatibility is a separate build gate.
- MarfaGo framing/protocol is not presumed Delphi-compatible. Client/server
  handshake and message IDs must be checked against the pinned Delphi source.

## Required extraction sequence

1. Move server-owned state and initialization into an importable server package
   without changing behavior; keep `cmd/server` as a thin desktop wrapper.
2. Move package globals into a per-runtime dependency/state container,
   especially login throttles, user engine, sessions, maps, database, and
   callbacks. Avoid global singletons that prevent lifecycle tests.
3. Introduce explicit config, map, database, and listen-address options.
   Android defaults bind only to loopback and use the required resource roots.
4. Separate bootstrap from serving. Start returns only after DB/world
   initialization and listener readiness succeed; failures close partial state.
5. Implement idempotent context-aware shutdown: stop accepting connections,
   close sessions, save/disconnect players, stop background loops, then close
   database and other resources.
6. Add tests for sequential starts in one process, startup failure cleanup,
   cancellation, listener readiness, and login/disconnect persistence.
7. Verify the exact Delphi-compatible protocol separately before connecting
   the Android client to localhost.

## Current ybmir2 status

The branch now contains the MarfaGo server implementation under
`third_party/marfago/` as a local nested Go module. Its former process entry
point is being converted into a context-owned runtime; `internal/marfago`
adapts that runtime to `internal/dualruntime.Server`. This is a source-port
and compile-validation step, not yet an Android-ready server: config/map roots,
admin listener binding, process-global throttles, CGO SQLite compatibility,
and protocol compatibility remain open gates. Android AAR generation is
separately validated; an AAR is not an installable APK.

## Follow-up trace: concrete extraction seams in `cmd/server/main.go`

A second pass through the full entry point confirms these additional boundaries:

- The package-level `loginAttempts` map and mutex are shared process state.
  They must move into a per-runtime auth/throttle dependency before multiple
  embedded runtimes or deterministic restart tests can be supported.
- The bootstrap currently creates `SessionManager`, `UserEngine`, the
  `TCPServer`, and an admin-control listener as local variables captured by
  callbacks. The callbacks also close over the database, config, map manager,
  and server. These dependencies need to be owned by one runtime object;
  simply exporting `main` or wrapping the existing listener is insufficient.
- The main loop owns three scheduling paths: the configured world ticker,
  the locked-melee polling ticker, and the buffered `inputReady` wakeup
  channel. The world tick processes humans, monsters, map events, doors,
  NPC idle work, mining regeneration, ground-item despawn, castle state,
  guild state, online-count notices, NPC processing, and periodic player /
  guild saves. These loops must stop before database close.
- The admin-control listener is started separately from the game TCP listener
  and currently uses `configDir` plus an admin action channel. Android
  embedding must make this listener optional or bind it only to loopback;
  it must not accidentally expose an administrative endpoint on all
  interfaces.
- The current entry point uses `os.Exit` on several bootstrap failures and
  owns process signals. The embedded API must instead unwind partially
  initialized resources and return errors to the Kotlin host.

This trace narrows the first extraction slice: introduce a runtime-owned
dependency/state struct and move bootstrap + listener startup behind a
context-aware constructor, while preserving the existing desktop CLI as a
thin caller. The game tick and callback semantics must remain unchanged during
that mechanical extraction; protocol adaptation is a separate later slice.

## Follow-up trace: shutdown and startup failure semantics

The entry-point signal branch currently saves guild state and castle state,
then calls `server.Stop()` and returns. Deferred cleanup closes the admin
listener, stops both tickers, and closes SQLite as the function unwinds. This
ordering is not yet sufficient for an embedded runtime: it does not expose
cancellation to the world loop, and resource ownership is spread across
function locals and defers.

The embedded runtime must make the order explicit:

1. Mark the runtime as stopping and reject new client sessions.
2. Stop the game TCP listener and prevent new callbacks.
3. Drain/close active sessions while the database and world are still alive;
   disconnect callbacks persist and remove in-game players.
4. Stop world and locked-melee scheduling loops and wait for their goroutines.
5. Persist guild/castle state and remaining player state exactly once.
6. Close the optional admin listener, then close SQLite and other owned stores.
7. Return joined errors without skipping later cleanup steps.

Startup must register each acquired resource with the runtime owner immediately.
If any later initialization step fails, cleanup runs in reverse acquisition
order. This is why the generic ybmir2 lifecycle seam calls server shutdown
even when `Start` returns an error: a concrete server adapter may have
allocated a database, loaded a world, or opened one listener before a later
step failed.

## ybmir2 lifecycle seam verification

Commit `6837381` introduced cleanup after a failed server start. Its first
workflow run exposed an outdated test expectation (the test still expected no
shutdown call); commit `ff2e628` corrected the expectation and added a test
that verifies both the startup error and partial-cleanup error remain
observable. Go core tests and vet passed for `ff2e628` in workflow run
`51349828360`.

This is lifecycle orchestration only. It does not mean the MarfaGo runtime has
been extracted or that the server is running inside the Android process.

## Session-state extraction seam (2026-12-23)

The upstream `cmd/server/ratelimit.go` contains three package-level mutable
stores: per-message timestamps (`msgThrottles`), shared character-operation
timestamps (`chrTicks`), and the `boChrQueryed` state
(`chrQueryStates`). Disconnect handling calls `clearSessionThrottles`.
These globals would be shared by every embedded server instance if the
upstream package were simply hosted in-process.

The migration branch now contains `internal/sessionstate.Store`, with one
instance intended per server runtime. It preserves the observed behavior:
message classes have independent intervals, character query/create/delete
share one timestamp per session, query state is explicit, and disconnect
cleanup removes only the selected session's entries. Time is supplied by the
caller to make the boundary behavior deterministic in tests.

Tests cover interval-boundary rejection, message-class separation, per-session
separation, shared character-action throttling, disconnect cleanup, and
isolation between two Store instances.

The state implementation is now shared by the vendored server through the
public nested-module package `github.com/guozi9999/marfago/sessionstate`; the
root `internal/sessionstate` package re-exports the same Store type so its
existing deterministic tests exercise the exact implementation used by the
server.

## Exact handler call-site map for session-state replacement

A source-level pass over upstream `cmd/server/main.go` located the call sites
that must be changed together. This is a migration checklist, not evidence that
the replacements have been applied:

- `CMAddNewUser`: `throttleOK(session.ID, "addnewuser", 5*time.Second)`.
- `CMChangePassword`: `throttleOK(session.ID, "changepw", 5*time.Second)`.
- `CMUpdateUser`: `throttleOK(session.ID, "updateuser", 5*time.Second)`.
- `CMQueryChr`: when `getChrQueried(session.ID)` is true, enforce 200ms;
  then always refresh the shared character timestamp. On successful list
  response, set queried=true.
- `CMNewChr`: enforce 1000ms on the shared character timestamp; after
  successful creation set queried=false.
- `CMDelChr`: enforce 1000ms on the same timestamp; after successful
  deletion set queried=false.
- `CMSelChr`: require queried=true under the current Go server semantics;
  after successful selection set queried=false.
- Disconnect callback: after session removal, clear all three categories of
  state for that session.

The important detail in `CMQueryChr` is its two-step behavior: the 200ms
check is conditional on the query-state flag, but the timestamp is refreshed
even on the first query. An adapter must therefore preserve both operations;
calling only `AllowCharacterAction(sessionID, 200*time.Millisecond, now)`
unconditionally would change first-query behavior. A direct mapping is:

1. Read `CharacterQueried(sessionID)`.
2. If true, call `AllowCharacterAction(sessionID, 200*time.Millisecond, now)`
   and reject if false.
3. If false, call `AllowCharacterAction(sessionID, 0, now)` to seed the shared
   timestamp without imposing the 200ms repeat-query guard.
4. Set queried=true only after the character list was actually sent.
5. For create/delete, call `AllowCharacterAction(sessionID, time.Second, now)`;
   clear queried only on the same success paths as upstream.
6. On disconnect call `ClearSession(sessionID)`.

Before wiring these replacements, preserve the exact upstream success/failure
branches and verify the Delphi source references noted in the upstream comments.
The handlers now exist in the vendored `third_party/marfago/cmd/server`
package. Their login, password-change, registration, account-update, and
character-selection state accesses are wired to the per-runtime Store.


## Account login-lockout state extraction (2026-12-23)

A second package-level mutable store exists in upstream `cmd/server/main.go`:
`loginAttempts`, keyed by account name and shared by password login and
password change. Each record contains a failure count and the time the lock
was most recently started. The login handler checks the configured
`GetLoginMaxAttempts()` threshold and `GetLoginLockoutSecs()` duration;
the password-change handler uses the same count but a fixed 180-second lock
window. Failed password verification increments the shared count. Once the
threshold is reached, subsequent failures refresh `lockTime`. Successful
login and successful password change delete the account record.

The migration branch now has account-scoped state in the runtime-owned
`sessionstate.Store`:

- `AccountLocked(account, maxAttempts, lockout, now)`
- `RecordAccountFailure(account, maxAttempts, now)`
- `ClearAccountFailures(account)`

This is intentionally separate from connection-scoped message throttles:
the same account state is shared across connections and across login /
password-change flows, while separate Store instances remain isolated.
Caller-supplied time and lockout duration preserve the upstream distinction
between configurable login lockout and fixed 180-second password-change
lockout. The implementation now lives in the vendored module's public
`sessionstate` package and is imported by the actual server handlers.


### Named authentication policy adapter

The extracted account state now also exposes handler-oriented operations in
`internal/sessionstate/auth_policy.go`:

- `LoginAccountLocked` uses the configured login lockout duration.
- `PasswordChangeAccountLocked` uses the upstream fixed 180-second window.
- `RecordLoginFailure` and `RecordPasswordChangeFailure` increment the same
  account-keyed counter.
- `CompleteLogin` and `CompletePasswordChange` clear that shared record.

Tests explicitly verify that one flow's failures are visible to the other,
while the lockout durations remain distinct, and that either successful flow
clears the shared state. The vendored `CMIDPassword` and `CMChangePassword`
branches now call these methods on the Store created by `runServer`.


## Handler extraction dependency map (2026-12-23)

A direct source trace of the upstream message switch in
`guozi9999/marfa-go@914b569f3e43cbc902b4e6676d86526ad04d93c4`
shows why moving the authentication cases alone is not yet a safe first
code extraction:

| Message case | Mutable/runtime dependencies used by the handler |
| --- | --- |
| `CMIDPassword` | `loginAttempts`, config lockout settings, account block list, DB account lookup, password verifier, protocol response builders, TCP send, session manager, account-info completeness check, duplicate-login close, player/session restoration |
| `CMChangePassword` | shared `loginAttempts`, config password limits/attempt threshold, DB account lookup/update, password verifier/hash, protocol responses, TCP send, logger |
| `CMAddNewUser` | session message throttle, account/password validation config, DB lookup/create, protocol decode/encode and responses, logger, TCP send |
| `CMUpdateUser` | session message throttle, authenticated session account, account validation config, DB lookup/update, protocol decode/encode and responses, logger, TCP send |
| `CMQueryChr` | session character-query throttle/state, DB character list, protocol response construction, TCP send |
| `CMNewChr` | shared character-operation throttle, config name/character limits, deny-name list, DB account/character checks and creation, user engine, protocol responses, TCP send |
| `CMDelChr` | shared character-operation throttle, DB character lookup/delete, protocol responses, TCP send |
| `CMSelChr` | query-state gate, DB character lookup/selection persistence, session/account mutation, user engine/world restoration, protocol responses |

The login case is not merely a credential check. After successful password
verification it checks account profile completeness and duplicate login,
closes an existing session when required, and continues through the original
session/character restoration path. Extracting only the first half would leave
an apparently successful login that cannot enter the game correctly.

### Concrete blocker and safe next seam

An importable package now exists, so the earlier `package main` obstacle has
been removed mechanically rather than worked around with duplicate handlers.
The vendored server's `runServer(ctx, configDir, mapDir, ready)` keeps the
original bootstrap, callbacks, raw run-login path, authenticated/game message
dispatch, and world tick loop. `StartRuntime(ctx, Options)` waits for listener
readiness; `Runtime.Close(ctx)` cancels the loop and waits for the original
save/stop/deferred-close path. `internal/marfago.LocalServer` implements the
existing `dualruntime.Server` contract.

The next extraction is now concrete: move remaining package globals (deny/block
lists, word filter, safe zones, drug recipes, and other mutable tables) into a
per-runtime owner. The auth/login and session throttle globals have already
been removed from the active server path and replaced with the runtime Store.
Also complete Android server/client startup wiring and verify the SQLite CGO
build before enabling the APK.
The vendored package must pass compile, race, lifecycle and Android/CGO gates
before it can be treated as production-ready.


## Vendored runtime extraction (2026-12-23)

The migration branch vendors the pinned MarfaGo source tree components needed
by the server:

- 68 non-test Go files from `cmd/server/`, package declaration converted from
  `main` to `server`.
- 27 non-test Go files from the upstream `internal/` packages used by the
  server.
- Upstream `go.mod` and `go.sum`, retained as a nested module at
  `third_party/marfago`; the root module uses a local replace directive.
- `cmd/server/main.go` is mechanically converted to
  `runServer(ctx, configDir, mapDir, ready)`. Process flags and signal
  ownership are removed; startup failures are returned, readiness is
  signalled only after the TCP listener starts, and context cancellation
  follows the upstream guild/castle save and server-stop path.
- `cmd/server/runtime.go` exposes `StartRuntime(ctx, Options)` and
  `Runtime.Close(ctx)`.
- `internal/marfago.LocalServer` adapts the imported runtime to
  `dualruntime.Server`.

The first CI compile gate is now extended to include
`go test ./internal/marfago` and `go vet ./internal/marfago`. This checks
that the full vendored server package and its transitive source dependencies
are buildable from ybmir2. It does not yet test Android cross-compilation or
runtime behavior.

Known unresolved integration gates:

1. Remaining package-global mutable tables (deny/block lists, word filter,
   safe zones, drug recipes) are not yet owned by the runtime.
2. Android config/map roots and relative database paths are now passed through
   `NewAndroidResourceServer`; this needs validation against the user's actual
   server files on device.
3. The admin-control listener is loopback-only (`127.0.0.1:7072`) upstream;
   it remains enabled, so its local-only assumption still needs Android review.
4. SQLite uses CGO; NDK cross-build and all target ABI checks remain required.
5. No protocol compatibility claim is made until the actual handshake and
   login flow are checked against the pinned Delphi source.
6. No Android Activity wiring or APK release has been completed.


## Runtime-owned authentication and session state wired (2026-12-23)

The vendored server now creates one `sessionstate.Store` during each
`runServer` startup and passes that exact instance into the Connected and
Authenticated message handlers. The disconnect callback clears the same
Store's session entries.

The actual message branches now use the Store:

- `CMAddNewUser`, `CMChangePassword`, and `CMUpdateUser` use per-session,
  per-message throttle buckets.
- `CMIDPassword` uses `LoginAccountLocked`, `RecordLoginFailure`, and
  `CompleteLogin`.
- `CMChangePassword` uses `PasswordChangeAccountLocked`,
  `RecordPasswordChangeFailure`, and `CompletePasswordChange`; login and
  password change share account failure state with their original distinct
  lockout windows.
- `CMQueryChr`, `CMNewChr`, `CMDelChr`, and `CMSelChr` use the shared
  character timestamp and query-state operations.
- Disconnect calls `ClearSession` through `clearSessionThrottles`.

The previous package-global `loginAttempts`, `msgThrottles`, `chrTicks`,
and `chrQueryStates` maps have been removed from the active server package.
The Store implementation is a public package in the nested MarfaGo module so
the server can import it without creating a Go module cycle; the root
`internal/sessionstate` package re-exports the same type for existing tests.

This is now actual handler integration, not only a tested helper. It still
requires CI confirmation after the wiring commit and further integration tests
against a real server configuration/database.


## Delphi-compatible client transport and local loopback connection (2026-12-23)

The pinned Delphi client source was rechecked before implementing the Android
socket path:

- `GameOfMir/Client/ClMain.pas:2812-2817` wraps outgoing payloads as
  `#<code><payload>!`; the code cycles 1..9.
- `ClMain.pas:2788-2804` removes received `*` probes and immediately echoes
  `*` to the server.
- `Grobal2.pas:492-500` defines `TDefaultMessage` as 12 bytes:
  `Recog:int32`, `Ident:uint16`, `Param:uint16`, `Tag:uint16`,
  `Series:uint16`.
- `EDcode.pas:291-314` encodes the structure and strings using the original
  6-bit codec; the encoded message block is 16 characters.
- `ClMain.pas:2827-2834` sends login as `CM_IDPASSWORD=2001` plus
  `EncodeString(uid + "/" + passwd)`.
- `IntroScn.pas:546-552` lowercases the account ID before sending.
- `CSocketConnect` in `ClMain.pas:2740-2765` opens the login scene directly;
  this path does not send a separate `CM_PROTOCOL` packet.

The nested MarfaGo module exposes the same protocol implementation through
`clientprotocol`, and root `internal/clientnet` now provides asynchronous
read/write loops, frame sequence handling, keepalive echo, login, query,
create/delete/select-character message builders. Its tests verify Delphi
login framing and server keepalive/message decoding.

The TCP server now exposes its actual bound listener address. The Android
mobile bridge exports `LocalServerAddress` and `ConnectLocalClient`; the
Activity starts the embedded server, obtains the bound loopback address, and
opens a client TCP connection to it. This confirms the architecture path
without inventing a port or a protocol handshake.

The transport is not yet a complete login flow: no credentials are sent from
the Activity, server responses are not yet wired to login UI, and the original
Delphi login assets/controls/WIL parser remain unfinished. The actual device
resource tree/database is required to validate server startup and login.


## Delphi gate reconnect and message-field compatibility fixes (2026-12-23)

A deeper trace of the pinned Delphi LoginSrv/DBServer sources found an
important cross-connection requirement:

- `LoginSrv/LMain.pas:1245-1290` sends
  `SM_PASSOK_SELECTSERVER` with `Series=ServerNameList.Count`; the server
  list body consists of `name/status/` tuples.
- `LoginSrv/LMain.pas:1385-1425` sends
  `SM_SELECTSERVER_OK` with `Recog=SessionID` and body
  `gateIP/gatePort/SessionID`.
- `DBServer/UsrSoc.pas:600-635` validates the character query using
  account + client IP + session ID, matching LoginSrv session state.
- The Delphi client disconnects/reconnects between LoginSrv, DBServer and
  game Gate; it does not preserve one TCP session across all three.

The MarfaGo single-process server previously returned a zero server count,
omitted the trailing slash, and returned a zero `Recog` for server selection.
Those response fields are now aligned: one server, `Server/1/`, and the
certification/session ID in `SM_SELECTSERVER_OK.Recog`. Character-list
responses now set the Delphi `Tag=1` field.

To support the Delphi reconnect pattern in a single embedded process, the
per-runtime Store now keeps a handoff keyed by certification and validates
account name and remote IP. The new connection's `CM_QUERYCHR` restores
the authenticated account before the character list handler runs; the later
raw `**loginID/character/cert/version/code` game-gate message restores the
same identity before loading the character. Unit tests cover valid account/IP
handoff, wrong account/IP/certification rejection, runtime isolation and
revocation.

The client transport now also builds `CM_SELECTSERVER` and the raw
`**runlogin` frame. The client version and runlogin code are explicit
arguments, not guessed constants. Go core CI passed after the protocol field
and transport changes; Android AAR/APK verification remains separate.


## Android config ownership correction (2026-12-23)

The earlier Android path proposal that placed MarfaGo server configuration and
database files under the phone's `/storage/emulated/0/mir2/server` directory
was incorrect for this project and is superseded.

The user-defined phone directory contract is:

- `Data/`: client UI, character, skill, and monster assets.
- `Map/`: client map assets; MarfaGo map loading resolves this directory with
  its original capitalization (and accepts lowercase `map/` as an alias).
- `Wav/`: client audio.
- `server/`: optional third-party gameplay extensions only. It is not a
  MarfaGo config root and is not required to exist.

The pinned upstream `pyq0109/mirgo` README identifies the server config source
as `cjlaaa/Mir2-GeeM2@26b2881ae2e8aca0aac0ab58acbfca9c39dbfc9c` and its
`cmd/serverconfig` converter. The Android build now checks out that source and
the converter at pinned revisions, converts the Delphi-format configuration
to the JSONC layout consumed by MarfaGo, and packages the result under APK
assets `serverconfig/`. Android copies those assets to the app-private
`filesDir/serverconfig` before starting the embedded server.

The embedded runtime receives that app-private config path explicitly and
the user's actual `Map/` path separately. It no longer derives either from
the user's `server/` extension directory. This packaging path still requires
successful CI conversion/build and device startup validation; it is not yet a
claim that the server can fully initialize against the user's map pack.
