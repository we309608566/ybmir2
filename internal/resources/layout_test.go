package resources

import (
	"os"
	"path/filepath"
	"testing"
)

func makeRequiredDirs(t *testing.T, root string, names []string) {
	t.Helper()
	for _, name := range names {
		if err := os.Mkdir(filepath.Join(root, name), 0o700); err != nil {
			t.Fatal(err)
		}
	}
}

func TestValidateRootRequiresAllFourResourceDirectories(t *testing.T) {
	root := t.TempDir()
	makeRequiredDirs(t, root, []string{"Data", "Map", "Wav"})
	if got := ValidateRoot(root); got.Ready() {
		t.Fatal("layout must not be ready while server/ is missing")
	}
	if err := os.Mkdir(filepath.Join(root, "server"), 0o700); err != nil {
		t.Fatal(err)
	}
	if got := ValidateRoot(root); !got.Ready() {
		t.Fatalf("expected all four resource directories to be ready: %+v", got)
	}
	if err := os.RemoveAll(filepath.Join(root, "Map")); err != nil {
		t.Fatal(err)
	}
	if got := ValidateRoot(root); got.Ready() {
		t.Fatal("layout must not be ready when map directory is missing")
	}
}

func TestValidateRootRejectsFileInPlaceOfDirectory(t *testing.T) {
	root := t.TempDir()
	makeRequiredDirs(t, root, []string{"Data", "Wav", "server"})
	if err := os.WriteFile(filepath.Join(root, "Map"), []byte("not a directory"), 0o600); err != nil {
		t.Fatal(err)
	}
	if got := ValidateRoot(root); got.Ready() {
		t.Fatal("layout must reject file in place of map directory")
	}
}

func TestResolvePathUsesActualCategoryCapitalization(t *testing.T) {
	root := t.TempDir()
	makeRequiredDirs(t, root, []string{"Data", "Map", "Wav", "server"})
	got, err := ResolvePath(root, DataDir, "ui/WMainImages.wil")
	if err != nil {
		t.Fatal(err)
	}
	want := filepath.Join(root, "Data", "ui", "WMainImages.wil")
	if got != want {
		t.Fatalf("ResolvePath() = %q, want %q", got, want)
	}
	serverPath, err := ResolvePath(root, ServerDir, "server.jsonc")
	if err != nil {
		t.Fatal(err)
	}
	if serverPath != filepath.Join(root, "server", "server.jsonc") {
		t.Fatalf("server path = %q", serverPath)
	}
	if _, err := ResolvePath(root, "data/../server", "config.json"); err == nil {
		t.Fatal("expected unknown category to fail")
	}
}

func TestResolvePathRejectsTraversalAndAbsolutePaths(t *testing.T) {
	root := t.TempDir()
	makeRequiredDirs(t, root, []string{"Data", "Map", "Wav", "server"})
	for _, path := range []string{"../server/secret.json", "ui/../../server/secret.json", "/etc/passwd"} {
		if _, err := ResolvePath(root, DataDir, path); err == nil {
			t.Errorf("ResolvePath(%q) unexpectedly succeeded", path)
		}
	}
}
