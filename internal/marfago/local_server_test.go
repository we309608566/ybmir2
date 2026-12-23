package marfago

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/we309608566/ybmir2/internal/dualruntime"
)

func TestLocalServerImplementsDualRuntimeServer(t *testing.T) {
	var _ dualruntime.Server = (*LocalServer)(nil)
}

func TestAndroidResourceServerUsesBundledConfigAndOriginalMapCase(t *testing.T) {
	root := t.TempDir()
	configDir := filepath.Join(t.TempDir(), "app-private", "serverconfig")
	if err := os.MkdirAll(filepath.Join(root, "Map"), 0o700); err != nil {
		t.Fatal(err)
	}
	if err := os.MkdirAll(configDir, 0o700); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(configDir, "server.jsonc"), []byte("{}"), 0o600); err != nil {
		t.Fatal(err)
	}
	s, err := NewAndroidResourceServer(root, configDir)
	if err != nil {
		t.Fatal(err)
	}
	if s.options.ConfigDir != configDir {
		t.Fatalf("config root = %q, want app-private %q", s.options.ConfigDir, configDir)
	}
	if s.options.MapDir != filepath.Join(root, "Map") {
		t.Fatalf("map root = %q", s.options.MapDir)
	}
	if filepath.Clean(s.options.ConfigDir) == filepath.Join(root, "server") {
		t.Fatal("third-party extension directory must never be used for MarfaGo config")
	}
	if !s.options.LoopbackOnly || !s.options.ResolveRelativePaths {
		t.Fatal("Android server must bind loopback and resolve paths under bundled config root")
	}
}

func TestAndroidResourceServerRequiresBundledConfig(t *testing.T) {
	root := t.TempDir()
	if err := os.MkdirAll(filepath.Join(root, "Map"), 0o700); err != nil {
		t.Fatal(err)
	}
	if _, err := NewAndroidResourceServer(root, filepath.Join(t.TempDir(), "missing-config")); err == nil {
		t.Fatal("expected missing bundled server.jsonc to fail")
	}
}

func TestResolveMapDirectorySupportsLowercaseAlias(t *testing.T) {
	root := t.TempDir()
	if err := os.MkdirAll(filepath.Join(root, "map"), 0o700); err != nil {
		t.Fatal(err)
	}
	got, err := resolveMapDirectory(root)
	if err != nil {
		t.Fatal(err)
	}
	if got != filepath.Join(root, "map") {
		t.Fatalf("map directory = %q", got)
	}
}
