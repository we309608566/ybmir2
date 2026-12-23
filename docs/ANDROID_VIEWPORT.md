# Android viewport and input-coordinate contract

The client has distinct original logical scene spaces:

- Login, server-selection, and character-selection use the centered 800×600 scene area verified in the pinned Delphi client source (`IntroScn.pas`, `TLoginScene.PlayScene`).
- Gameplay uses the 800×445 object-surface baseline recorded for the project.

The Ebitengine host selects the 800×600 pre-game scene size until the controller reaches `InGame`, then switches to 800×445. Android view dimensions are runtime values and must never be substituted for logical game coordinates.

The platform-independent viewport package calculates a centered, aspect-preserving fit transform. Touch coordinates arriving in Android view pixels must pass through `ViewToLogical` for the active scene before any game control hit test. Points in letterbox bars are rejected. Drawing and hit testing therefore share the same scale and offsets.

This transform does not define or invent any Delphi control anchor, WIL sprite origin, frame dimensions, or hot rectangle. Those values remain sourced from the original client/resource evidence and are applied only after conversion to the active scene's logical coordinates.
