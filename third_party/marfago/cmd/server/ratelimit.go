package server

import (
	"time"

	"github.com/guozi9999/marfago/sessionstate"
)

// These adapters deliberately require the Store owned by the active server
// runtime. No package-global throttle maps may be shared across runtimes.

func throttleOK(state *sessionstate.Store, sessionID int64, tag string, interval time.Duration) bool {
	return state.AllowMessage(sessionID, tag, interval, time.Now())
}

func chrThrottleOK(state *sessionstate.Store, sessionID int64, minInterval time.Duration) bool {
	return state.AllowCharacterAction(sessionID, minInterval, time.Now())
}

func setChrQueried(state *sessionstate.Store, sessionID int64, queried bool) {
	state.SetCharacterQueried(sessionID, queried)
}

func getChrQueried(state *sessionstate.Store, sessionID int64) bool {
	return state.CharacterQueried(sessionID)
}

func clearSessionThrottles(state *sessionstate.Store, sessionID int64) {
	state.ClearSession(sessionID)
}
