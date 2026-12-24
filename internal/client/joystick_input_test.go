package client

import (
	"math"
	"testing"
)

func TestJoystickInputCapturesOneTouchAndMapsDirection(t *testing.T) {
	var stick JoystickInput
	if !stick.Begin(7, 120, 240, 80) {
		t.Fatal("valid touch should begin")
	}
	if !stick.Captured() {
		t.Fatal("touch should be captured")
	}
	if stick.Begin(8, 10, 10, 50) {
		t.Fatal("second touch must not steal capture")
	}
	if direction, active := stick.Update(8, 200, 240); active || direction != 0 {
		t.Fatalf("other touch update = (%d,%v), want (0,false)", direction, active)
	}
	if direction, active := stick.Update(7, 120, 320); !active || direction != 4 {
		t.Fatalf("down update = (%d,%v), want (4,true)", direction, active)
	}
}

func TestJoystickInputDirectionChangesDuringCapturedGesture(t *testing.T) {
	var stick JoystickInput
	if !stick.Begin(2, 200, 200, 100) {
		t.Fatal("valid touch should begin")
	}
	if direction, active := stick.Update(2, 280, 120); !active || direction != 1 {
		t.Fatalf("up-right update = (%d,%v), want (1,true)", direction, active)
	}
	if direction, active := stick.Update(2, 300, 200); !active || direction != 2 {
		t.Fatalf("right update = (%d,%v), want (2,true)", direction, active)
	}
	if !stick.Captured() {
		t.Fatal("direction change must retain captured touch")
	}
}

func TestJoystickInputDeadZoneDoesNotEndCapture(t *testing.T) {
	var stick JoystickInput
	if !stick.Begin(1, 100, 100, 100) {
		t.Fatal("valid touch should begin")
	}
	if direction, active := stick.Update(1, 110, 100); active || direction != 0 {
		t.Fatalf("dead-zone update = (%d,%v), want (0,false)", direction, active)
	}
	if !stick.Captured() {
		t.Fatal("dead-zone sample must retain touch capture")
	}
}

func TestJoystickInputEndAndCancel(t *testing.T) {
	var stick JoystickInput
	if !stick.Begin(3, 0, 0, 40) {
		t.Fatal("valid touch should begin")
	}
	if stick.End(4) {
		t.Fatal("unrelated touch must not end capture")
	}
	if !stick.End(3) || stick.Captured() {
		t.Fatal("captured touch should end and clear state")
	}
	if !stick.Begin(5, 0, 0, 40) {
		t.Fatal("touch should be reusable after end")
	}
	stick.Cancel()
	if stick.Captured() {
		t.Fatal("cancel should clear capture")
	}
}

func TestJoystickInputRejectsInvalidGeometryAndSamples(t *testing.T) {
	tests := []struct {
		name string
		x, y, radius float64
	}{
		{"nan center", math.NaN(), 0, 10},
		{"infinite center", 0, math.Inf(1), 10},
		{"zero radius", 0, 0, 0},
		{"negative radius", 0, 0, -1},
		{"nan radius", 0, 0, math.NaN()},
		{"infinite radius", 0, 0, math.Inf(1)},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			var stick JoystickInput
			if stick.Begin(1, tt.x, tt.y, tt.radius) {
				t.Fatal("invalid geometry must be rejected")
			}
		})
	}
	var stick JoystickInput
	if !stick.Begin(1, 0, 0, 10) {
		t.Fatal("valid touch should begin")
	}
	if direction, active := stick.Update(1, math.NaN(), 1); active || direction != 0 {
		t.Fatalf("invalid sample = (%d,%v), want (0,false)", direction, active)
	}
}
