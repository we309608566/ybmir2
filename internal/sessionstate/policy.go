package sessionstate

import (
	"time"
)

// Message throttle tags mirror the upstream handler's independent buckets.
const (
	messageRegistration    = "addnewuser"
	messagePasswordChange  = "changepw"
	messageAccountUpdate   = "updateuser"
)

// AllowRegistration applies CMAddNewUser's connection-scoped five-second
// throttle. The caller should invoke it before processing the request.
func (s *Store) AllowRegistration(sessionID int64, now time.Time) bool {
	return s.AllowMessage(sessionID, messageRegistration, 5*time.Second, now)
}

// AllowPasswordChange applies CMChangePassword's connection-scoped
// five-second throttle.
func (s *Store) AllowPasswordChange(sessionID int64, now time.Time) bool {
	return s.AllowMessage(sessionID, messagePasswordChange, 5*time.Second, now)
}

// AllowAccountUpdate applies CMUpdateUser's connection-scoped five-second
// throttle.
func (s *Store) AllowAccountUpdate(sessionID int64, now time.Time) bool {
	return s.AllowMessage(sessionID, messageAccountUpdate, 5*time.Second, now)
}

// BeginCharacterCreate and BeginCharacterDelete use the same per-session
// timestamp as character queries, with the upstream one-second threshold.
func (s *Store) BeginCharacterCreate(sessionID int64, now time.Time) bool {
	return s.AllowCharacterAction(sessionID, time.Second, now)
}

func (s *Store) BeginCharacterDelete(sessionID int64, now time.Time) bool {
	return s.AllowCharacterAction(sessionID, time.Second, now)
}

// BeginCharacterSelection reports whether the session has completed a
// successful character-list query. Selection consumes that state only after
// the caller's character-selection operation succeeds.
func (s *Store) BeginCharacterSelection(sessionID int64) bool {
	return s.CharacterQueried(sessionID)
}

// CompleteCharacterMutation clears boChrQueryed after a successful create or
// delete, requiring the client to query its character list again.
func (s *Store) CompleteCharacterMutation(sessionID int64) {
	s.SetCharacterQueried(sessionID, false)
}

// CompleteCharacterSelection clears boChrQueryed after successful selection.
func (s *Store) CompleteCharacterSelection(sessionID int64) {
	s.SetCharacterQueried(sessionID, false)
}
