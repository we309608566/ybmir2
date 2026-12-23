// Package sessionstate owns connection-scoped throttles and character-query
// state. A Store belongs to one server runtime; it deliberately contains no
// package-level mutable state so multiple embedded runtimes remain isolated.
package sessionstate

import (
	"sync"
	"time"
)

type throttleKey struct {
	sessionID int64
	tag       string
}

// Store tracks login/message throttles and the Delphi boChrQueryed state.
// Create one Store per server runtime and call ClearSession on disconnect.
type Store struct {
	mu           sync.Mutex
	messageTimes map[throttleKey]time.Time
	charTimes    map[int64]time.Time
	charQueried  map[int64]bool
	loginAttempts map[string]LoginAttempt
}

// New returns an initialized session state store.
func New() *Store {
	return &Store{
		messageTimes: make(map[throttleKey]time.Time),
		charTimes:    make(map[int64]time.Time),
		charQueried:  make(map[int64]bool),
		loginAttempts: make(map[string]LoginAttempt),
	}
}

// AllowMessage reports whether this message class is outside its throttle
// interval. A permitted attempt records now, matching the upstream semantics.
func (s *Store) AllowMessage(sessionID int64, tag string, interval time.Duration, now time.Time) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	key := throttleKey{sessionID: sessionID, tag: tag}
	if last, ok := s.messageTimes[key]; ok && now.Sub(last) <= interval {
		return false
	}
	s.messageTimes[key] = now
	return true
}

// AllowCharacterAction shares one timestamp across query/create/delete
// operations, matching Delphi dwChrTick semantics.
func (s *Store) AllowCharacterAction(sessionID int64, interval time.Duration, now time.Time) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	if last, ok := s.charTimes[sessionID]; ok && now.Sub(last) <= interval {
		return false
	}
	s.charTimes[sessionID] = now
	return true
}

// SetCharacterQueried updates the Delphi boChrQueryed state.
func (s *Store) SetCharacterQueried(sessionID int64, queried bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if queried {
		s.charQueried[sessionID] = true
		return
	}
	delete(s.charQueried, sessionID)
}

// CharacterQueried reports whether this session has successfully queried
// its character list and is therefore allowed to proceed to character actions.
func (s *Store) CharacterQueried(sessionID int64) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.charQueried[sessionID]
}

// ClearSession releases every state entry owned by a disconnected session.
func (s *Store) ClearSession(sessionID int64) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for key := range s.messageTimes {
		if key.sessionID == sessionID {
			delete(s.messageTimes, key)
		}
	}
	delete(s.charTimes, sessionID)
	delete(s.charQueried, sessionID)
}
