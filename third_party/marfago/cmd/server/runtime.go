package server

import (
	"context"
	"errors"
	"sync"
)

// Options selects the server's existing configuration and map roots.
type Options struct {
	ConfigDir           string
	MapDir              string
	ListenAddr          string
	LoopbackOnly        bool
	ResolveRelativePaths bool
}

// Runtime owns one complete MarfaGo server instance. The server loop, TCP
// listener, database and admin listener are initialized before StartRuntime
// returns. Close requests the original graceful-save path and waits for it.
type startupResult struct {
	address string
	err error
}

type Runtime struct {
	cancel context.CancelFunc
	done   chan struct{}
	once   sync.Once
	err    error
	address string
}

// StartRuntime initializes the upstream server in this process and returns
// only after its TCP listener is ready.
func StartRuntime(ctx context.Context, opts Options) (*Runtime, error) {
	if ctx == nil {
		return nil, errors.New("marfago: nil context")
	}
	if opts.ConfigDir == "" {
		opts.ConfigDir = "serverconfig"
	}
	if opts.MapDir == "" {
		opts.MapDir = "asset/server/Map"
	}
	runCtx, cancel := context.WithCancel(ctx)
	ready := make(chan startupResult, 1)
	rt := &Runtime{cancel: cancel, done: make(chan struct{})}
	go func() {
		rt.err = runServer(runCtx, opts, ready)
		close(rt.done)
	}()
	select {
	case result := <-ready:
		if result.err != nil {
			cancel()
			<-rt.done
			return nil, result.err
		}
		rt.address = result.address
		return rt, nil
	case <-ctx.Done():
		cancel()
		<-rt.done
		if rt.err != nil {
			return nil, rt.err
		}
		return nil, ctx.Err()
	}
}

// Address returns the actual listener address selected by the operating system.
func (r *Runtime) Address() string {
	if r == nil { return "" }
	return r.address
}

// Close stops accepting connections, persists guild/castle state through the
// upstream shutdown path, closes the listener and database, and waits for
// the server loop to exit.
func (r *Runtime) Close(ctx context.Context) error {
	if r == nil {
		return nil
	}
	r.once.Do(r.cancel)
	select {
	case <-r.done:
		return r.err
	case <-ctx.Done():
		return ctx.Err()
	}
}
