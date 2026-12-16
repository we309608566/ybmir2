# Mir2 Android logical canvas contract

- The only authoritative UI/gameplay coordinate space is 640x480 logical units.
- Android surface dimensions and MotionEvent coordinates are physical pixels.
- CanvasViewport owns both forward and inverse transforms, including centered aspect-fit letterboxing.
- UI anchors and hit rectangles are stored in logical units. Rendering and hit testing must use the same transform.
- Camera transforms world coordinates into logical coordinates only. Camera must never be applied to UI/Overlay.
- Never compensate for a transform defect by editing individual button coordinates.

Step order: viewport/camera tests -> four render passes -> UI overlay/hit regions -> original login-to-BiQi flow.
