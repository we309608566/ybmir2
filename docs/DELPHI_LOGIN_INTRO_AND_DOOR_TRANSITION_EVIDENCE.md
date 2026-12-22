# Delphi login transition evidence (fixed anniversary baseline)

Source repository: `lzxsz/MIR2`  
Source commit: `98711dad31567d9a7e272956f6c5a2487000848`  
Source file: `GameOfMir/MirClient/IntroScn.pas`

## Verified facts

1. `TIntroScene` is declared as the intro scene type, but in this revision its `OpenScene`, `CloseScene`, and `PlayScene` implementations are empty. See `IntroScn.pas` around lines 220-240. The source therefore does not establish a playable logo/intro animation sequence for this class. Do not fabricate frame indices, FPS, audio, or a duration for it.
2. The login scene itself initializes a login-opening state in `TLoginScene.OpenScene`: `m_nCurFrame := 0`, `m_nMaxFrame := 10`, shows the login dialog, and starts the intro BGM. See around lines 450-500.
3. The login background in the active `CUSTOMLIBFILE = 0` branch is `g_WChrSelImages.Images[102-80]` (frame 22). The `CUSTOMLIBFILE = 1` branch instead uses `g_WMainImages.Images[83]`. The active compile-time setting is defined in `GameOfMir/MirClient/Share.pas` as `CUSTOMLIBFILE = 0`; the corresponding resource paths are `Data\\Prguse.wil` and `Data\\ChrSel.wil`. See `IntroScn.pas` around lines 875-895 and `Share.pas` around lines 20-65.
4. The actual door transition is `TLoginScene.OpenLoginDoor`: it sets `m_boNowOpening := TRUE`, records `GetTickCount`, hides the login controls, and plays `s_rock_door_open`. See around lines 850-870.
5. While `m_boNowOpening` is true, `TLoginScene.PlayScene` advances the frame after each elapsed 300ms interval. It selects `g_WChrSelImages.Images[103 + m_nCurFrame - 80]` in the active branch, i.e. indices 23 through 32 for the ten-frame sequence. It then starts fade-out/fade-in state and changes to `stSelectChr` when the fade index completes. See around lines 875-925.

## Implementation consequences

- Keep startup intro policy separate from the post-login door transition.
- Since this source revision's `TIntroScene` methods are empty, `EnableIntro` must not be used to invent an animation. Preserve the config value and emit a clear diagnostic / skip until a separate authoritative asset-and-sequence source is found.
- Implement the verified door transition only after a successful login response, not on app launch or button press.
- The active resource branch is compile-time selected. Do not silently substitute the custom library branch if the active resource is missing.
- The frame indices and 300ms interval above are source evidence for this exact Delphi commit; confirm resource availability and decoded frame metadata on the target anniversary asset set before declaring visual parity.

## Not established by this evidence

- No source evidence here establishes an animated startup logo, its frames, FPS, or BGM sequence.
- This file alone does not establish the login network success response contract or prove that the current Flutter client has a working server round trip.
- No APK was built or device-tested as part of this source audit.
