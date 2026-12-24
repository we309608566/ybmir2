package gameassets

import (
	"reflect"
	"sort"
	"testing"
)

func TestLoginSceneFrameReferencesMatchPinnedDelphiBindings(t *testing.T) {
	refs := SourceFrameReferences()
	want := map[string][]int{
		"Prguse":  {50, 52, 53, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 160, 256, 360, 361, 363, 365, 367, 380, 381},
		"Prguse2": {2},
		"ChrSel":  expectedCharacterAnimationFrames(),
	}
	if len(refs) != len(want) {
		t.Fatalf("library count = %d, want %d", len(refs), len(want))
	}
	for library, expected := range want {
		got := refs[library]
		if len(got) != len(expected) {
			t.Fatalf("%s frame count = %d, want %d", library, len(got), len(expected))
		}
		for i := range expected {
			if got[i] != expected[i] {
				t.Errorf("%s frame[%d] = %d, want %d", library, i, got[i], expected[i])
			}
		}
	}
}


func expectedCharacterAnimationFrames() []int {
	set := map[int]struct{}{22: {}}
	for index := 4; index < 18; index++ {
		set[index] = struct{}{}
	}
	for job := 0; job < 3; job++ {
		for sex := 0; sex < 2; sex++ {
			offset := job*40 + sex*120
			for frame := 0; frame < 16; frame++ {
				set[40+offset+frame] = struct{}{}
			}
			for frame := 0; frame < 13; frame++ {
				set[60+offset+frame] = struct{}{}
			}
		}
	}
	out := make([]int, 0, len(set))
	for index := range set {
		out = append(out, index)
	}
	sort.Ints(out)
	return out
}

func TestCharacterAnimationFrameReferencesCoverEveryDelphiJobAndSex(t *testing.T) {
	got := characterSelectionAnimationFrameRefs()
	want := expectedCharacterAnimationFrames()
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("ChrSel animation frames = %v, want %v", got, want)
	}
}


func TestFrameLookupResolvesDelphiImageListNames(t *testing.T) {
	scene := &LoginSceneAssets{
		Frames: []SceneFrame{
			{FrameKey: FrameKey{Library: "Prguse", Index: 62}},
			{FrameKey: FrameKey{Library: "Prguse2", Index: 2}},
			{FrameKey: FrameKey{Library: "ChrSel", Index: 22}},
		},
		byKey: map[FrameKey]int{
			{Library: "Prguse", Index: 62}: 0,
			{Library: "Prguse2", Index: 2}: 1,
			{Library: "ChrSel", Index: 22}: 2,
		},
	}
	for _, tc := range []struct{ library string; index int }{
		{"WMainImages", 62},
		{"WMain2Images", 2},
		{"WChrSelImages", 22},
	} {
		frame, ok := scene.Frame(tc.library, tc.index)
		if !ok || frame.Index != tc.index {
			t.Errorf("Frame(%q,%d) = (%+v,%v)", tc.library, tc.index, frame, ok)
		}
	}
}

func TestLoginSceneFrameLookupRejectsUnknownFrames(t *testing.T) {
	scene := &LoginSceneAssets{
		Frames: []SceneFrame{{FrameKey: FrameKey{Library: "Prguse", Index: 60}}},
		byKey: map[FrameKey]int{{Library: "Prguse", Index: 60}: 0},
	}
	if frame, ok := scene.Frame("Prguse", 60); !ok || frame.Index != 60 {
		t.Fatalf("known frame lookup = (%+v, %v)", frame, ok)
	}
	if _, ok := scene.Frame("Prguse", 999); ok {
		t.Fatal("unknown frame unexpectedly resolved")
	}
	if _, ok := (*LoginSceneAssets)(nil).Frame("Prguse", 60); ok {
		t.Fatal("nil scene unexpectedly resolved a frame")
	}
}
