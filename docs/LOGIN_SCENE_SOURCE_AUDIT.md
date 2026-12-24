# Delphi login scene source audit

This note records source-verified facts for the login-scene port. It deliberately does not define replacement artwork, guessed button rectangles, or a new mobile layout.

## Authority

- Repository: `lzxsz/MIR2`
- Commit: `98711dad31567d9a7e272956f6c5a2487000848`
- Authoritative client source root: `GameOfMir/MirClient/`
- `Share.pas` selects `SWH=SWH800`, `SCREENWIDTH=800`, `SCREENHEIGHT=600`, and `CUSTOMLIBFILE=0`.
- Therefore the active main-image resources are `Data/Prguse.wil` and `Data/Prguse2.wil`; the active character-selection image is `Data/ChrSel.wil`. The custom-library branch (`CUSTOMLIBFILE=1`) instead points the main image libraries to `Graphics/FrmMain/Main.wil` and `Main2.wil`. The pinned source uses the default Data paths.

The older `GameOfMir/Client/` tree is not used as the authority for this port. Its login-field dimensions/positions differ from the `MirClient` source.

## Confirmed scene geometry and login edit controls

Source: `GameOfMir/MirClient/IntroScn.pas`.

- `TLoginScene.PlayScene` draws the 800×600 login scene centered at `((SCREENWIDTH - 800) div 2, (SCREENHEIGHT - 600) div 2)`.
- The pinned source has `CUSTOMLIBFILE=0`, so the active background uses `g_WChrSelImages.Images[102-80]` (frame 22). The alternate `CUSTOMLIBFILE=1` branch uses `g_WMainImages.Images[83]`.
- The opening animation uses `g_WMainImages.Images[m_nCurFrame + 84]` in the custom-library branch; the alternate branch uses `g_WChrSelImages.Images[103 + m_nCurFrame - 80]`.
- The scene starts the opening animation at frame counter 0, maximum 10; the source advances it on its timer and changes to character selection after the fade.
- Login account edit control: `Left = SCREENWIDTH div 2 - 50`, `Top = SCREENHEIGHT div 2 - 42`, `Width = 112`, `Height = 16`, `MaxLength = 14`.
- Login password edit control: `Left = SCREENWIDTH div 2 - 50`, `Top = SCREENHEIGHT div 2 - 10`, `Width = 112`, `Height = 16`, `MaxLength = 10`, password mask `*`.
- Both are ordinary Delphi `TEdit` children of `FrmMain`, initially hidden and shown/focused when the login scene first opens.

## Confirmed dialog artwork and control anchors

Source: `GameOfMir/MirClient/FState.pas`, `TFrmDlg.Initialize`.

- Login dialog background: `WMainImages[60]`, centered using that frame's runtime width and height.
- New-account button: `WMainImages[61]`, dialog-local anchor `(25, 207)` (the source applies the pressed-state +1 offset).
- Login/submit button: `WMainImages[62]`, dialog-local anchor `(169, 163)`.
- Change-password button: `WMainImages[53]`, dialog-local anchor `(130, 207)`.
- Close button: `WMainImages[64]`, dialog-local anchor `(252, 28)`.
- New-account dialog background: `WMainImages[63]`; submit button frame 62 at `(158, 416)`; cancel button frame 52 at `(446, 419)`; close frame 64 at `(587, 33)`.
- Change-password dialog background: `WMainImages[50]`; confirm frame 81 at `(181, 253)`; cancel frame 52 at `(276, 252)`.
- Server-selection dialog uses frame 160 in the non-English branch and frame 256 in the English branch. In the English branch the close control is frame 64 at `(245, 31)`; server entries use the second main-image library for frame 2 at `(65, 100)`, and main-image frame 79 at y positions 145, 190, 235, 280, and 325. The first entry library and localized branch are compile/runtime conditional and must be respected.
- Character-selection button frames are 66–72; their anchors are relative to the centered 800×600 scene (see `TFrmDlg.Initialize` lines 921–953).

These are source-authored anchors, not final hit rectangles. Each `SetImgIndex` binds a frame whose actual width/height and transparent-pixel hit area must be obtained from the matching on-device WIL/WIX files. The dialog window itself is centered using the selected frame's actual dimensions.

Important: the 800×600 login scene geometry is distinct from the project's 800×445 gameplay object-surface baseline. Do not place login fields into an 800×445 canvas by assumption. The active runtime `SCREENWIDTH`/`SCREENHEIGHT` values and exact Android screen-to-800×600 transform still need verification.

## Confirmed login state and protocol actions

Source: `GameOfMir/MirClient/IntroScn.pas` and `ClMain.pas`.

- Login, new-account, change-password, and close-all are distinct login states.
- Login state shows `FrmDlg.DLogin`; new-account state shows `FrmDlg.DNewAccount`; change-password state shows `FrmDlg.DChgPw`.
- Pressing Enter in the password field sends login only when both account and password are non-empty.
- `TfrmMain.SendLogin` sends `CM_IDPASSWORD` with encoded payload `uid + '/' + passwd`.
- `SendSelectServer` sends `CM_SELECTSERVER` with the selected server name.
- New-account registration uses `CM_ADDNEWUSER` plus binary `TUserEntry` and `TUserEntryAdd` structures; it is not a generic username/password form.
- Password change uses `CM_CHANGEPASSWORD` with fields separated by tab characters.

## Confirmed WIL draw-origin and character-selection anchors

Source: `GameOfMir/MirClient/DWinCtl.pas`, `FState.pas`, and `IntroScn.pas`.

- `TDControl.SetImgIndex` assigns the control's runtime `Width` and `Height` from the selected WIL frame's surface.
- `TDControl.DirectPaint` draws the frame at `SurfaceX(Left), SurfaceY(Top)` and then paints visible children. The control draw origin is therefore its top-left anchor; the WIL HotX/HotY values are not added by this control path.
- Login background frame `WChrSelImages[22]` is drawn at `((SCREENWIDTH-800)/2, (SCREENHEIGHT-600)/2)`; with the pinned 800×600 mode this is scene origin (0,0).
- Login dialog frame `WMainImages[60]` is centered using its actual WIL width/height. Its child button anchors are relative to the dialog's top-left.
- Character-selection background frame `WMainImages[65]` is centered using its actual WIL width/height.
- Character-selection buttons use frames 66, 67, 68, 69, 70, and 72 at scene-local anchors (133,453), (685,454), (385,456), (348,486), (347,506), and (379,547). Frame 71 is commented out in the pinned source and is not an active button.

The Android renderer may now use top-left WIL frame placement for these specific Delphi control/background paths. HotX/HotY remain exposed as metadata for other sprite types and must not be applied to these UI controls.

## Confirmed TDControl hit testing

Source: `GameOfMir/MirClient/DWinCtl.pas`.

- `TDControl.InRange` first checks the control's current `Left`, `Top`, `Width`, and `Height`.
- If `FOnInRealArea` exists, that callback decides the precise hit result; otherwise, when a `WLib` is attached, the pixel at the control-local coordinate is tested and values `<= 0` are treated as transparent/non-hit.
- `TDControl.MouseDown` checks child controls in reverse order before the parent.
- `TDButton.MouseUp` triggers click only when the release coordinate remains in range.

Therefore, a mobile port must preserve both the rectangular bounds and the original per-pixel/real-area callback where present. It must not replace these with guessed rectangular hitboxes.

## Port blockers still requiring source/resource extraction

- The Delphi declarations and frame bindings for login, registration, password-change, server-selection, and character-selection controls are now extracted as source evidence, but they have not yet been ported into Android.
- The original `WMainImages`, `WMain2Images`, and `WChrSelImages` frame dimensions and pixels must be read from the user's installed `/storage/emulated/0/mir2/Data/` resources and cross-checked against these source references.
- The source-authored anchors are not sufficient to invent button rectangles: `TDControl` width/height are populated from the bound WIL frame, and precise hit results may also depend on a callback or transparent-pixel test.
- The exact active `SCREENWIDTH`/`SCREENHEIGHT` runtime values and the screen-to-800×600 login-scene transform must be confirmed before implementing touch coordinates.

## Implementation rule

Until those resource/control bindings are extracted, keep the Android scene explicitly marked as bootstrap/not-yet-playable. Do not ship a fabricated login screen or claim login UI acceptance.


## Server-selection text and actions: additional pinned-source extraction

Additional authority checked: `GameOfMir/MirClient/FState.pas` and `FState.dfm` at the same pinned commit.

- The active English server-selection window uses `DSelServerDlg`; its close control is `DSSrvClose`, with `OnClick = DSSrvCloseClick`.
- `DSServer1` through `DSServer6` are separate `TDButton` children. Their `OnClick` handlers all point to `DSServer1Click`; the handler maps the sender to the corresponding zero-based entry in `g_ServerList`, sends that exact selected name through `FrmMain.SendSelectServer`, hides the dialog, and sets `g_sServerName` and `g_sServerMiniName`.
- The server row's displayed text is not the DFM caption ("OK"). The active `DMsgDlgOkDirectPaint` callback obtains `g_ServerList.Strings[index]` for the corresponding named button and draws that string centered in the currently selected WIL button frame.
- The active label style in `DMsgDlgOkDirectPaint` is transparent background, 12-point bold, pale yellow `TColor($80FFFF)`, with black outline/shadow through `BoldTextOut`. When the button is pressed, the text origin is offset by (+2,+2); otherwise it is centered without that offset. A status suffix/color switch exists in a commented-out block and is not active.
- The source callback paints the button frame first, choosing `FaceIndex` or `FaceIndex+1` according to `Downed`, then paints the centered server name. The server text therefore needs the actual decoded button-frame dimensions to calculate its center.
- `DSelServerDlgDirectPaint` itself is empty; this does not mean the server rows have no text. Their text is drawn by each row button's `DMsgDlgOkDirectPaint` callback.
- `DSSrvCloseClick` hides `DSelServerDlg` and calls `FrmMain.Close`. The Android port must map this to a real host/activity close operation; merely hiding the selection dialog or changing a client-flow state is not equivalent.
- The non-English legacy branch has a different `DEngServer1Click` behavior, selecting the fixed name `DragonServer`; it must not be mixed into the dynamic `g_ServerList` branch.

The current Android renderer has source-grounded row sprites, positions, and touch selection, but does not yet render the server-name overlay or implement the native close action. The overlay needs a font renderer capable of the server-name character set and the source's bold 12-point centered style; substituting an ASCII-only debug font would not be faithful.
