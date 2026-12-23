package resources

import (
	"os"
	"path/filepath"
	"testing"
)

func TestScanSeparatesCategoriesAndReportsWILHeader(t *testing.T) {
	root := t.TempDir()
	for _, name := range []string{DataDir, MapDir, WavDir, ServerDir} {
		if err := os.MkdirAll(filepath.Join(root, name), 0o755); err != nil {
			t.Fatal(err)
		}
	}
	if err := os.MkdirAll(filepath.Join(root, DataDir, "nested"), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(root, DataDir, "nested", "Hum.wil"), []byte("WILI-rest"), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(root, MapDir, "map.dat"), []byte{1, 2, 3}, 0o644); err != nil {
		t.Fatal(err)
	}

	got, err := Scan(root)
	if err != nil {
		t.Fatal(err)
	}
	data := got.Categories[DataDir]
	if len(data.Files) != 1 {
		t.Fatalf("data files = %d, want 1", len(data.Files))
	}
	record := data.Files[0]
	if record.RelativePath != "nested/Hum.wil" || record.HeaderASCII != "WILI" || record.HeaderHex != "57494c49" {
		t.Fatalf("unexpected WIL evidence: %+v", record)
	}
	if len(got.Categories[MapDir].Files) != 1 || len(got.Categories[WavDir].Files) != 0 {
		t.Fatalf("category isolation failed: %+v", got.Categories)
	}
}

func TestScanRequiresAbsoluteRoot(t *testing.T) {
	if _, err := Scan("relative/mir2"); err == nil {
		t.Fatal("expected relative root to fail")
	}
}

func TestScanRejectsSymlinkedCategoryRoot(t *testing.T) {
	root := t.TempDir()
	outside := t.TempDir()
	for _, name := range []string{DataDir, MapDir, WavDir} {
		if err := os.Mkdir(filepath.Join(root, name), 0o755); err != nil {
			t.Fatal(err)
		}
	}
	if err := os.Symlink(outside, filepath.Join(root, ServerDir)); err != nil {
		t.Fatal(err)
	}
	if _, err := Scan(root); err == nil {
		t.Fatal("expected symlinked server resource directory to be rejected")
	}
}

func TestScanRejectsSymlinkedResourceRoot(t *testing.T) {
	parent := t.TempDir()
	target := filepath.Join(parent, "actual")
	if err := os.Mkdir(target, 0o755); err != nil {
		t.Fatal(err)
	}
	link := filepath.Join(parent, "mir2-link")
	if err := os.Symlink(target, link); err != nil {
		t.Fatal(err)
	}
	if _, err := Scan(link); err == nil {
		t.Fatal("expected symlinked resource root to be rejected")
	}
}
