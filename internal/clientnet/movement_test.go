package clientnet

import (
	"net"
	"testing"
	"time"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

func TestSendMoveUsesDelphiPackedCoordinatesAndDirection(t *testing.T) {
	tests := []struct {
		name string
		ident uint16
		x, y int
		dir uint16
	}{
		{"turn", wire.CMTurn, 0x1234, 0x5678, 7},
		{"walk", wire.CMWalk, 10, 20, 3},
		{"run", wire.CMRun, 65535, 32768, 0},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			serverConn, clientConn := net.Pipe()
			defer serverConn.Close()
			client := New(clientConn)
			defer client.Close()
			if err := client.SendMove(tt.ident, tt.x, tt.y, tt.dir); err != nil {
				t.Fatal(err)
			}
			_ = serverConn.SetReadDeadline(time.Now().Add(time.Second))
			buf := make([]byte, 1024)
			n, err := serverConn.Read(buf)
			if err != nil {
				t.Fatal(err)
			}
			var scanner wire.FrameScanner
			payloads, overflow := scanner.Feed(buf[:n], true, nil)
			if overflow || len(payloads) != 1 {
				t.Fatalf("frame parse: payloads=%d overflow=%v", len(payloads), overflow)
			}
			payload := payloads[0]
			if len(payload) != wire.DefBlockSize {
				t.Fatalf("payload length=%d, want %d", len(payload), wire.DefBlockSize)
			}
			msg := wire.DecodeMessage(payload)
			wantXY := uint32(uint16(tt.x)) | uint32(uint16(tt.y))<<16
			if msg.Ident != tt.ident || uint32(msg.Recog) != wantXY || msg.Param != 0 || msg.Tag != tt.dir || msg.Series != 0 {
				t.Fatalf("message=%+v, want ident=%d xy=%08x dir=%d", msg, tt.ident, wantXY, tt.dir)
			}
		})
	}
}

func TestSendMoveRejectsInvalidInput(t *testing.T) {
	serverConn, clientConn := net.Pipe()
	defer serverConn.Close()
	client := New(clientConn)
	defer client.Close()

	tests := []struct {
		name string
		ident uint16
		x, y int
		dir uint16
	}{
		{"unsupported message", 999, 1, 2, 0},
		{"negative x", wire.CMWalk, -1, 2, 0},
		{"overflow y", wire.CMRun, 1, 65536, 0},
		{"invalid direction", wire.CMTurn, 1, 2, 8},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if err := client.SendMove(tt.ident, tt.x, tt.y, tt.dir); err == nil {
				t.Fatal("expected validation error")
			}
		})
	}
}


func TestNextPositionMatchesDelphiWalkRunAndHorseRunDeltas(t *testing.T) {
	tests := []struct {
		dir uint16
		dx, dy int
	}{
		{0, 0, -1}, {1, 1, -1}, {2, 1, 0}, {3, 1, 1},
		{4, 0, 1}, {5, -1, 1}, {6, -1, 0}, {7, -1, -1},
	}
	for _, tt := range tests {
		for _, steps := range []int{1, 2, 3} {
			x, y, err := NextPosition(100, 200, tt.dir, steps)
			if err != nil {
				t.Fatalf("dir=%d steps=%d: %v", tt.dir, steps, err)
			}
			if x != 100+tt.dx*steps || y != 200+tt.dy*steps {
				t.Errorf("dir=%d steps=%d => (%d,%d), want (%d,%d)", tt.dir, steps, x, y, 100+tt.dx*steps, 200+tt.dy*steps)
			}
		}
	}
}

func TestNextPositionRejectsInvalidDirectionStepAndBounds(t *testing.T) {
	if _, _, err := NextPosition(1, 1, 8, 1); err == nil {
		t.Fatal("expected invalid direction error")
	}
	if _, _, err := NextPosition(1, 1, 0, 0); err == nil {
		t.Fatal("expected invalid step error")
	}
	if _, _, err := NextPosition(0, 0, 0, 1); err == nil {
		t.Fatal("expected out-of-range tile error")
	}
}
