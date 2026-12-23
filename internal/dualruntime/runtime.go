// Package dualruntime coordinates the game client and the local game server
// inside one Android application process.
package dualruntime

import (
	"context"
	"errors"
	"fmt"
	"time"
)

// Server starts the local game server. Start must return only after its
// listener and required persistent storage are ready to accept connections.
// Shutdown must be safe after any Start result, including a partial-start error;
// implementations use it to release resources acquired before the failure.
type Server interface {
	Start(context.Context) error
	Shutdown(context.Context) error
}

// Client runs the interactive game client and returns when the game exits.
type Client interface {
	Run(context.Context) error
}

// Runtime owns the lifecycle ordering: server first, client second, server
// shutdown last. The server and client communicate through loopback TCP;
// this package deliberately does not prescribe a port or wire protocol.
type Runtime struct {
	Server         Server
	Client         Client
	ShutdownTimeout time.Duration
}

// Run starts the local server before launching the client and always attempts
// a bounded server shutdown after the client exits.
func (r Runtime) Run(ctx context.Context) error {
	if r.Server == nil {
		return errors.New("dualruntime: server is nil")
	}
	if r.Client == nil {
		return errors.New("dualruntime: client is nil")
	}
	if err := ctx.Err(); err != nil {
		return err
	}
	if err := r.Server.Start(ctx); err != nil {
		shutdownErr := r.shutdownServer()
		startErr := fmt.Errorf("start local server: %w", err)
		if shutdownErr != nil {
			return errors.Join(startErr, fmt.Errorf("clean up partially started local server: %w", shutdownErr))
		}
		return startErr
	}

	clientErr := r.Client.Run(ctx)
	shutdownErr := r.shutdownServer()

	if clientErr != nil && shutdownErr != nil {
		return errors.Join(fmt.Errorf("run game client: %w", clientErr), fmt.Errorf("stop local server: %w", shutdownErr))
	}
	if clientErr != nil {
		return fmt.Errorf("run game client: %w", clientErr)
	}
	if shutdownErr != nil {
		return fmt.Errorf("stop local server: %w", shutdownErr)
	}
	return nil
}

func (r Runtime) shutdownServer() error {
	timeout := r.ShutdownTimeout
	if timeout <= 0 {
		timeout = 10 * time.Second
	}
	shutdownCtx, cancel := context.WithTimeout(context.Background(), timeout)
	defer cancel()
	return r.Server.Shutdown(shutdownCtx)
}
