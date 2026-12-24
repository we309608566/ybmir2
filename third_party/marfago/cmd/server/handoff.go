package server

import (
	"fmt"
	"strings"

	"github.com/guozi9999/marfago/internal/netserver"
	"github.com/guozi9999/marfago/sessionstate"
)

// restoreHandoff rebinds a new Delphi gate connection to the account session
// created by CM_SELECTSERVER. Account and certification must match. The pinned
// Delphi TFrmIDSoc.GetAdmission receives the remote IP but does not compare it
// (its IP equality condition is commented out).
func restoreHandoff(session *netserver.Session, account string, certification int32, state *sessionstate.Store) bool {
	if session == nil || state == nil || certification == 0 {
		return false
	}
	h, ok := state.GetHandoff(certification, account, sessionIP(session.Conn))
	if !ok {
		return false
	}
	session.AccountName = h.AccountName
	session.AccountID = h.AccountID
	session.Certification = h.Certification
	session.State = netserver.StateAuthenticated
	return true
}

// restoreHandoffFromQuery parses Delphi CM_QUERYCHR's
// EncodeString(LoginId + "/" + Certification) body.
func restoreHandoffFromQuery(session *netserver.Session, body string, state *sessionstate.Store) bool {
	parts := strings.SplitN(body, "/", 2)
	if len(parts) != 2 {
		return false
	}
	var certification int32
	if _, err := fmt.Sscanf(parts[1], "%d", &certification); err != nil {
		return false
	}
	return restoreHandoff(session, strings.TrimSpace(parts[0]), certification, state)
}
