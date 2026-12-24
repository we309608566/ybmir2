package gameassets

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestLoadLoginSceneDoesNotSearchMapOrOtherCategories(t *testing.T) {
	root := t.TempDir()
	mapDir := filepath.Join(root, "Map")
	if err := os.Mkdir(mapDir, 0o755); err != nil {
		t.Fatal(err)
	}
	for _, name := range []string{"Prguse.wil", "Prguse.wix", "Prguse2.wil", "Prguse2.wix", "ChrSel.wil", "ChrSel.wix"} {
		if err := os.WriteFile(filepath.Join(mapDir, name), []byte("WILI?"), 0o600); err != nil {
			t.Fatal(err)
		}
	}
	_, err := LoadLoginScene(root)
	if err == nil || !strings.Contains(err.Error(), "Data directory not found") {
		t.Fatalf("LoadLoginScene error = %v, want Data-only rejection", err)
	}
}

func TestLoadLoginSceneRejectsMalformedWILICandidateByStructure(t *testing.T) {
	root := t.TempDir()
	data := filepath.Join(root, "Data")
	if err := os.Mkdir(data, 0o755); err != nil {
		t.Fatal(err)
	}
	for _, name := range []string{"Prguse.wil", "Prguse.wix"} {
		if err := os.WriteFile(filepath.Join(data, name), []byte("WILI?"), 0o600); err != nil {
			t.Fatal(err)
		}
	}
	_, err := LoadLoginScene(root)
	if err == nil || strings.Contains(err.Error(), "unsupported WIL variant") {
		t.Fatalf("LoadLoginScene error = %v, want structural rejection of malformed WILI candidate", err)
	}
}
