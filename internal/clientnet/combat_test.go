package clientnet

import (
	"fmt"
	"net"
	"testing"
	"time"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

func TestSendHitUsesDelphiPackedCoordinatesAndDirection(t *testing.T) {
	idents := []uint16{
		wire.CMHit, wire.CMHeavyHit, wire.CMBigHit, wire.CMPowerHit,
		wire.CMLongHit, wire.CMWideHit, wire.CMFireHit, wire.CMCrsHit, wire.CMTwinHit,
	}
	for _, ident := range idents {
		t.Run(fmt.Sprintf("ident_%d", ident), func(t *testing.T) {
			serverConn, clientConn := net.Pipe()
			defer serverConn.Close()
			client := New(clientConn)
			defer client.Close()
			if err := client.SendHit(ident, 0x1234, 0x5678, 6); err != nil {
				t.Fatal(err)
			}
			_ = serverConn.SetReadDeadline(time.Now().Add(time.Second))
			buf := make([]byte, 128)
			n, err := serverConn.Read(buf)
			if err != nil {
				t.Fatal(err)
			}
			var scanner wire.FrameScanner
			payloads, overflow := scanner.Feed(buf[:n], true, nil)
			if overflow || len(payloads) != 1 {
				t.Fatalf("frame parse: payloads=%d overflow=%v", len(payloads), overflow)
			}
			msg := wire.DecodeMessage(payloads[0])
			wantXY := uint32(0x1234) | uint32(0x5678)<<16
			if msg.Ident != ident || uint32(msg.Recog) != wantXY || msg.Param != 0 || msg.Tag != 6 || msg.Series != 0 {
				t.Fatalf("message=%+v, want ident=%d xy=%08x dir=6", msg, ident, wantXY)
			}
		})
	}
}

func TestSendHitRejectsUnsupportedInput(t *testing.T) {
	serverConn, clientConn := net.Pipe()
	defer serverConn.Close()
	client := New(clientConn)
	defer client.Close()

	for _, tc := range []struct {
		name string
		ident uint16
		x, y int
		dir uint16
	}{
		{"unsupported message", 999, 1, 2, 0},
		{"negative x", wire.CMHit, -1, 2, 0},
		{"overflow y", wire.CMLongHit, 1, 65536, 0},
		{"invalid direction", wire.CMHit, 1, 2, 8},
	} {
		t.Run(tc.name, func(t *testing.T) {
			if err := client.SendHit(tc.ident, tc.x, tc.y, tc.dir); err == nil {
				t.Fatal("expected validation error")
			}
		})
	}
}


func TestSendSkillSpellMatchesDelphiSendSpellMsg(t *testing.T) {
	for direction := uint16(0); direction < 8; direction++ {
		serverConn, clientConn := net.Pipe(); client := New(clientConn)
		if err := client.SendSkillSpell(12, direction); err != nil { t.Fatal(err) }
		_ = serverConn.SetReadDeadline(time.Now().Add(time.Second)); buf := make([]byte, 128)
		n, err := serverConn.Read(buf); if err != nil { t.Fatal(err) }
		var scanner wire.FrameScanner; payloads, overflow := scanner.Feed(buf[:n], true, nil)
		if overflow || len(payloads) != 1 { t.Fatalf("frame parse: payloads=%d overflow=%v", len(payloads), overflow) }
		msg := wire.DecodeMessage(payloads[0])
		if msg.Ident != wire.CMSpell || msg.Recog != int32(direction) || msg.Param != 0 || msg.Tag != 12 || msg.Series != 0 { t.Fatalf("direction=%d message=%+v", direction, msg) }
		client.Close(); serverConn.Close()
	}
}

func TestSendSkillSpellRejectsInvalidInput(t *testing.T) {
	serverConn, clientConn := net.Pipe(); defer serverConn.Close(); client := New(clientConn); defer client.Close()
	if err := client.SendSkillSpell(0, 0); err == nil { t.Fatal("expected zero skill id to fail") }
	if err := client.SendSkillSpell(12, 8); err == nil { t.Fatal("expected invalid direction to fail") }
}
