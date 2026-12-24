package client

import "math"

// JoystickInput tracks one touch that has already been accepted by the
// caller's verified joystick hit region. Geometry is supplied by the caller;
// this type deliberately does not choose a screen anchor, hit rectangle, or
// radius. Coordinates must use the same logical screen space as the hit test.
type JoystickInput struct {
	touchID int
	centerX float64
	centerY float64
	radius  float64
	active  bool
}

// Begin captures a touch at a caller-supplied joystick center and measured
// active-base radius. It refuses invalid geometry and never steals a second
// touch while one is active.
func (j *JoystickInput) Begin(touchID int, centerX, centerY, radius float64) bool {
	if j == nil || j.active ||
		!finiteJoystickValue(centerX) || !finiteJoystickValue(centerY) ||
		!finiteJoystickValue(radius) || radius <= 0 {
		return false
	}
	j.touchID = touchID
	j.centerX = centerX
	j.centerY = centerY
	j.radius = radius
	j.active = true
	return true
}

// Update returns the current Delphi direction for the captured touch.
// A centered/dead-zone touch returns active=false without ending capture.
func (j *JoystickInput) Update(touchID int, x, y float64) (direction uint16, active bool) {
	if j == nil || !j.active || touchID != j.touchID ||
		!finiteJoystickValue(x) || !finiteJoystickValue(y) {
		return 0, false
	}
	return JoystickDirection(x-j.centerX, y-j.centerY, j.radius)
}

// End releases capture only for the touch that began the gesture.
func (j *JoystickInput) End(touchID int) bool {
	if j == nil || !j.active || touchID != j.touchID {
		return false
	}
	j.Cancel()
	return true
}

// Cancel unconditionally clears capture, for scene changes or focus loss.
func (j *JoystickInput) Cancel() {
	if j == nil {
		return
	}
	j.touchID = 0
	j.centerX = 0
	j.centerY = 0
	j.radius = 0
	j.active = false
}

// Captured reports whether a touch currently owns this joystick.
func (j *JoystickInput) Captured() bool {
	return j != nil && j.active
}

func finiteJoystickValue(value float64) bool {
	return !math.IsNaN(value) && !math.IsInf(value, 0)
}
