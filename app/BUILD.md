# Android APK build

The Android host reuses the Kotlin Activity and manifest under `platform/android/`.
The Go client/server binding is generated from the repository root with
`ebitenmobile bind`, then copied to `app/libs/ybmir2.aar` by CI.

The installable debug APK is built with:

```sh
gradle --no-daemon :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

The initial application version is 0.0.1. The APK targets ARM Android devices (`arm64-v8a` and `armeabi-v7a`).
The debug variant is signed with the runner's Android debug key and is intended
for installation/testing, not as a production signing identity.
