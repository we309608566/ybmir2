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
