package server

import (
	"testing"

	"github.com/guozi9999/marfago/internal/protocol"
)

func TestMovementActionIntervalMirrorsDelphiWeightLevels(t *testing.T) {
	tests := []struct {
		name string
		ability protocol.Ability
		speed int64
		want int64
	}{
		{name: "normal", ability: protocol.Ability{MaxWeight: 100, MaxWearWeight: 100}, speed: 100, want: 100},
		{name: "two inventory weight levels", ability: protocol.Ability{Weight: 250, MaxWeight: 100, MaxWearWeight: 100}, speed: 100, want: 300},
		{name: "inventory and equipment weight", ability: protocol.Ability{Weight: 250, MaxWeight: 100, WearWeight: 150, MaxWearWeight: 100}, speed: 100, want: 400},
		{name: "global movement speed", ability: protocol.Ability{MaxWeight: 100, MaxWearWeight: 100}, speed: 200, want: 50},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if got := movementActionInterval(100, tt.ability, tt.speed); got != tt.want {
				t.Fatalf("movementActionInterval() = %d, want %d", got, tt.want)
			}
		})
	}
}

func TestPlayerHitActionIntervalMirrorsDelphiCanNextHit(t *testing.T) {
	tests := []struct {
		name string
		base int64
		level uint16
		hitSpeed int
		handWeight, maxHandWeight uint16
		attackSpeed int64
		want int64
	}{
		{name: "level reduction", base: 1400, level: 10, attackSpeed: 100, want: 1260},
		{name: "equipment hit speed", base: 1400, level: 10, hitSpeed: 2, attackSpeed: 100, want: 1140},
		{name: "hand weight penalty", base: 1400, level: 10, hitSpeed: 2, handWeight: 31, maxHandWeight: 30, attackSpeed: 100, want: 2640},
		{name: "global attack speed", base: 1400, level: 10, hitSpeed: 2, attackSpeed: 200, want: 570},
		{name: "negative equipment hit speed", base: 1400, hitSpeed: -3, attackSpeed: 100, want: 1580},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			got := playerHitActionInterval(tt.base, tt.level, tt.hitSpeed, tt.handWeight, tt.maxHandWeight, tt.attackSpeed)
			if got != tt.want {
				t.Fatalf("playerHitActionInterval() = %d, want %d", got, tt.want)
			}
		})
	}
}

func TestPlayerHitActionIntervalClampsAtZero(t *testing.T) {
	for _, speed := range []int64{100, 200} {
		if got := playerHitActionInterval(100, 99, 20, 0, 0, speed); got != 0 {
			t.Fatalf("playerHitActionInterval(speed=%d) = %d, want 0", speed, got)
		}
	}
}
