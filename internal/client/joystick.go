package client

import "math"

const joystickDeadZoneRatio = 0.25

// JoystickDirection maps a touch offset from the stick's center to the
// Delphi eight-direction index. baseRadius is the measured radius of the
// joystick's active base, not a hard-coded screen coordinate. The dead zone
// is 25% of that radius. A false result means the stick is centered.
func JoystickDirection(dx, dy, baseRadius float64) (uint16, bool) {
	if baseRadius <= 0 || math.IsNaN(baseRadius) || math.IsInf(baseRadius, 0) ||
		math.IsNaN(dx) || math.IsNaN(dy) || math.IsInf(dx, 0) || math.IsInf(dy, 0) {
		return 0, false
	}
	if math.Hypot(dx, dy) < baseRadius*joystickDeadZoneRatio {
		return 0, false
	}

	// Screen coordinates grow downward; Delphi direction 0 is up.
	angle := math.Atan2(dx, -dy)
	if angle < 0 {
		angle += 2 * math.Pi
	}
	sector := int(math.Floor((angle+math.Pi/8)/(math.Pi/4))) % 8
	return uint16(sector), true
}
