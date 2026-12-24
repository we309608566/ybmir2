package client

import (
	"math"
	"testing"
)

func TestJoystickDirectionEightWay(t *testing.T) {
	tests := []struct {
		name string
		dx, dy float64
		want uint16
	}{
		{"up", 0, -80, 0},
		{"up-right", 80, -80, 1},
		{"right", 80, 0, 2},
		{"down-right", 80, 80, 3},
		{"down", 0, 80, 4},
		{"down-left", -80, 80, 5},
		{"left", -80, 0, 6},
		{"up-left", -80, -80, 7},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			got, active := JoystickDirection(tt.dx, tt.dy, 100)
			if !active || got != tt.want {
				t.Fatalf("JoystickDirection(%v,%v): got (%d,%v), want (%d,true)", tt.dx, tt.dy, got, active, tt.want)
			}
		})
	}
}

func TestJoystickDirectionDeadZone(t *testing.T) {
	if got, active := JoystickDirection(24, 0, 100); active || got != 0 {
		t.Fatalf("inside dead zone: got (%d,%v), want (0,false)", got, active)
	}
	if got, active := JoystickDirection(25, 0, 100); !active || got != 2 {
		t.Fatalf("on dead-zone edge: got (%d,%v), want (2,true)", got, active)
	}
}

func TestJoystickDirectionRejectsInvalidRadiusAndCoordinates(t *testing.T) {
	tests := []struct{name string; dx,dy,radius float64}{
		{"zero radius", 1, 1, 0},
		{"negative radius", 1, 1, -1},
		{"nan radius", 1, 1, math.NaN()},
		{"infinite radius", 1, 1, math.Inf(1)},
		{"nan offset", math.NaN(), 1, 100},
		{"infinite offset", 1, math.Inf(1), 100},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if got, active := JoystickDirection(tt.dx, tt.dy, tt.radius); active || got != 0 {
				t.Fatalf("got (%d,%v), want (0,false)", got, active)
			}
		})
	}
}
