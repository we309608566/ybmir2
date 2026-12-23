package sessionstate

import "time"

// LoginAttempt is the account-scoped failed-authentication state shared by
// password login and password change handlers within one server runtime.
type LoginAttempt struct {
	Count    int
	LockTime time.Time
}

// AccountLocked reports whether the account has reached maxAttempts and its
// lock window has not expired. A zero/negative threshold disables locking.
func (s *Store) AccountLocked(account string, maxAttempts int, lockout time.Duration, now time.Time) bool {
	if account == "" || maxAttempts <= 0 || lockout <= 0 {
		return false
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	attempt, ok := s.loginAttempts[account]
	return ok && attempt.Count >= maxAttempts &&
		!attempt.LockTime.IsZero() && now.Sub(attempt.LockTime) < lockout
}

// RecordAccountFailure increments the account failure count. Once the
// threshold is reached, each further failure refreshes the lock start time,
// matching the upstream handler's behavior.
func (s *Store) RecordAccountFailure(account string, maxAttempts int, now time.Time) {
	if account == "" {
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	attempt := s.loginAttempts[account]
	attempt.Count++
	if maxAttempts > 0 && attempt.Count >= maxAttempts {
		attempt.LockTime = now
	}
	s.loginAttempts[account] = attempt
}

// ClearAccountFailures removes the account's failed-authentication state
// after successful authentication or successful password change.
func (s *Store) ClearAccountFailures(account string) {
	if account == "" {
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	delete(s.loginAttempts, account)
}

// AccountAttempt returns a snapshot for diagnostics and deterministic tests.
func (s *Store) AccountAttempt(account string) (LoginAttempt, bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	attempt, ok := s.loginAttempts[account]
	return attempt, ok
}
