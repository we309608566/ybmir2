# Mobile UI Asset Availability Audit

## Legend/Mir2 reference repository

Repository: `javaear/cocos2dx_LegendOfMir_pc_mobile`
Inspected tree: `34fb04109b43b8e57e53bc8d9f89ffa9d286bebc`

The recursive Git tree contains 908 entries. A scan for common committed UI/image formats (`.png`, `.jpg`, `.jpeg`, `.webp`, `.plist`, `.ccb`, `.csb`, `.atlas`, `.fnt`) found no image or UI asset files; the only matching extension was `res/config.json`.

The code tree includes `GCCenter/control/JoyTick.lua` and `cocos/controller/ControllerConstants.lua`, but those sources do not provide the joystick artwork, active-base dimensions, anchor, or touch rectangle required to reproduce a fixed virtual stick.

## cjlaaa/mir2 reference repository

Repository: `cjlaaa/mir2`
Inspected tree: current `HEAD` at audit time.

The tree contains the generic `Client/MirControls` control library, but no filename or resource-tree evidence for a fixed virtual joystick control or its mobile layout was found by searching joystick, stick, move, touch, pad, and related UI terms.

## Consequence for ybmir2

Do not infer a fixed joystick position or radius from these repositories. The current ybmir2 helper deliberately accepts a measured base radius and offset; its caller still needs a verified UI layout or an explicitly approved interaction design. Until such evidence exists, leave the game map's existing touch area and control hitboxes unchanged.
