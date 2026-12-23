package resources

import (
	"os"
	"path/filepath"
	"testing"
)

func TestValidateRootRequiresFourSeparateDirectories(t *testing.T) {
	root := t.TempDir()
	for _, name := range []string{DataDir, MapDir, WavDir, ServerDir} {
		if err := os.Mkdir(filepath.Join(root, name), 0o700); err != nil {
			t.Fatal(err)
		}
	}
	if got := ValidateRoot(root); !got.Ready() {
		t.Fatalf("expected complete layout to be ready: %+v", got)
	}
	if err := os.RemoveAll(filepath.Join(root, MapDir)); err != nil {
		t.Fatal(err)
	}
	if got := ValidateRoot(root); got.Ready() {
		t.Fatal("layout must not be ready when map directory is missing")
	}
}

func TestValidateRootRejectsFileInPlaceOfDirectory(t *testing.T) {
	root := t.TempDir()
	for _, name := range []string{DataDir, WavDir, ServerDir} {
		if err := os.Mkdir(filepath.Join(root, name), 0o700); err != nil {
			t.Fatal(err)
		}
	}
	if err := os.WriteFile(filepath.Join(root, MapDir), []byte("not a directory"), 0o600); err != nil {
		t.Fatal(err)
	}
	if got := ValidateRoot(root); got.Ready() {
		t.Fatal("layout must reject file in place of map directory")
	}
}

func TestResolvePathKeepsCategoriesIsolated(t *testing.T) {
	root := "/storage/emulated/0/mir2"
	got, err := ResolvePath(root, DataDir, "ui/WMainImages.wil")
	if err != nil {
		t.Fatal(err)
	}
	want := filepath.Join(root, DataDir, "ui", "WMainImages.wil")
	if got != want {
		t.Fatalf("ResolvePath() = %q, want %q", got, want)
	}
	if _, err := ResolvePath(root, "data/../server", "config.json"); err == nil {
		t.Fatal("expected unknown category to fail")
	}
}

func TestResolvePathRejectsTraversalAndAbsolutePaths(t *testing.T) {
	for _, path := range []string{"../server/secret.json", "ui/../../server/secret.json", "/etc/passwd"} {
		if _, err := ResolvePath("/storage/emulated/0/mir2", DataDir, path); err == nil {
			t.Errorf("ResolvePath(%q) unexpectedly succeeded", path)
		}
	}
}
