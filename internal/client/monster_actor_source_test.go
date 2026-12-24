package client

import "testing"

func TestDelphiMonsterStandFrameRace10(t *testing.T) {
	for appearance := uint16(0); appearance <= 9; appearance++ {
		for direction := 0; direction < 8; direction++ {
			for frame := 0; frame < 4; frame++ {
				got, ok := DelphiMonsterStandFrame(10, appearance, direction, frame)
				want := int(appearance)*280 + direction*8 + frame
				if !ok || got != want {
					t.Errorf("appearance=%d direction=%d frame=%d got=(%d,%v), want=(%d,true)",
						appearance, direction, frame, got, ok, want)
				}
			}
		}
	}
}

func TestDelphiMonsterStandFrameRejectsUnverifiedMappings(t *testing.T) {
	for _, tc := range []struct {
		race uint8
		appearance uint16
		direction int
	}{
		{9, 0, 0},
		{11, 0, 0},
		{10, 10, 0},
		{10, 0, -1},
	} {
		if frame, ok := DelphiMonsterStandFrame(tc.race, tc.appearance, tc.direction, 0); ok {
			t.Errorf("unsupported race=%d appearance=%d direction=%d returned frame %d", tc.race, tc.appearance, tc.direction, frame)
		}
	}
	if got, ok := DelphiMonsterStandFrame(10, 2, 8, 0); !ok || got != 560 {
		t.Fatalf("direction 8 should wrap to direction 0: got=(%d,%v), want=(560,true)", got, ok)
	}
	if got, ok := DelphiMonsterStandFrame(10, 2, 0, 9); !ok || got != 560 {
		t.Fatalf("default frame outside range should reset to zero: got=(%d,%v), want=(560,true)", got, ok)
	}
}
