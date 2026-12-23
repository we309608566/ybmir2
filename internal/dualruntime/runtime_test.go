package dualruntime

import (
	"context"
	"errors"
	"reflect"
	"testing"
	"time"
)

type fakeServer struct {
	events *[]string
	startErr error
	stopErr error
}

func (s fakeServer) Start(context.Context) error {
	*s.events = append(*s.events, "server-start")
	return s.startErr
}

func (s fakeServer) Shutdown(ctx context.Context) error {
	*s.events = append(*s.events, "server-stop")
	if err := ctx.Err(); err != nil {
		*s.events = append(*s.events, "shutdown-context-canceled")
	}
	if _, ok := ctx.Deadline(); !ok {
		*s.events = append(*s.events, "shutdown-context-missing-deadline")
	}
	return s.stopErr
}

type fakeClient struct {
	events *[]string
	err error
}

func (c fakeClient) Run(context.Context) error {
	*c.events = append(*c.events, "client-run")
	return c.err
}

func TestRuntimeOrdersLocalServerAroundClient(t *testing.T) {
	var events []string
	r := Runtime{
		Server: fakeServer{events: &events},
		Client: fakeClient{events: &events},
	}
	if err := r.Run(context.Background()); err != nil {
		t.Fatalf("Run() error = %v", err)
	}
	want := []string{"server-start", "client-run", "server-stop"}
	if !reflect.DeepEqual(events, want) {
		t.Fatalf("events = %v, want %v", events, want)
	}
}

func TestRuntimeDoesNotRunClientWhenServerFailsToStart(t *testing.T) {
	var events []string
	startErr := errors.New("bind failed")
	r := Runtime{
		Server: fakeServer{events: &events, startErr: startErr},
		Client: fakeClient{events: &events},
	}
	if err := r.Run(context.Background()); !errors.Is(err, startErr) {
		t.Fatalf("Run() error = %v, want %v", err, startErr)
	}
	want := []string{"server-start", "server-stop"}
	if !reflect.DeepEqual(events, want) {
		t.Fatalf("events = %v, want %v", events, want)
	}
}

func TestRuntimeStopsServerWhenClientFails(t *testing.T) {
	var events []string
	clientErr := errors.New("client failed")
	r := Runtime{
		Server: fakeServer{events: &events},
		Client: fakeClient{events: &events, err: clientErr},
	}
	if err := r.Run(context.Background()); !errors.Is(err, clientErr) {
		t.Fatalf("Run() error = %v, want %v", err, clientErr)
	}
	want := []string{"server-start", "client-run", "server-stop"}
	if !reflect.DeepEqual(events, want) {
		t.Fatalf("events = %v, want %v", events, want)
	}
}

type inspectingServer struct {
	shutdownErr error
	hasDeadline bool
}

func (s *inspectingServer) Start(context.Context) error { return nil }

func (s *inspectingServer) Shutdown(ctx context.Context) error {
	s.shutdownErr = ctx.Err()
	_, s.hasDeadline = ctx.Deadline()
	return nil
}

func TestRuntimeUsesIndependentBoundedShutdownContext(t *testing.T) {
	server := &inspectingServer{}
	r := Runtime{
		Server: server,
		Client: fakeClient{events: new([]string), err: context.Canceled},
		ShutdownTimeout: time.Second,
	}
	if err := r.Run(context.Background()); !errors.Is(err, context.Canceled) {
		t.Fatalf("Run() error = %v, want context.Canceled", err)
	}
	if server.shutdownErr != nil {
		t.Fatalf("shutdown context error = %v, want nil", server.shutdownErr)
	}
	if !server.hasDeadline {
		t.Fatal("shutdown context must have a deadline")
	}
}

func TestRuntimeReturnsBothClientAndShutdownErrors(t *testing.T) {
	var events []string
	clientErr := errors.New("client failed")
	shutdownErr := errors.New("shutdown failed")
	r := Runtime{
		Server: fakeServer{events: &events, stopErr: shutdownErr},
		Client: fakeClient{events: &events, err: clientErr},
	}
	err := r.Run(context.Background())
	if !errors.Is(err, clientErr) || !errors.Is(err, shutdownErr) {
		t.Fatalf("Run() error = %v, want both client and shutdown errors", err)
	}
}

func TestRuntimeCleansUpAfterPartialServerStartFailure(t *testing.T) {
	var events []string
	startErr := errors.New("world initialization failed")
	shutdownErr := errors.New("partial cleanup failed")
	r := Runtime{
		Server: fakeServer{events: &events, startErr: startErr, stopErr: shutdownErr},
		Client: fakeClient{events: &events},
	}
	err := r.Run(context.Background())
	if !errors.Is(err, startErr) || !errors.Is(err, shutdownErr) {
		t.Fatalf("Run() error = %v, want start and cleanup errors", err)
	}
	want := []string{"server-start", "server-stop"}
	if !reflect.DeepEqual(events, want) {
		t.Fatalf("events = %v, want %v", events, want)
	}
}

func TestRuntimeDoesNotStartComponentsWhenContextIsAlreadyCanceled(t *testing.T) {
	var events []string
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	r := Runtime{
		Server: fakeServer{events: &events},
		Client: fakeClient{events: &events},
	}
	if err := r.Run(ctx); !errors.Is(err, context.Canceled) {
		t.Fatalf("Run() error = %v, want context.Canceled", err)
	}
	if len(events) != 0 {
		t.Fatalf("components were invoked with canceled context: %v", events)
	}
}
