# Pre-game UI resource bindings

The Android scene layer now asks the local WZL frame store for the original UI frames. It does not bundle, download, or modify the resources.

| Screen element | Library | Frame | Behavior |
|---|---|---:|---|
| Login gate background | `ChrSel` | 22 | Falls back to frame 0 if frame 22 is absent |
| Login button | `Prguse` | 60 | Text button fallback if missing |
| Registration button | `Prguse` | 61 | Opens account-registration dialog |
| Change-password button | `Prguse` | 50 | Opens old/new password dialog |
| Server-select slab | `Prguse2` | 256 | Falls back to `ui3` frame 0 |
| Server-select button | `Prguse2` | 286 | Text button fallback if missing |
| Character-select background | `ChrSel` | 0 | Original character-select stone gate backdrop |
| Character-select start button | `Prguse` | 68 | Text button fallback if missing |
| Character-create button | `Prguse` | 69 | Opens the in-scene create modal |
| Character-create panel | `Prguse` | 73 | Modal drawn over character-select scene |
| Warrior / mage / taoist | `Prguse` | 74 / 75 / 76 | Class selection |
| Male / female | `Prguse` | 77 / 78 | Gender selection |
| Create-character confirm | `Prguse` | 81 | Confirms the selected class and gender before entering the name |
| Character-delete button | `Prguse` | 70 | Opens deletion confirmation |
| Default character preview | `ChrSel` | 60 | Preview only; selected character appearance still needs server appearance fields |
| In-game controlled actor | `Hum` | 0–7 | Provisional eight-way idle-facing frames; full walk/run action animation still requires appearance and action-table data |

The login account and password fields are editable through the native credential dialog; both are prefilled with `123456`. Tapping either field opens the editor. The login button itself retains the default prefilled login path.

Frame bindings are exact-library lookups. If a requested library/frame is absent, the scene uses its simple fallback drawing rather than substituting a same-numbered frame from an unrelated library.
