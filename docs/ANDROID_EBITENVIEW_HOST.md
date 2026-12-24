# Android Ebitengine View host integration

## Binding target requirements

`ebitenmobile bind -target android` generates the Android binding and the
`com.ybmir2.mobile.EbitenView` host view for this project's Java package.
The bind command must run with `GOOS=android` in its environment so the
embedded gobind wrapper sees Android-only exported packages such as
`mobile/ebitenmobileview`. The host CI now sets `GOOS=android` only for the
bind invocation; Go tool installation and platform-independent tests remain
on the runner's native host target.

## Generated View lifecycle

The generated `EbitenView` is a `ViewGroup` constructed with an Android
`Context`. Its implementation manages the GL surface and input. The Java
binding was inspected from the generated AAR: the Go export
`mobile.StartGame` appears to Kotlin as the static native method
`com.ybmir2.mobile.Mobile.startGame()`.

The Activity must:

- start the in-process local Go server and wait for its ready result;
- call `Mobile.startGame()` exactly once after server readiness and before
  attaching the view;
- create `EbitenView(this)` and attach it as the game content view;
- call `suspendGame()` from `Activity.onPause()`;
- call `resumeGame()` from `Activity.onResume()`;
- avoid calling desktop `ebiten.RunGame` from the Android host.

The generated view also sets the Android context on the Go side, so do not
duplicate context setup in Kotlin.

## Current status

The Activity now validates the four user resource directories and starts the
vendored MarfaGo server through `Mobile.startLocalServer()` on a background
thread. The server uses `/storage/emulated/0/mir2/server` for config/database
assets, `/storage/emulated/0/mir2/map` for maps, and forces the game TCP listener
to `127.0.0.1` while retaining the configured port. `Mobile.stopLocalServer()`
performs bounded graceful shutdown when the Activity is destroyed.

The Activity deliberately does not call `Mobile.startGame()` yet: the current
Ebitengine game is still a placeholder and the Delphi-compatible login protocol,
WIL/WIX parser, and original control/hitbox pipeline are not integrated. This
avoids showing a fake playable screen. Android AAR CI must confirm the embedded
SQLite/server package can cross-compile with the NDK; an AAR is not an APK or
first-phase acceptance.

## Verified binding artifact inspection

The successful CI artifact from run `51346593907` was downloaded and inspected
as an archive. Its `classes.jar` contains
`com/ybmir2/mobile/EbitenView.class`, whose public API includes the
`EbitenView(Context)` constructor plus `suspendGame()` and
`resumeGame()`. The AAR also contains `libgojni.so` for
`armeabi-v7a`, `arm64-v8a`, `x86`, and `x86_64`.

This confirms the generated view class and native libraries exist in the
binding artifact. It does not confirm an Android Activity integration, a
working embedded game server, a packaged APK, or runtime behavior on a device.
The binding workflow now checks for the view class and all four ABI libraries
rather than treating a non-empty AAR as sufficient.

## Latest strict AAR artifact inspection

Workflow run `51348894622` completed successfully for source commit
`64d2626db3e98ebbd62ca5ec45b59d9b93daef22`. The artifact
`ybmir2-android-aar` was downloaded and independently inspected. Its
`classes.jar` exposes `Mobile.startGame()`,
`EbitenView(Context)`, `suspendGame()`, and `resumeGame()`. The archive
contains `libgojni.so` for `armeabi-v7a`, `arm64-v8a`, `x86`, and
`x86_64`. This is verified binding output only; it is not an APK and does
not change the current Activity/server integration status.


## Embedded server bridge (2026-12-23)

The Go mobile package now exports `StartLocalServer(resourceRoot string)`
and `StopLocalServer()` for the generated Kotlin `Mobile` binding. Startup
returns an empty string only after the upstream TCP listener is ready; errors
are returned as text for the Activity status display. The Activity invokes
startup off the UI thread after checking `data/`, `map/`, `wav/`, and
`server/`, and stops the runtime on Activity destruction.

The generated `EbitenView` remains unattached until client rendering and
protocol work is real. This is intentional: the current `client.Game` only
draws a bootstrap diagnostic and is not a game client.


## Embedded server AAR verification

Android binding workflow run `51393446657` completed successfully for the
server bridge source. Artifact `ybmir2-android-aar` (artifact ID
`17688563080`) was downloaded and inspected:

- `com.ybmir2.mobile.Mobile.startLocalServer(String): String` is present.
- `com.ybmir2.mobile.Mobile.stopLocalServer(): String` is present.
- `Mobile.startGame()` remains present but is intentionally not called by
  the Activity yet.
- `EbitenView(Context)`, `suspendGame()`, and `resumeGame()` are present.
- The AAR contains `libgojni.so` for all four configured Android ABIs.
- The arm64 native library exports SQLite entry points including
  `sqlite3_open_v2`, `sqlite3_prepare_v2`, and `sqlite3_step`, confirming
  the CGO SQLite implementation is linked into the mobile native library.

This proves Android NDK compilation of the embedded server and SQLite code.
It does not prove runtime startup against the user's actual files/database,
client login, game rendering, or APK packaging.


## Local client socket bridge (2026-12-23)

After server startup, the Activity now asks the Go mobile package for the
actual listener address and calls `Mobile.connectLocalClient()`. The Go
client dials that loopback address using the new asynchronous
`internal/clientnet` transport. The connection is closed before server
shutdown.

The transport was derived from the pinned Delphi source, not guessed:

- `ClMain.pas:2788-2817`: the client strips incoming `*` probes and echoes
  `*` back; outgoing messages are framed as `#<sequence><payload>!`, with
  sequence values cycling 1 through 9.
- `Grobal2.pas:492-500`: `TDefaultMessage` is a 12-byte little-endian
  structure, encoded to 16 characters by the 6-bit codec.
- `ClMain.pas:2827-2834`: login is `CM_IDPASSWORD` (2001) plus
  `EncodeString(account + "/" + password)`.
- `IntroScn.pas:546-552`: account is lowercased before login; password is
  sent as entered.
- `ClMain.pas:2740-2765`: the original Delphi connection path opens the
  login scene directly; no separate `CM_PROTOCOL` handshake is sent here.

The Go transport uses the same codec/frame scanner as the embedded server,
and its tests verify the exact login frame, decoded account/password body,
server message decode, and keepalive echo. The Activity reports the actual
bound address and whether the TCP client connected.

This is a real socket connection path, not a successful login claim. The
Activity still does not attach the placeholder Ebitengine game or send
credentials; the login controls, response-state flow, original assets and
WIL/WIX parsing remain to be implemented and verified.


## Installable APK packaging pipeline (2026-12-23)

A tracked Android Gradle application module now exists under `app/`; it
does not commit a generated `android/` project. CI builds the AAR first,
copies it to the ignored `app/libs/ybmir2.aar`, then runs
`gradle :app:assembleDebug`.

Current APK build settings:

- application ID: `com.ybmir2`
- version: `0.0.1` (versionCode 1)
- minSdk 23, targetSdk 35
- APK ABIs: `arm64-v8a` and `armeabi-v7a`
- debug APK verification checks package ID and APK signature
- Actions uploads the standalone `app-debug.apk` as the
  `ybmir2-android-debug-apk` artifact

The AAR still verifies all four ABIs; the installable APK intentionally
contains only the two ARM ABIs used by supported Android phones. The APK
workflow is not yet a public Release asset, and no direct APK URL is claimed
until the current end-to-end build completes and its artifact is inspected.


## First installable debug APK verified (2026-12-23)

Workflow run `51397572193` completed successfully for source commit
`e2361907e785feb835b552ad12c09120e32172da`:

- Go core tests, race checks and vet passed in run
  `51397572137`.
- Android AAR generation and four-ABI verification passed.
- Gradle `:app:assembleDebug` completed.
- APK verification passed: package ID `com.ybmir2` and APK signature.
- APK artifact ID: `17690712293`; size approximately 26.8 MB.
- AAR inspection confirms `Mobile.startLocalServer`,
  `Mobile.connectLocalClient`, `Mobile.localServerAddress`,
  `Mobile.stopLocalClient`, and `Mobile.stopLocalServer` are present.

This is an installable 0.0.1 debug bootstrap APK. It validates resource
preflight, embedded server startup path and local TCP client bridge only; it
does not contain the original login/game UI and has not been run on the user's
physical device.
