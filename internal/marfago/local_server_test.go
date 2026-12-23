package marfago

import (
	"testing"

	"github.com/we309608566/ybmir2/internal/dualruntime"
)

func TestLocalServerImplementsDualRuntimeServer(t *testing.T) {
	var _ dualruntime.Server = (*LocalServer)(nil)
}

func TestAndroidResourceServerUsesDedicatedRootsAndLoopback(t *testing.T) {
	s := NewAndroidResourceServer("")
	if s.options.ConfigDir != "/storage/emulated/0/mir2/server" {
		t.Fatalf("config root = %q", s.options.ConfigDir)
	}
	if s.options.MapDir != "/storage/emulated/0/mir2/map" {
		t.Fatalf("map root = %q", s.options.MapDir)
	}
	if !s.options.LoopbackOnly || !s.options.ResolveRelativePaths {
		t.Fatal("Android server must bind loopback and resolve paths under server root")
	}
}
