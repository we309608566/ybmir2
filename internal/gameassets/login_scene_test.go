package gameassets

import "testing"

func TestLoginSceneFrameReferencesMatchPinnedDelphiBindings(t *testing.T) {
	refs := SourceFrameReferences()
	want := map[string][]int{
		"Prguse":  {50, 52, 53, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 160, 256},
		"Prguse2": {2},
		"ChrSel":  {22},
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
