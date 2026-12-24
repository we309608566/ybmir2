package client

import "testing"

func TestDelphiHumanActionFrame(t *testing.T) {
	stand := DelphiActionFrames{Start: 10, Frame: 8, Skip: 2}
	cases := []struct {
		name string
		direction, current int
		war, dead bool
		want int
	}{
		{"stand-frame", 3, 4, false, false, 44},
		{"stand-invalid-frame-resets", 3, 8, false, false, 40},
		{"war-mode", 3, 4, true, false, 40},
		{"death-last-frame", 3, 4, false, true, 47},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got, ok := DelphiHumanActionFrame(stand, tc.direction, tc.current, tc.war, tc.dead)
			if !ok || got != tc.want {
				t.Fatalf("DelphiHumanActionFrame() = (%d,%v), want (%d,true)", got, ok, tc.want)
			}
		})
	}
	if _, ok := DelphiHumanActionFrame(stand, 8, 0, false, false); ok {
		t.Fatal("direction 8 must be rejected")
	}
}

func TestDelphiBodyAssetFrame(t *testing.T) {
	base := DelphiBodyAssetFrame(4, 0, 23)
	if base.DynamicLibrary || base.FrameIndex != 2423 {
		t.Fatalf("base body frame = %+v", base)
	}
	dynamic := DelphiBodyAssetFrame(102, 0, 23)
	if !dynamic.DynamicLibrary || dynamic.LibraryIndex != 51 || dynamic.FrameIndex != 23 {
		t.Fatalf("dynamic body frame = %+v", dynamic)
	}
}

func TestDelphiWeaponAssetFrame(t *testing.T) {
	base := DelphiWeaponAssetFrame(8, 0, 17)
	if base.DynamicLibrary || base.FrameIndex != 4817 {
		t.Fatalf("base weapon frame = %+v", base)
	}
	dynamic := DelphiWeaponAssetFrame(202, 0, 17)
	if !dynamic.DynamicLibrary || dynamic.LibraryIndex != 101 || dynamic.FrameIndex != 17 {
		t.Fatalf("dynamic weapon frame = %+v", dynamic)
	}
}

func TestDelphiHairAssetFrame(t *testing.T) {
	// 3600 images = three hair sets per sex; hair feature 2 maps to
	// the second two-sex set, so sex 1 starts at 600*(4+1).
	got, ok := DelphiHairAssetFrame(2, 1, 19, 3600)
	if !ok || got.DynamicLibrary || got.FrameIndex != 3019 {
		t.Fatalf("hair frame = (%+v,%v)", got, ok)
	}
	if _, ok := DelphiHairAssetFrame(0, 0, 0, 3600); ok {
		t.Fatal("hair feature 0 must resolve to no hair")
	}
	featureOne, ok := DelphiHairAssetFrame(1, 0, 0, 3600)
	if !ok || featureOne.FrameIndex != 1200 {
		t.Fatalf("hair feature 1 frame = (%+v,%v)", featureOne, ok)
	}
	// Out-of-range hair features clamp to the final available set.
	clamped, ok := DelphiHairAssetFrame(99, 0, 7, 3600)
	if !ok || clamped.FrameIndex != 2407 {
		t.Fatalf("clamped hair frame = (%+v,%v)", clamped, ok)
	}
}


func TestDelphiHumanDrawOrder(t *testing.T) {
	behind := DelphiHumanDrawOrder(0, true, true, true, false)
	wantBehind := []DelphiHumanDrawPart{DelphiHumanWeaponBehind, DelphiHumanBody, DelphiHumanHair}
	if !equalHumanParts(behind, wantBehind) {
		t.Fatalf("behind weapon order = %v, want %v", behind, wantBehind)
	}
	front := DelphiHumanDrawOrder(1, true, true, true, false)
	wantFront := []DelphiHumanDrawPart{DelphiHumanBody, DelphiHumanHair, DelphiHumanWeaponFront}
	if !equalHumanParts(front, wantFront) {
		t.Fatalf("front weapon order = %v, want %v", front, wantFront)
	}
	hidden := DelphiHumanDrawOrder(1, true, true, true, true)
	wantHidden := []DelphiHumanDrawPart{DelphiHumanBody, DelphiHumanHair}
	if !equalHumanParts(hidden, wantHidden) {
		t.Fatalf("hidden weapon order = %v, want %v", hidden, wantHidden)
	}
}

func TestDelphiHumanPartOriginUsesIndependentAnchorAndShift(t *testing.T) {
	x, y := DelphiHumanPartOrigin(300, 180, -14, -28, 3, -2)
	if x != 289 || y != 150 {
		t.Fatalf("part origin = (%d,%d), want (289,150)", x, y)
	}
}

func equalHumanParts(a, b []DelphiHumanDrawPart) bool {
	if len(a) != len(b) {
		return false
	}
	for i := range a {
		if a[i] != b[i] {
			return false
		}
	}
	return true
}


func TestDelphiHumanWeaponOrderTable(t *testing.T) {
	for sex := 0; sex <= 1; sex++ {
		if got, ok := DelphiHumanWeaponOrder(sex, 0); !ok || got != 0 {
			t.Fatalf("sex %d frame 0 WORDER = (%d,%v), want (0,true)", sex, got, ok)
		}
		if got, ok := DelphiHumanWeaponOrder(sex, 8); !ok || got != 1 {
			t.Fatalf("sex %d frame 8 WORDER = (%d,%v), want (1,true)", sex, got, ok)
		}
	}
	if _, ok := DelphiHumanWeaponOrder(-1, 0); ok {
		t.Fatal("negative sex must be rejected")
	}
	if _, ok := DelphiHumanWeaponOrder(2, 0); ok {
		t.Fatal("sex above source table range must be rejected")
	}
	if _, ok := DelphiHumanWeaponOrder(0, DelphiHumanFrameCount); ok {
		t.Fatal("frame above source table range must be rejected")
	}
}

func TestDelphiHumanStandFrame(t *testing.T) {
	cases := []struct {
		direction, currentFrame, want int
	}{
		{0, 0, 0},
		{0, 3, 3},
		{1, 0, 8},
		{7, 2, 58},
		{7, 4, 56},
	}
	for _, tc := range cases {
		got, ok := DelphiHumanStandFrame(tc.direction, tc.currentFrame)
		if !ok || got != tc.want {
			t.Errorf("stand frame dir=%d current=%d = (%d,%v), want (%d,true)", tc.direction, tc.currentFrame, got, ok, tc.want)
		}
	}
	if _, ok := DelphiHumanStandFrame(8, 0); ok {
		t.Fatal("invalid direction must be rejected")
	}
}

func TestDelphiHumanWeaponVisible(t *testing.T) {
	cases := []struct {
		feature int
		hide bool
		want bool
	}{
		{0, false, false},
		{1, false, false},
		{2, false, true},
		{255, false, true},
		{2, true, false},
	}
	for _, tc := range cases {
		if got := DelphiHumanWeaponVisible(tc.feature, tc.hide); got != tc.want {
			t.Errorf("weapon visible feature=%d hide=%v = %v, want %v", tc.feature, tc.hide, got, tc.want)
		}
	}
}

func TestDelphiHumanActionForMessage(t *testing.T) {
	cases := []struct {
		ident uint16
		start, frames, skip, interval int
	}{
		{10, 0, 4, 4, 200}, {11, 64, 6, 2, 90}, {9, 64, 6, 2, 90},
		{13, 128, 6, 2, 120}, {5010, 128, 6, 2, 120}, {7, 128, 6, 2, 120}, {6, 128, 3, 5, 120},
		{5, 200, 6, 2, 85}, {8, 200, 6, 2, 85}, {14, 200, 6, 2, 85},
		{18, 200, 6, 2, 85}, {19, 200, 6, 2, 85}, {24, 200, 6, 2, 85},
		{25, 200, 6, 2, 85}, {26, 200, 6, 2, 85},
		{15, 264, 6, 2, 90}, {16, 328, 8, 0, 70}, {17, 392, 6, 2, 60},
		{12, 456, 2, 0, 300}, {31, 472, 3, 5, 70},
		{32, 536, 4, 4, 120}, {34, 536, 4, 4, 120},
	}
	for _, tc := range cases {
		action, interval, ok := DelphiHumanActionForMessage(tc.ident)
		if !ok || action.Start != tc.start || action.Frame != tc.frames || action.Skip != tc.skip || interval != tc.interval {
			t.Errorf("action ident=%d = (%+v,%d,%v), want start=%d frames=%d skip=%d interval=%d", tc.ident, action, interval, ok, tc.start, tc.frames, tc.skip, tc.interval)
		}
	}
	for _, ident := range []uint16{20, 21, 22, 27, 33, 5011, 999} {
		if _, _, ok := DelphiHumanActionForMessage(ident); ok {
			t.Errorf("unsupported action %d must not be guessed", ident)
		}
	}
}

func TestDelphiHumanActionFrameForState(t *testing.T) {
	cases := []struct {
		ident uint16
		direction, current, want int
	}{
		{0, 0, 2, 2},   // initial state resolves to standing
		{10, 3, 1, 25}, // direction 3, stand frame 1
		{11, 2, 4, 84}, // walk frame 4
		{9, 2, 0, 85}, // backstep begins at the walk descriptor's final frame
		{9, 2, 5, 80}, // backstep ends at the walk descriptor's first frame
		{14, 1, 5, 213}, // hit frame 5
		{31, 7, 2, 530}, // struck frame 2
		{32, 4, 0, 571}, // death resolves to terminal frame
		{34, 4, 0, 571}, // now-death also sets m_boDeath and resolves to terminal frame
	}
	for _, tc := range cases {
		got, _, ok := DelphiHumanActionFrameForState(tc.ident, tc.direction, tc.current)
		if !ok || got != tc.want {
			t.Errorf("state ident=%d dir=%d frame=%d = (%d,%v), want (%d,true)", tc.ident, tc.direction, tc.current, got, ok, tc.want)
		}
	}
	for _, ident := range []uint16{10, 11, 13, 5010, 7, 9, 14, 31, 32, 34} {
		if DelphiHumanActionLoops(ident) {
			t.Errorf("action %d must complete once and hold its final frame", ident)
		}
	}
}

func TestDelphiHumanRushAlternatesDescriptors(t *testing.T) {
	left := DelphiHumanRushAction(false)
	right := DelphiHumanRushAction(true)
	if left != (DelphiActionFrames{Start: 128, Frame: 3, Skip: 5}) {
		t.Fatalf("left rush = %+v", left)
	}
	if right != (DelphiActionFrames{Start: 131, Frame: 3, Skip: 5}) {
		t.Fatalf("right rush = %+v", right)
	}
	for direction := 0; direction < 8; direction++ {
		leftFrame, ok := DelphiHumanActionFrame(left, direction, 2, false, false)
		if !ok || leftFrame != 128+direction*8+2 {
			t.Fatalf("left rush dir=%d frame=%d ok=%v", direction, leftFrame, ok)
		}
		rightFrame, ok := DelphiHumanActionFrame(right, direction, 1, false, false)
		if !ok || rightFrame != 131+direction*8+1 {
			t.Fatalf("right rush dir=%d frame=%d ok=%v", direction, rightFrame, ok)
		}
	}
	if DelphiHumanActionLoops(6) {
		t.Fatal("SM_RUSH is a single server-triggered motion, not a looping idle action")
	}
}

func TestDelphiHumanMovementStepAndShift(t *testing.T) {
	steps := []struct {
		ident uint16
		step int
		reverse bool
	}{
		{11, 1, false}, {7, 1, false}, {9, 1, true}, {13, 2, false}, {5010, 3, false}, {6, 1, false},
	}
	for _, tc := range steps {
		step, reverse, ok := DelphiHumanMovementStep(tc.ident)
		if !ok || step != tc.step || reverse != tc.reverse {
			t.Errorf("movement ident=%d = (%d,%v,%v), want (%d,%v,true)", tc.ident, step, reverse, ok, tc.step, tc.reverse)
		}
	}
	if frames, ok := DelphiHumanMovementFrameCount(6); !ok || frames != 3 {
		t.Fatalf("SM_RUSH frame span = (%d,%v), want (3,true)", frames, ok)
	}
	if frames, ok := DelphiHumanMovementFrameCount(11); !ok || frames != 6 {
		t.Fatalf("SM_WALK frame span = (%d,%v), want (6,true)", frames, ok)
	}

	start, ok := DelphiHumanMovementShift(20, 30, 2, 1, 0, 6)
	if !ok || start.TileX != 19 || start.TileY != 30 || start.ShiftX != 0 || start.ShiftY != 0 {
		t.Fatalf("right-walk initial offset = %+v, ok=%v", start, ok)
	}
	middle, ok := DelphiHumanMovementShift(20, 30, 2, 1, 1, 6)
	if !ok || middle.TileX != 19 || middle.ShiftX != 16 || middle.ShiftY != 0 {
		t.Fatalf("right-walk second-frame offset = %+v, ok=%v", middle, ok)
	}
	end, ok := DelphiHumanMovementShift(20, 30, 2, 1, 5, 6)
	if !ok || end.TileX != 20 || end.TileY != 30 || end.ShiftX != 0 || end.ShiftY != 0 {
		t.Fatalf("right-walk terminal offset = %+v, ok=%v", end, ok)
	}
	runStart, ok := DelphiHumanMovementShift(20, 30, 2, 2, 0, 6)
	if !ok || runStart.TileX != 18 {
		t.Fatalf("run initial tile = %+v, ok=%v", runStart, ok)
	}
	// Rush uses the 3-frame ActRushLeft/Right span, not the 6-frame walk/run span.
	rushStart, ok := DelphiHumanMovementShift(20, 30, 2, 1, 0, 3)
	if !ok || rushStart.TileX != 19 || rushStart.ShiftX != 0 {
		t.Fatalf("rush initial offset = %+v, ok=%v", rushStart, ok)
	}
	rushMiddle, ok := DelphiHumanMovementShift(20, 30, 2, 1, 1, 3)
	if !ok || rushMiddle.TileX != 20 || rushMiddle.ShiftX != -16 {
		t.Fatalf("rush middle offset = %+v, ok=%v", rushMiddle, ok)
	}
	rushEnd, ok := DelphiHumanMovementShift(20, 30, 2, 1, 2, 3)
	if !ok || rushEnd.TileX != 20 || rushEnd.ShiftX != 0 {
		t.Fatalf("rush terminal offset = %+v, ok=%v", rushEnd, ok)
	}
	directions := []struct{ dir, x, y int }{
		{0, 20, 31}, {1, 19, 31}, {2, 19, 30}, {3, 19, 29},
		{4, 20, 29}, {5, 21, 29}, {6, 21, 30}, {7, 21, 31},
	}
	for _, tc := range directions {
		got, ok := DelphiHumanMovementShift(20, 30, tc.dir, 1, 0, 6)
		if !ok || got.TileX != tc.x || got.TileY != tc.y || got.ShiftX != 0 || got.ShiftY != 0 {
			t.Errorf("direction %d initial shift = %+v, ok=%v; want tile (%d,%d)", tc.dir, got, ok, tc.x, tc.y)
		}
	}
}

func TestDelphiHumanRushActionAlternatesPerActorState(t *testing.T) {
	left, interval, ok := DelphiHumanActionForActorState(6, true)
	if !ok || interval != 120 || left != DelphiHumanActionRushLeft {
		t.Fatalf("first rush (m_nRushDir=1) = (%+v,%d,%v), want left descriptor", left, interval, ok)
	}
	right, interval, ok := DelphiHumanActionForActorState(6, false)
	if !ok || interval != 120 || right != DelphiHumanActionRushRight {
		t.Fatalf("second rush (m_nRushDir=0) = (%+v,%d,%v), want right descriptor", right, interval, ok)
	}
	leftFrame, _, ok := DelphiHumanActionFrameForActorState(6, true, 0, 2)
	if !ok || leftFrame != 130 {
		t.Fatalf("left rush frame = %d, ok=%v; want 130", leftFrame, ok)
	}
	rightFrame, _, ok := DelphiHumanActionFrameForActorState(6, false, 0, 2)
	if !ok || rightFrame != 133 {
		t.Fatalf("right rush frame = %d, ok=%v; want 133", rightFrame, ok)
	}
}

func TestDelphiHumanActionIsIdleUsesActionFrameCompletion(t *testing.T) {
	tests := []struct {
		name string
		ident uint16
		frame int
		wantIdle bool
		wantSupported bool
	}{
		{name:"turn action active", ident:10, frame:0, wantIdle:false, wantSupported:true},
		{name:"turn action final frame", ident:10, frame:3, wantIdle:true, wantSupported:true},
		{name:"initial alive resolves to turn action", ident:0, frame:0, wantIdle:false, wantSupported:true},
		{name:"initial alive turn action final frame", ident:0, frame:3, wantIdle:true, wantSupported:true},
		{name:"walk active", ident:11, frame:4, wantIdle:false, wantSupported:true},
		{name:"walk final frame", ident:11, frame:5, wantIdle:true, wantSupported:true},
		{name:"run active", ident:13, frame:4, wantIdle:false, wantSupported:true},
		{name:"run final frame", ident:13, frame:5, wantIdle:true, wantSupported:true},
		{name:"rush active", ident:6, frame:1, wantIdle:false, wantSupported:true},
		{name:"rush final frame", ident:6, frame:2, wantIdle:true, wantSupported:true},
		{name:"unsupported action", ident:999, frame:99, wantIdle:false, wantSupported:false},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			idle, supported := DelphiHumanActionIsIdle(tt.ident, false, tt.frame)
			if idle != tt.wantIdle || supported != tt.wantSupported {
				t.Fatalf("DelphiHumanActionIsIdle(%d,%d) = (%v,%v), want (%v,%v)", tt.ident, tt.frame, idle, supported, tt.wantIdle, tt.wantSupported)
			}
		})
	}
}

func TestDelphiDecodeActorAppearance(t *testing.T) {
	got := DelphiDecodeActorAppearance(0x03020700, 0x00000905)
	want := DelphiActorAppearance{
		Race: 0, Weapon: 7, Hair: 2, Dress: 3, Sex: 1,
		Appearance: 0x0302, Horse: 5, Effect: 9,
	}
	if got != want {
		t.Fatalf("DelphiDecodeActorAppearance() = %+v, want %+v", got, want)
	}
	monster := DelphiDecodeActorAppearance(0x1334000d, 0x00000905)
	if monster.Race != 13 || monster.Sex != 0 || monster.Appearance != 0x1334 {
		t.Fatalf("monster appearance = %+v", monster)
	}
}

func TestDelphiHumanDefaultStandFrame(t *testing.T) {
	for direction := 0; direction < 8; direction++ {
		for frame := 0; frame < DelphiHumanActionStand.Frame; frame++ {
			got, ok := DelphiHumanDefaultStandFrame(direction, frame)
			want := DelphiHumanActionStand.Start + direction*(DelphiHumanActionStand.Frame+DelphiHumanActionStand.Skip) + frame
			if !ok || got != want {
				t.Fatalf("default stand dir=%d frame=%d = (%d,%v), want (%d,true)", direction, frame, got, ok, want)
			}
		}
	}
	if _, ok := DelphiHumanDefaultStandFrame(8, 0); ok {
		t.Fatal("invalid direction must be rejected")
	}
}


func TestDelphiHitEffectFrameMatchesPinnedMagicWilLayout(t *testing.T) {
	for direction := 0; direction < 8; direction++ {
		for frame := 0; frame < DelphiHumanActionHit.Frame; frame++ {
			got, ok := DelphiHitEffectFrame(2, direction, frame)
			want := 1410 + direction*10 + frame
			if !ok || got != want {
				t.Fatalf("assassin hit effect dir=%d frame=%d = (%d,%v), want (%d,true)", direction, frame, got, ok, want)
			}
		}
	}
	if got, ok := DelphiHitEffectFrame(1, 0, 0); !ok || got != 800 {
		t.Fatalf("power hit effect base = (%d,%v), want (800,true)", got, ok)
	}
	if got, ok := DelphiHitEffectFrame(5, 7, 5); !ok || got != 3465 {
		t.Fatalf("effect 5 final direction/frame = (%d,%v), want (3465,true)", got, ok)
	}
	for _, tc := range [][3]int{{0, 0, 0}, {6, 0, 0}, {2, -1, 0}, {2, 8, 0}, {2, 0, -1}, {2, 0, 6}} {
		if _, ok := DelphiHitEffectFrame(tc[0], tc[1], tc[2]); ok {
			t.Errorf("DelphiHitEffectFrame%v unexpectedly accepted invalid input", tc)
		}
	}
}
