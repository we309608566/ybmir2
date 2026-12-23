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
type Runtime struct {
	cancel context.CancelFunc
	done   chan struct{}
	once   sync.Once
	err    error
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
	ready := make(chan error, 1)
	rt := &Runtime{cancel: cancel, done: make(chan struct{})}
	go func() {
		rt.err = runServer(runCtx, opts, ready)
		close(rt.done)
	}()
	select {
	case err := <-ready:
		if err != nil {
			cancel()
			<-rt.done
			return nil, err
		}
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
