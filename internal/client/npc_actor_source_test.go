package client

import "testing"

func TestDelphiNpcActorStandFrame(t *testing.T) {
	cases := []struct {
		appearance uint16
		offset int
		start int
	}{
		{23, 1380, 0},
		{24, 1470, 30},
		{25, 1530, 30},
		{26, 1620, 0},
		{27, 1650, 30},
		{28, 1740, 0},
		{29, 1800, 0},
		{30, 1860, 0},
		{31, 1920, 0},
		{32, 1950, 30},
	}
	for _, tc := range cases {
		for direction := 0; direction < 3; direction++ {
			for defaultFrame := 0; defaultFrame < 4; defaultFrame++ {
				got, ok := DelphiNpcActorStandFrame(50, tc.appearance, direction, defaultFrame)
				want := tc.offset + tc.start + direction*10 + defaultFrame
				if !ok || got != want {
					t.Errorf("appearance=%d direction=%d frame=%d got=(%d,%v), want=(%d,true)",
						tc.appearance, direction, defaultFrame, got, ok, want)
				}
			}
		}
	}
}

func TestDelphiNpcActorStandFrameRejectsUnverifiedMappings(t *testing.T) {
	for _, tc := range []struct {
		race uint8
		appearance uint16
		direction int
	}{
		{0, 23, 0},
		{50, 22, 0},
		{50, 33, 0}, // has a separate effect path; not part of this idle-only subset
		{50, 23, -1},
	} {
		if frame, ok := DelphiNpcActorStandFrame(tc.race, tc.appearance, tc.direction, 0); ok {
			t.Errorf("unsupported race=%d appearance=%d direction=%d returned frame %d", tc.race, tc.appearance, tc.direction, frame)
		}
	}
	if got, ok := DelphiNpcActorStandFrame(50, 23, 3, 0); !ok || got != 1380 {
		t.Fatalf("direction 3 should wrap to Delphi direction 0: got=(%d,%v), want=(1380,true)", got, ok)
	}
	if got, ok := DelphiNpcActorStandFrame(50, 23, 0, 9); !ok || got != 1380 {
		t.Fatalf("default frame outside range should reset to zero: got=(%d,%v), want=(1380,true)", got, ok)
	}
}
