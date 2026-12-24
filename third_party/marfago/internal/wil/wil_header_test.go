package wil

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestLoadRejectsUnverifiedWILIHeaderExplicitly(t *testing.T) {
	path := filepath.Join(t.TempDir(), "Hum.wil")
	if err := os.WriteFile(path, []byte("WILI\x00\x00\x00\x00"), 0o600); err != nil {
		t.Fatal(err)
	}

	loaded, err := Load(path)
	if loaded != nil {
		loaded.Close()
		t.Fatal("Load returned a file for an unverified WILI variant")
	}
	if err == nil || !strings.Contains(err.Error(), "unsupported WIL variant \"WILI\"") {
		t.Fatalf("Load error = %v; want explicit unsupported WILI diagnostic", err)
	}
	for _, detail := range []string{"size=8", "prefix64=57494c4900000000", "companionWIX=missing"} {
		if !strings.Contains(err.Error(), detail) {
			t.Fatalf("Load error = %v; want diagnostic detail %q", err, detail)
		}
	}
}

func TestLoadDoesNotClassifyLegacyILIBAsWILI(t *testing.T) {
	path := filepath.Join(t.TempDir(), "legacy.wil")
	if err := os.WriteFile(path, []byte("#ILIB"), 0o600); err != nil {
		t.Fatal(err)
	}

	_, err := Load(path)
	if err == nil {
		t.Fatal("truncated legacy ILIB fixture unexpectedly loaded")
	}
	if strings.Contains(err.Error(), "unsupported WIL variant") {
		t.Fatalf("legacy ILIB was misclassified: %v", err)
	}
}
