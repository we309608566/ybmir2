// Package marfago adapts the embedded MarfaGo server to ybmir2's
// dual-runtime lifecycle contract.
package marfago

import (
	"context"
	"errors"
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


// NewAndroidResourceServer uses the fixed Android resource layout. Server
// configuration/database assets stay under server/, and map files stay under
// map/. The game listener is forced to loopback for the in-process client.
func NewAndroidResourceServer(root string) *LocalServer {
	if root == "" {
		root = "/storage/emulated/0/mir2"
	}
	return New(filepath.Join(root, "server"), filepath.Join(root, "map"))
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
