package server

import (
	"context"
	"path/filepath"
	"testing"
)

func TestStartRuntimeReturnsBootstrapError(t *testing.T) {
	root := t.TempDir()
	_, err := StartRuntime(context.Background(), Options{
		ConfigDir: filepath.Join(root, "missing-server-config"),
		MapDir:    filepath.Join(root, "map"),
	})
	if err == nil {
		t.Fatal("expected missing server.jsonc to fail startup")
	}
}
