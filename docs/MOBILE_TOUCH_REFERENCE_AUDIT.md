# Mobile Touch Reference Audit

## Repositories inspected

- `javaear/cocos2dx_LegendOfMir_pc_mobile`
- `cjlaaa/mir2`

## Findings

### Cocos2d-x Legend/Mir2 reference

The repository contains:
- `GCCenter/control/JoyTick.lua`
- `GCCenter/cocos/controller/ControllerConstants.lua`

`JoyTick.lua` implements map-tap target movement, drag-to-update-target, actor selection/autofight, and ending movement on touch release. Its `updatePlayerMove` computes the direction toward the selected map tile and chooses walk/run based on obstacle checks and distance. It is not a fixed virtual-stick widget implementation: the file creates inventory/status controls and handles map touches, but does not define a joystick base/knob sprite, fixed joystick hit rectangle, or screen anchor.

`ControllerConstants.lua` only defines generic game-controller key identifiers, including left/right joystick axes and D-pad keys. These constants do not define touch UI geometry or joystick artwork.

### cjlaaa/mir2 reference

The inspected tree exposes `Client/MirControls` generic UI controls, but the searched paths did not identify a virtual-stick control implementation or a reliable touch joystick layout.

## Implementation boundary

The Go client now has a tested Delphi-direction mapper in `internal/client/joystick.go`:
- eight directions use the Delphi 0..7 ordering;
- the dead zone is 25% of a caller-supplied measured base radius;
- invalid coordinates/radii are rejected.

No joystick position, radius, or hitbox is hard-coded. The inspected mobile reference code does not provide those values. Integrating an on-screen stick into `Game.Update` without the actual target UI sprite/layout source would risk overlapping map taps and other controls, so the visual hit region remains unimplemented pending verified asset/layout evidence.

The existing gameplay controller exposes `Controller.Move(direction, running)`, which derives the destination from the latest server-confirmed player tile and queues the corresponding protocol message. Server movement updates remain authoritative; joystick input must not update the local tile optimistically.
