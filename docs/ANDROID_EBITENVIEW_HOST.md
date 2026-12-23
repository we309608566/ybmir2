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
`Context`. Its implementation manages the GL surface and input. The Activity
must:

- call `mobile.StartGame()` through the generated binding before attaching
  the view, and only after the in-process local Go server is ready;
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