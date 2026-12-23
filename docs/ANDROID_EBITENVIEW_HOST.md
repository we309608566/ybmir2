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

The Activity is still a resource-permission/preflight screen. It must not
attach the current placeholder Ebitengine game or claim the login flow works.
The local server is not yet an importable runtime and the actual ten-anniversary
login assets/parser/control data are not yet integrated. The AAR CI is a
binding build gate only, not an APK build or first-phase acceptance.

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
