package gameassets

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/guozi9999/marfago/wil"
)

func TestInspectUsesOnlyDataAndCaseInsensitiveNames(t *testing.T) {
	root := t.TempDir()
	data := filepath.Join(root, "dAtA")
	if err := os.Mkdir(data, 0o755); err != nil { t.Fatal(err) }
	for _, base := range []string{"prguse", "PRGUSE2", "ChrSel"} {
		for _, ext := range []string{".WIL", ".WIX"} {
			if err := os.WriteFile(filepath.Join(data, base+ext), []byte("WILI?"), 0o600); err != nil { t.Fatal(err) }
		}
	}
	got := Inspect(root)
	if got.DataDir != data { t.Fatalf("DataDir=%q want %q", got.DataDir, data) }
	for _, item := range got.Libraries {
		if item.Status != "unsupported-or-invalid" || item.Signature != "WILI" {
			t.Fatalf("%s: status=%q signature=%q error=%q", item.Name, item.Status, item.Signature, item.Error)
		}
	}
}

func TestInspectDoesNotSearchOtherCategories(t *testing.T) {
	root := t.TempDir()
	if err := os.Mkdir(filepath.Join(root, "Map"), 0o755); err != nil { t.Fatal(err) }
	if err := os.WriteFile(filepath.Join(root, "Map", "Prguse.wil"), []byte("WILI?"), 0o600); err != nil { t.Fatal(err) }
	got := Inspect(root)
	if got.DataDir != "" { t.Fatalf("unexpected DataDir %q", got.DataDir) }
	for _, item := range got.Libraries {
		if item.Status != "missing-data-directory" { t.Fatalf("%s: status=%q", item.Name, item.Status) }
	}
}

func TestInspectReportsMissingWix(t *testing.T) {
	root := t.TempDir()
	data := filepath.Join(root, "Data")
	if err := os.Mkdir(data, 0o755); err != nil { t.Fatal(err) }
	if err := os.WriteFile(filepath.Join(data, "Prguse.wil"), []byte("WILI?"), 0o600); err != nil { t.Fatal(err) }
	got := inspectLibrary(data, "Prguse")
	if got.Status != "missing-wix" { t.Fatalf("status=%q", got.Status) }
}

func TestInspectReferencedFramesUsesOnlySourceFrameIndices(t *testing.T) {
	got := inspectReferencedFrames(&wil.File{Count: 0}, "Prguse")
	want := []int{50, 52, 53, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 160, 256}
	if len(got) != len(want) {
		t.Fatalf("got %d frame records, want %d", len(got), len(want))
	}
	for i, frame := range got {
		if frame.Index != want[i] || frame.DecodeStatus != "index-out-of-range" {
			t.Fatalf("frame[%d]=%+v, want index %d out-of-range", i, frame, want[i])
		}
	}
}

func TestInspectReportsTruncatedWILHeader(t *testing.T) {
	root := t.TempDir()
	data := filepath.Join(root, "Data")
	if err := os.Mkdir(data, 0o755); err != nil { t.Fatal(err) }
	for _, item := range []struct{name string; body []byte}{
		{"Prguse.wil", []byte("WIL")},
		{"Prguse.wix", []byte("index")},
	} {
		if err := os.WriteFile(filepath.Join(data, item.name), item.body, 0o600); err != nil { t.Fatal(err) }
	}
	got := inspectLibrary(data, "Prguse")
	if got.Status != "wil-header-read-failed" {
		t.Fatalf("status=%q error=%q", got.Status, got.Error)
	}
}


func TestInspectWorldActorInventoriesMapObjectsAndDynamicLibraries(t *testing.T) {
	root := t.TempDir()
	data := filepath.Join(root, "dAtA")
	maps := filepath.Join(root, "mAp")
	human := filepath.Join(root, "Graphics", "Human")
	weapon := filepath.Join(root, "Graphics", "Weapon")
	for _, dir := range []string{data, maps, human, weapon} {
		if err := os.MkdirAll(dir, 0o755); err != nil { t.Fatal(err) }
	}
	for _, name := range []string{"Objects1.wil", "Objects1.wix", "objects3.WIL", "objects3.WIX"} {
		if err := os.WriteFile(filepath.Join(data, name), []byte("WILI?"), 0o600); err != nil { t.Fatal(err) }
	}
	for _, name := range []string{"12.wil", "99.WIL", "ignore.txt"} {
		if err := os.WriteFile(filepath.Join(human, name), []byte("x"), 0o600); err != nil { t.Fatal(err) }
	}
	if err := os.WriteFile(filepath.Join(weapon, "7.wil"), []byte("x"), 0o600); err != nil { t.Fatal(err) }
	for _, name := range []string{"B001.MAP", "not-map.txt"} {
		if err := os.WriteFile(filepath.Join(maps, name), []byte("x"), 0o600); err != nil { t.Fatal(err) }
	}
	got := InspectWorldActor(root)
	if got.DataDir != data || got.MapDir != maps { t.Fatalf("unexpected directories: %+v", got) }
	if len(got.Objects) != 2 { t.Fatalf("objects inventory=%+v", got.Objects) }
	if len(got.DynamicHumanLibraries) != 2 || got.DynamicHumanLibraries[0].Name != "12" || got.DynamicHumanLibraries[1].Name != "99" {
		t.Fatalf("dynamic human libraries=%v", got.DynamicHumanLibraries)
	}
	if len(got.DynamicWeaponLibraries) != 1 || got.DynamicWeaponLibraries[0].Name != "7" { t.Fatalf("dynamic weapon libraries=%v", got.DynamicWeaponLibraries) }
	if len(got.MapFiles) != 1 || got.MapFiles[0] != "B001.MAP" { t.Fatalf("map files=%v", got.MapFiles) }
}


func TestInspectWorldActorKeepsMapInventoryWhenDataMissing(t *testing.T) {
	root := t.TempDir()
	mapDir := filepath.Join(root, "Map")
	if err := os.Mkdir(mapDir, 0o755); err != nil { t.Fatal(err) }
	if err := os.WriteFile(filepath.Join(mapDir, "B001.map"), []byte("map"), 0o600); err != nil { t.Fatal(err) }
	got := InspectWorldActor(root)
	if got.DataDir != "" { t.Fatalf("unexpected DataDir %q", got.DataDir) }
	if len(got.Libraries) != 6 { t.Fatalf("common library diagnostics=%d, want 6", len(got.Libraries)) }
	if got.MapDir != mapDir || len(got.MapFiles) != 1 || got.MapFiles[0] != "B001.map" {
		t.Fatalf("map diagnostics suppressed by missing Data/: %+v", got)
	}
}

func TestInspectWorldActorDoesNotReportAbsentDynamicDirectoriesAsPresent(t *testing.T) {
	root := t.TempDir()
	graphics := filepath.Join(root, "Graphics")
	if err := os.Mkdir(graphics, 0o755); err != nil { t.Fatal(err) }
	got := InspectWorldActor(root)
	if got.GraphicsDir != graphics { t.Fatalf("GraphicsDir=%q want %q", got.GraphicsDir, graphics) }
	if got.GraphicsHumanDir != "" || got.GraphicsHumanStatus != "missing-directory" {
		t.Fatalf("Human directory falsely reported present: path=%q status=%q", got.GraphicsHumanDir, got.GraphicsHumanStatus)
	}
	if got.GraphicsWeaponDir != "" || got.GraphicsWeaponStatus != "missing-directory" {
		t.Fatalf("Weapon directory falsely reported present: path=%q status=%q", got.GraphicsWeaponDir, got.GraphicsWeaponStatus)
	}
}
