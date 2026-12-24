package client

import (
	"testing"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

func TestDelphiNpcActorStandFrame(t *testing.T) {
	cases := []struct {
		appearance uint16
		offset int
		start int
		stride int
	}{
		{23, 1380, 0, 10},
		{24, 1470, 30, 10},
		{25, 1530, 30, 10},
		{26, 1620, 0, 10},
		{27, 1650, 30, 10},
		{28, 1740, 0, 10},
		{29, 1800, 0, 10},
		{30, 1860, 0, 10},
		{31, 1920, 0, 10},
		{32, 1950, 30, 10},
		{33, 2040, 0, 10},
		{34, 2100, 0, 10},
		{35, 2160, 0, 10},
		{36, 2220, 0, 10},
		{37, 2280, 0, 10},
		{38, 2340, 0, 20},
		{39, 2400, 0, 20},
		{40, 2460, 0, 10},
		{41, 2520, 0, 10},
	}
	for _, tc := range cases {
		for direction := 0; direction < 3; direction++ {
			for defaultFrame := 0; defaultFrame < 4; defaultFrame++ {
				got, ok := DelphiNpcActorStandFrame(50, tc.appearance, direction, defaultFrame)
				stride := tc.stride
				if stride == 0 {
					stride = 10
				}
				want := tc.offset + tc.start + direction*stride + defaultFrame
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
		{50, 42, 0}, // effect-only/no-body NPC appearance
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

func TestDelphiNpcActorAttackAndStruckFrames(t *testing.T) {
	cases := []struct {
		appearance uint16
		offset int
		count int
		skip int
	}{
		{23, 1380, 20, 0}, // MA36
		{24, 1470, 4, 6},  // MA37
		{26, 1620, 10, 0}, // MA35
		{32, 1950, 4, 6},  // MA37
	}
	for _, tc := range cases {
		for direction := 0; direction < 3; direction++ {
			for frame := 0; frame < tc.count; frame++ {
				got, count, interval, ok := DelphiNpcActorActionFrame(50, tc.appearance, wire.SMHit, direction, frame)
				want := tc.offset + 30 + direction*(tc.count+tc.skip) + frame
				if !ok || got != want || count != tc.count || interval != 150 {
					t.Errorf("attack appearance=%d dir=%d frame=%d got=(%d,%d,%d,%v), want=(%d,%d,150,true)",
						tc.appearance, direction, frame, got, count, interval, ok, want, tc.count)
				}
			}
		}
	}
	for _, tc := range cases {
		for direction := 0; direction < 3; direction++ {
			got, count, interval, ok := DelphiNpcActorActionFrame(50, tc.appearance, wire.SMStruck, direction, 0)
			want := tc.offset + direction*10
			if !ok || got != want || count != 1 || interval != 0 {
				t.Errorf("struck appearance=%d dir=%d got=(%d,%d,%d,%v), want=(%d,1,0,true)",
					tc.appearance, direction, got, count, interval, ok, want)
			}
		}
	}
}

func TestDelphiNpcActorActionFrameRejectsUnsupportedActions(t *testing.T) {
	for _, action := range []uint16{wire.SMWalk, wire.SMDeath, wire.SMNowDeath} { // walk and the zero-frame MA35/36/37 death descriptors
		if frame, _, _, ok := DelphiNpcActorActionFrame(50, 23, action, 0, 0); ok {
			t.Errorf("unsupported NPC action %d returned frame %d", action, frame)
		}
	}
}

func TestDelphiNpcActorTurnAndAliveUseStandDescriptor(t *testing.T) {
	for _, action := range []uint16{wire.SMTurn, wire.SMAlive} {
		got, count, interval, ok := DelphiNpcActorActionFrame(50, 24, action, 2, 3)
		want := 1470 + 30 + 2*10 + 3
		if !ok || got != want || count != 4 || interval != 200 {
			t.Errorf("action=%d got=(%d,%d,%d,%v), want=(%d,4,200,true)", action, got, count, interval, ok, want)
		}
	}
}

func TestDelphiNpcActorAppearance33And34UseStandForHit(t *testing.T) {
	for _, tc := range []struct {
		appearance uint16
		offset int
	}{{33, 2040}, {34, 2100}} {
		for direction := 0; direction < 3; direction++ {
			for frame := 0; frame < 4; frame++ {
				got, count, interval, ok := DelphiNpcActorActionFrame(50, tc.appearance, wire.SMHit, direction, frame)
				want := tc.offset + direction*10 + frame
				if !ok || got != want || count != 4 || interval != 200 {
					t.Errorf("appearance=%d direction=%d frame=%d got=(%d,%d,%d,%v), want=(%d,4,200,true)",
						tc.appearance, direction, frame, got, count, interval, ok, want)
				}
			}
		}
		if frame, _, _, ok := DelphiNpcActorActionFrame(50, tc.appearance, wire.SMStruck, 0, 0); ok {
			t.Errorf("appearance=%d unexpectedly supports SM_STRUCK frame %d", tc.appearance, frame)
		}
	}
}

func TestDelphiNpcActorMA46StandUsesTwentyFrames(t *testing.T) {
	for _, tc := range []struct {
		appearance uint16
		offset int
	}{{38, 2340}, {39, 2400}} {
		for direction := 0; direction < 3; direction++ {
			for frame := 0; frame < 20; frame++ {
				got, count, interval, ok := DelphiNpcActorActionFrame(50, tc.appearance, wire.SMTurn, direction, frame)
				want := tc.offset + direction*20 + frame
				if !ok || got != want || count != 20 || interval != 100 {
					t.Errorf("appearance=%d direction=%d frame=%d got=(%d,%d,%d,%v), want=(%d,20,100,true)",
						tc.appearance, direction, frame, got, count, interval, ok, want)
				}
			}
		}
	}
}

func TestDelphiNpcActorMA41ActionsAreStandOnly(t *testing.T) {
	for _, appearance := range []uint16{35, 36, 37, 40, 41} {
		for _, action := range []uint16{wire.SMHit, wire.SMStruck, wire.SMWalk, wire.SMDeath, wire.SMNowDeath} {
			if frame, _, _, ok := DelphiNpcActorActionFrame(50, appearance, action, 0, 0); ok {
				t.Errorf("appearance=%d action=%d unexpectedly returned frame %d", appearance, action, frame)
			}
		}
	}
	for _, appearance := range []uint16{38, 39} {
		for _, action := range []uint16{wire.SMHit, wire.SMStruck, wire.SMWalk, wire.SMDeath, wire.SMNowDeath} {
			if frame, _, _, ok := DelphiNpcActorActionFrame(50, appearance, action, 0, 0); ok {
				t.Errorf("appearance=%d action=%d unexpectedly returned frame %d", appearance, action, frame)
			}
		}
	}
}
