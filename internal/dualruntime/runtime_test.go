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
	shutdownContextErr error
	shutdownHasDeadline bool
}

func (s fakeServer) Start(context.Context) error {
	*s.events = append(*s.events, "server-start")
	return s.startErr
}

func (s fakeServer) Shutdown(ctx context.Context) error {
	*s.events = append(*s.events, "server-stop")
	if s.shutdownContextErr != nil {
		*s.events = append(*s.events, "shutdown-context-canceled")
	}
	_, s.shutdownHasDeadline = ctx.Deadline()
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
	want := []string{"server-start"}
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

func TestRuntimeUsesIndependentBoundedShutdownContext(t *testing.T) {
	var events []string
	ctx, cancel := context.WithCancel(context.Background())
	r := Runtime{
		Server: fakeServer{events: &events},
		Client: fakeClient{events: &events, err: context.Canceled},
		ShutdownTimeout: time.Second,
	}
	cancel()
	// A canceled parent context must not prevent cleanup after the client exits.
	// Run rejects a context canceled before startup, so cancel it from the client.
	r.Client = cancelingClient{events: &events, cancel: cancel}
	if err := r.Run(context.Background()); err != nil {
		t.Fatalf("Run() error = %v", err)
	}
	if !reflect.DeepEqual(events, []string{"server-start", "client-run", "server-stop"}) {
		t.Fatalf("events = %v", events)
	}
}

type cancelingClient struct {
	events *[]string
	cancel context.CancelFunc
}

func (c cancelingClient) Run(context.Context) error {
	*c.events = append(*c.events, "client-run")
	c.cancel()
	return nil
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
