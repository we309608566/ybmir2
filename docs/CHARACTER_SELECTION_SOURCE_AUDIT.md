# Character selection source audit

## Authority

- Repository: `lzxsz/MIR2`
- Commit: `98711dad31567d9a7e272956f6c5a2487000848`
- Client source root: `GameOfMir/MirClient/`
- Sources inspected: `FState.pas` and `IntroScn.pas`.

## Scene controls

`FState.pas` initializes the character-selection window to the full 800x600 scene. Active controls are:

| Control | WIL frame | Scene-local anchor |
|---|---:|---:|
| Left character select | 66 | (133, 453) |
| Right character select | 67 | (685, 454) |
| Start | 68 | (385, 456) |
| Create character | 69 | (348, 486) |
| Delete character | 70 | (347, 506) |
| Exit | 72 | (379, 547) |

Frame 71 (credits) is commented out and is not an active control. The anchor expressions include the centering offset `(SCREENWIDTH-800)/2`, `(SCREENHEIGHT-600)/2`; these evaluate to zero in the pinned 800x600 mode. Frame dimensions and transparent hit pixels must come from the installed WIL resources.

## Control dispatch

`TFrmDlg.DscSelect1Click` dispatches the sender to the corresponding `TSelectChrScene` method:

- `DscSelect1` -> `SelChrSelect1Click`
- `DscSelect2` -> `SelChrSelect2Click`
- `DscStart` -> `SelChrStartClick`
- `DscNewChr` -> `SelChrNewChrClick`
- `DscEraseChr` -> `SelChrEraseChrClick`
- `DscExit` -> `SelChrExitClick`

## Verified behavior

### Select left/right

Each selection handler only acts when its corresponding slot is valid and not already selected. It calls `FrmMain.SelectChr(ChrArr[n].UserChr.Name)`, marks that slot selected and the other slot unselected, resets the selected character's unfreezing/animation/effect counters and timestamps, then plays the meltstone sound.

The selection buttons therefore do not themselves submit the final game-entry request. They update the locally selected character presentation/state.

### Start

`SelChrStartClick` resolves the name from the valid selected slot. If a name exists and no fade-in/fade-out is active, it starts the fast fade-out (fade index 29) and calls `FrmMain.SendSelChr(chrname)`. If no valid selected character exists, it displays the original create-character prompt instead.

The Android controller's `SelectCharacter(name)` is the game-entry protocol operation and must be invoked only from the Start action, not from the left/right slot-selection actions.

### Create

`SelChrNewChrClick` calls `MakeNewChar(0)` when slot 0 is invalid; otherwise it calls `MakeNewChar(1)` when slot 1 is invalid. If both slots are valid, it displays the original two-character account limit message. Creation UI and its hair/job/sex selection must be ported from the original create-character dialog before sending a create request.

### Delete

`SelChrEraseChrClick` chooses the currently selected valid slot (slot 0 is the initial fallback in the source), then requires the slot to be valid, not frozen, and to have a non-empty name. It displays a confirmation dialog with Yes/No/Cancel. Only an affirmative result calls `FrmMain.SendDelChr(chrname)`.

An Android implementation must not delete immediately on the first tap; it needs the source-equivalent confirmation state and must respect the frozen/valid slot conditions.

### Exit

`SelChrExitClick` calls `FrmMain.Close()`. Android must finish the host Activity (and shut down the embedded runtime safely); simply hiding the scene is not equivalent.

## Porting constraints

- Keep selection state separate from the final `SelectCharacter` / `CM_SELCHR` action.
- Use server-provided character slot validity, names, and frozen state; do not fabricate character entries.
- Use the source control frames and anchors above, with runtime dimensions and alpha hit tests from WIL.
- Do not implement create/delete as immediate button shortcuts; both require their original sub-dialog/confirmation flows.
- The Android Activity currently owns the game view and embedded runtime, but no Go-to-Activity close callback is wired yet. Exit behavior remains pending.
- No character-selection interaction is considered accepted until the original resource frames decode on-device and the source-equivalent state transitions are exercised.
