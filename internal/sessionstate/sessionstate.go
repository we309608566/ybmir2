// Package sessionstate re-exports the per-runtime state implementation
// shared with the vendored MarfaGo server.
package sessionstate

import upstream "github.com/guozi9999/marfago/sessionstate"

type Store = upstream.Store
type LoginAttempt = upstream.LoginAttempt

func New() *Store { return upstream.New() }
