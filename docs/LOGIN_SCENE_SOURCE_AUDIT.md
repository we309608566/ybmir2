# Delphi login scene source audit

This note records source-verified facts for the login-scene port. It deliberately does not define replacement artwork, guessed button rectangles, or a new mobile layout.

## Authority

- Repository: `lzxsz/MIR2`
- Commit: `98711dad31567d9a7e272956f6c5a2487000848`
- Client source root: `GameOfMir/Client/`

## Confirmed scene geometry

Source: `IntroScn.pas`.

- `TLoginScene.PlayScene` draws login background frame `g_WMainImages.Images[83]`.
- The background is drawn at `((SCREENWIDTH - 800) div 2, (SCREENHEIGHT - 600) div 2)`, so the login background's authored scene area is 800×600 and is centered in the active screen.
- The door/opening animation uses `g_WMainImages.Images[m_nCurFrame + 84]`; the scene starts with frame counter 0 and maximum 10.
- The login ID edit control is positioned at (255, 511), size 112×19.
- The password edit control is positioned at (495, 511), size 112×19.
- Both edit controls are ordinary Delphi `TEdit` children of `FrmMain`, initially hidden and made visible by login-state handling. Password input uses `*` as its mask; account input is lowercased before login.

Important: the 800×600 login scene geometry is distinct from the project's 800×445 gameplay object-surface baseline. Do not place login fields into an 800×445 canvas by assumption. The port must introduce/verify a scene-specific transform and preserve inverse touch mapping.

## Confirmed login state and protocol actions

Source: `IntroScn.pas` and `ClMain.pas`.

- Login, new-account, change-password, and close-all are distinct login states.
- Login state shows `FrmDlg.DLogin`; new-account state shows `FrmDlg.DNewAccount`; change-password state shows `FrmDlg.DChgPw`.
- Pressing Enter in the password field sends login only when both account and password are non-empty.
- `TfrmMain.SendLogin` sends `CM_IDPASSWORD` with encoded payload `uid + '/' + passwd`.
- `SendSelectServer` sends `CM_SELECTSERVER` with the selected server name.
- New-account registration uses `CM_ADDNEWUSER` plus binary `TUserEntry` and `TUserEntryAdd` structures; it is not a generic username/password form.
- Password change uses `CM_CHANGEPASSWORD` with fields separated by tab characters.

## Confirmed TDControl hit testing

Source: `DWinCtl.pas`.

- `TDControl.InRange` first checks the control's current `Left`, `Top`, `Width`, and `Height`.
- If `FOnInRealArea` exists, that callback decides the precise hit result; otherwise, when a `WLib` is attached, the pixel at the control-local coordinate is tested and palette/index values `<= 0` are transparent/non-hit.
- `TDControl.MouseDown` checks child controls in reverse order before the parent.
- `TDButton.MouseUp` triggers click only when the release coordinate remains in range.

Therefore, a mobile port must preserve both the rectangular bounds and the original per-pixel/real-area callback where present. It must not replace these with guessed rectangular hitboxes.

## Port blockers still requiring source/resource extraction

- The actual `FrmDlg.DLogin`, `DNewAccount`, and `DChgPw` control declarations and their WIL library/frame bindings have not yet been extracted into the Android project.
- The original `WMainImages` frame dimensions and pixels (including frames 83–94 and the login button/control frames) must be read from the user's installed `/storage/emulated/0/mir2/Data/` resources and cross-checked against the Delphi references.
- The source expressions above are not sufficient to invent button rectangles: `TDControl` width/height and real hit areas can be assigned at runtime from the WIL frame or callback.
- The exact active `SCREENWIDTH`/`SCREENHEIGHT` runtime values and the screen-to-800×600 login-scene transform must be confirmed before implementing touch coordinates.

## Implementation rule

Until those resource/control bindings are extracted, keep the Android scene explicitly marked as bootstrap/not-yet-playable. Do not ship a fabricated login screen or claim login UI acceptance.
