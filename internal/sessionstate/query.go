package sessionstate

import (
	"time"
)

// BeginCharacterQuery applies the upstream CMQueryChr sequence atomically.
//
// On the first query (queried=false), the upstream handler seeds the shared
// character-operation timestamp with a zero-duration check and does not reject
// the query. On later queries it enforces the 200ms interval. A rejected
// repeat query does not refresh the timestamp.
func (s *Store) BeginCharacterQuery(sessionID int64, now time.Time) bool {
	s.mu.Lock()
	defer s.mu.Unlock()

	if s.charQueried[sessionID] {
		if last, ok := s.charTimes[sessionID]; ok && now.Sub(last) <= 200*time.Millisecond {
			return false
		}
	}

	// Equivalent to the upstream chrThrottleOK(sessionID, 0) on the
	// first query and chrThrottleOK(sessionID, 200ms) on later queries.
	// A zero-duration collision is not expected with wall-clock calls, but
	// preserve the source behavior: a failed throttle check does not update.
	if last, ok := s.charTimes[sessionID]; ok && now.Sub(last) <= 0 {
		return true
	}
	s.charTimes[sessionID] = now
	return true
}

// CompleteCharacterQuery records boChrQueryed only after the character list
// was successfully sent to the client.
func (s *Store) CompleteCharacterQuery(sessionID int64) {
	s.SetCharacterQueried(sessionID, true)
}
