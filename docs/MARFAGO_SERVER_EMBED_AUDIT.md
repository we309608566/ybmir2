# MarfaGo server embedding audit

Audit baseline: `guozi9999/marfa-go` master tree inspected on 2026-12-23.
This is an architecture/dependency audit, not a claim that the server has been
ported or that its protocol is authoritative. Delphi behavior remains governed
by `lzxsz/MIR2@98711dad31567d9a7e272956f6c5a2487000848`.

## Findings

- `cmd/server/` contains 118 Go source files, all currently in `package main`.
  The server is not an importable library.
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
- `main.go` currently calls `flag.Parse`, installs OS signal handling, and owns
  shutdown behavior. An in-process Android host needs an explicit
  `Start(ctx, Options) (*Runtime, error)` / `Close(ctx) error` API and must not
  parse process flags, call `os.Exit`, or own process-wide signals.
- Current desktop defaults are `serverconfig` and `asset/server/Map`.
  They do not match the Android resource contract. Android paths must be
  explicitly injected:
  - server configuration/database/NPC/item/monster/etc. assets from
    `/storage/emulated/0/mir2/server`
  - map files from `/storage/emulated/0/mir2/map`
  - client UI/character/monster/skill resources from `.../data`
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

No MarfaGo server business code has been copied into ybmir2 yet. The existing
`internal/dualruntime` package is only a lifecycle orchestration seam; it is
not a running game server. Android AAR generation is separately validated by
the `Android Ebitengine binding` workflow. An AAR is not an installable APK.