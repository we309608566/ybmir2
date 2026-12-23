package netserver

import (
	"strings"
	"testing"
)

func TestAddrReturnsActualBoundListenerAddress(t *testing.T) {
	server := NewTCPServer("127.0.0.1:0")
	if err := server.Start(); err != nil {
		t.Fatal(err)
	}
	defer server.Stop()

	addr := server.Addr()
	if addr == nil {
		t.Fatal("Addr returned nil after successful Start")
	}
	if !strings.HasPrefix(addr.String(), "127.0.0.1:") || strings.HasSuffix(addr.String(), ":0") {
		t.Fatalf("unexpected actual listener address %q", addr.String())
	}
}
