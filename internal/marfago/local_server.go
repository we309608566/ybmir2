// Package marfago adapts the embedded MarfaGo server to ybmir2's
// dual-runtime lifecycle contract.
package marfago

import (
	"context"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"sync"

	upstream "github.com/guozi9999/marfago/cmd/server"
)

// LocalServer owns one in-process MarfaGo runtime.
type LocalServer struct {
	mu      sync.Mutex
	options upstream.Options
	runtime *upstream.Runtime
}

// New creates a server using the supplied MarfaGo config and map roots.
func New(configDir, mapDir string) *LocalServer {
	return &LocalServer{options: upstream.Options{ConfigDir: configDir, MapDir: mapDir, LoopbackOnly: true, ResolveRelativePaths: true}}
}

// Start waits for MarfaGo's listener and persistent storage to be ready.
func (s *LocalServer) Start(ctx context.Context) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.runtime != nil {
		return errors.New("marfago: runtime already started")
	}
	rt, err := upstream.StartRuntime(ctx, s.options)
	if err != nil {
		return err
	}
	s.runtime = rt
	return nil
}

// Shutdown performs MarfaGo's graceful save and releases its resources.
func (s *LocalServer) Shutdown(ctx context.Context) error {
	s.mu.Lock()
	rt := s.runtime
	s.runtime = nil
	s.mu.Unlock()
	if rt == nil {
		return nil
	}
	return rt.Close(ctx)
}

func resolveMapDirectory(root string) (string, error) {
	for _, name := range []string{"Map", "map"} {
		path := filepath.Join(root, name)
		info, err := os.Stat(path)
		if err == nil {
			if !info.IsDir() {
				return "", fmt.Errorf("MarfaGo map path is not a directory: %s", path)
			}
			return path, nil
		}
		if !os.IsNotExist(err) {
			return "", err
		}
	}
	return "", fmt.Errorf("MarfaGo map directory not found under resource root %s (expected Map/ or map/)", root)
}

// NewAndroidResourceServer receives the app-private directory containing the
// converted, bundled MarfaGo server configuration. The user's /mir2/server
// directory is deliberately not used; it is reserved for third-party add-ons.
// Map data remains in the user's existing Map/ (or map/) resource directory.
func NewAndroidResourceServer(root, configDir string) (*LocalServer, error) {
	if root == "" {
		root = "/storage/emulated/0/mir2"
	}
	if configDir == "" {
		return nil, errors.New("MarfaGo bundled config directory is required")
	}
	if info, err := os.Stat(filepath.Join(configDir, "server.jsonc")); err != nil || info.IsDir() {
		return nil, fmt.Errorf("bundled MarfaGo server.jsonc is missing from %s", configDir)
	}
	mapDir, err := resolveMapDirectory(root)
	if err != nil {
		return nil, err
	}
	return New(configDir, mapDir), nil
}

// Address returns the actual loopback listener address after successful Start.
func (s *LocalServer) Address() string {
	s.mu.Lock()
	rt := s.runtime
	s.mu.Unlock()
	if rt == nil {
		return ""
	}
	return rt.Address()
}
