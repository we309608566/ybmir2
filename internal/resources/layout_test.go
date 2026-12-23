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
