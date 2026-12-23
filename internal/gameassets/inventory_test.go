package gameassets

import (
	"os"
	"path/filepath"
	"testing"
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
