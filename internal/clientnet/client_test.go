package clientnet

import (
	"net"
	"strings"
	"testing"
	"time"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

func TestSendLoginUsesDelphiMessageAndSequencedFrame(t *testing.T) {
	serverConn, clientConn := net.Pipe()
	defer serverConn.Close()
	client := New(clientConn)
	defer client.Close()

	if err := client.SendLogin("HeRo", "secret"); err != nil {
		t.Fatal(err)
	}
	_ = serverConn.SetReadDeadline(time.Now().Add(time.Second))
	buf := make([]byte, 1024)
	n, err := serverConn.Read(buf)
	if err != nil {
		t.Fatal(err)
	}
	frame := string(buf[:n])
	if !strings.HasPrefix(frame, "#1") || !strings.HasSuffix(frame, "!") {
		t.Fatalf("unexpected Delphi frame %q", frame)
	}

	var scanner wire.FrameScanner
	payloads, overflow := scanner.Feed(buf[:n], true, nil)
	if overflow || len(payloads) != 1 {
		t.Fatalf("payloads=%d overflow=%v", len(payloads), overflow)
	}
	payload := payloads[0]
	if len(payload) < wire.DefBlockSize {
		t.Fatalf("short payload: %d", len(payload))
	}
	msg := wire.DecodeMessage(payload[:wire.DefBlockSize])
	if msg.Ident != wire.CMIDPassword {
		t.Fatalf("message ident=%d, want CM_IDPASSWORD", msg.Ident)
	}
	if body := wire.DecodeString(payload[wire.DefBlockSize:]); body != "hero/secret" {
		t.Fatalf("login body=%q", body)
	}
}

func TestReceiveServerMessageAndEchoKeepalive(t *testing.T) {
	serverConn, clientConn := net.Pipe()
	defer serverConn.Close()
	client := New(clientConn)
	defer client.Close()

	want := wire.MakeDefaultMsg(wire.SMPasswdFail, 0, 0, 0, 0)
	serverWrite := make(chan error, 1)
	go func() {
		_, err := serverConn.Write([]byte(wire.FormatServerFrame(wire.EncodeMessage(want) + wire.EncodeString("denied"))))
		serverWrite <- err
	}()

	select {
	case event := <-client.Events():
		if event.Message.Ident != wire.SMPasswdFail || event.Body != "denied" {
			t.Fatalf("unexpected event: %+v", event)
		}
	case <-time.After(time.Second):
		t.Fatal("timed out waiting for server event")
	}
	if err := <-serverWrite; err != nil {
		t.Fatal(err)
	}

	keepaliveWrite := make(chan error, 1)
	go func() {
		_, err := serverConn.Write([]byte{'*'})
		keepaliveWrite <- err
	}()
	if err := <-keepaliveWrite; err != nil {
		t.Fatal(err)
	}
	_ = serverConn.SetReadDeadline(time.Now().Add(time.Second))
	ack := make([]byte, 1)
	if _, err := serverConn.Read(ack); err != nil {
		t.Fatal(err)
	}
	if ack[0] != '*' {
		t.Fatalf("keepalive ack=%q, want '*'", ack[0])
	}
}


func TestSendSelectServerAndRawRunLoginFrames(t *testing.T) {
	serverConn, clientConn := net.Pipe()
	defer serverConn.Close()
	client := New(clientConn)
	defer client.Close()
	_ = serverConn.SetReadDeadline(time.Now().Add(time.Second))

	if err := client.SendSelectServer("Main"); err != nil {
		t.Fatal(err)
	}
	buf := make([]byte, 1024)
	n, err := serverConn.Read(buf)
	if err != nil {
		t.Fatal(err)
	}
	var scanner wire.FrameScanner
	payloads, overflow := scanner.Feed(buf[:n], true, nil)
	if overflow || len(payloads) != 1 {
		t.Fatalf("server-select frame parse failed: %d, %v", len(payloads), overflow)
	}
	payload := payloads[0]
	msg := wire.DecodeMessage(payload[:wire.DefBlockSize])
	if msg.Ident != wire.CMSelectServer || wire.DecodeString(payload[wire.DefBlockSize:]) != "Main" {
		t.Fatalf("unexpected server-select payload: %+v %q", msg, wire.DecodeString(payload[wire.DefBlockSize:]))
	}

	if err := client.SendRunLogin("HERO", "Warrior", 123, 456, 789); err != nil {
		t.Fatal(err)
	}
	n, err = serverConn.Read(buf)
	if err != nil {
		t.Fatal(err)
	}
	payloads, overflow = scanner.Feed(buf[:n], true, nil)
	if overflow || len(payloads) != 1 {
		t.Fatalf("runlogin frame parse failed: %d, %v", len(payloads), overflow)
	}
	if raw := wire.DecodeString(payloads[0]); raw != "**hero/Warrior/123/456/789" {
		t.Fatalf("runlogin payload=%q", raw)
	}
}
