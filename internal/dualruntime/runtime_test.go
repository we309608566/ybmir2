package dualruntime

import (
	"context"
	"errors"
	"reflect"
	"testing"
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

func (s fakeServer) Shutdown(context.Context) error {
	*s.events = append(*s.events, "server-stop")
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
