package client

import "testing"

func TestResolveHumanFrameBaseLibraries(t *testing.T) {
	got, err := ResolveHumanFrame(1, 21, 18, 2, 17, 3600)
	if err != nil { t.Fatal(err) }
	if got.BodyLibrary != "WHumImg" || got.BodyIndex != 600*21+17 || got.BodyDynamicPath != "" {
		t.Fatalf("body lookup = %+v", got)
	}
	if got.WeaponLibrary != "WWeapon" || got.WeaponIndex != 600*18+17 || got.WeaponDynamicPath != "" {
		t.Fatalf("weapon lookup = %+v", got)
	}
	if !got.HasHair || got.HairIndex != 600*(4+1)+17 {
		t.Fatalf("hair lookup = %+v", got)
	}
}

func TestResolveHumanFrameDynamicLibraries(t *testing.T) {
	got, err := ResolveHumanFrame(0, 100, 200, 1, 9, 3600)
	if err != nil { t.Fatal(err) }
	if got.BodyDynamicPath != "Graphics/Human/50.wil" || got.BodyIndex != 9 {
		t.Fatalf("dynamic body lookup = %+v", got)
	}
	if got.WeaponDynamicPath != "Graphics/Weapon/100.wil" || got.WeaponIndex != 9 {
		t.Fatalf("dynamic weapon lookup = %+v", got)
	}
}

func TestResolveHumanFrameClampsHairToLibraryCount(t *testing.T) {
	got, err := ResolveHumanFrame(1, 1, 1, 250, 0, 2400)
	if err != nil { t.Fatal(err) }
	// 2400 / 600 / 2 = two available hair variants; the second variant
	// is doubled before adding sex, exactly as THumActor.CalcActorFrame.
	if !got.HasHair || got.HairIndex != 600*(2+1) {
		t.Fatalf("clamped hair lookup = %+v", got)
	}
}

func TestResolveHumanFrameRejectsOutOfRangeFrame(t *testing.T) {
	if _, err := ResolveHumanFrame(0, 0, 0, 0, 600, 3600); err == nil {
		t.Fatal("expected out-of-range frame error")
	}
}

func TestHumanActionFrameUsesActionTableStride(t *testing.T) {
	got, err := HumanActionFrame(12, 6, 2, 5, 3)
	if err != nil { t.Fatal(err) }
	if got != 12+5*(6+2)+3 { t.Fatalf("frame = %d", got) }
	if _, err := HumanActionFrame(0, 6, 0, 8, 0); err == nil {
		t.Fatal("expected invalid direction error")
	}
}
