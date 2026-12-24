package server

import (
	"net"
	"testing"

	"github.com/guozi9999/marfago/internal/netserver"
	"github.com/guozi9999/marfago/sessionstate"
)

func TestRestoreHandoffFromDelphiCharacterQuery(t *testing.T) {
	clientConn, serverConn := net.Pipe()
	defer clientConn.Close()
	defer serverConn.Close()

	store := sessionstate.New()
	store.PutHandoff(sessionstate.Handoff{
		AccountName: "hero",
		AccountID: 42,
		Certification: 98765,
		RemoteIP: sessionIP(serverConn),
	})
	session := &netserver.Session{Conn: serverConn, State: netserver.StateConnected}

	if !restoreHandoffFromQuery(session, "HERO/98765", store) {
		t.Fatal("valid account/IP/certification handoff was rejected")
	}
	if session.AccountName != "hero" || session.AccountID != 42 ||
		session.Certification != 98765 || session.State != netserver.StateAuthenticated {
		t.Fatalf("session identity not restored: %+v", session)
	}
}

func TestRestoreHandoffAllowsRemoteIPChangeLikeDelphiAdmission(t *testing.T) {
	clientConn, serverConn := net.Pipe()
	defer clientConn.Close()
	defer serverConn.Close()

	store := sessionstate.New()
	store.PutHandoff(sessionstate.Handoff{
		AccountName: "hero",
		AccountID: 42,
		Certification: 98765,
		RemoteIP: "192.0.2.10",
	})
	session := &netserver.Session{Conn: serverConn, State: netserver.StateConnected}
	if !restoreHandoffFromQuery(session, "hero/98765", store) {
		t.Fatal("Delphi admission matches account and session ID; remote IP changes must not reject it")
	}
	if session.AccountID != 42 || session.Certification != 98765 {
		t.Fatalf("handoff identity not restored: %+v", session)
	}
}
