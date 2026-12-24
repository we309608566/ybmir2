package sessionstate

import "time"

const passwordChangeLockout = 180 * time.Second

// LoginAccountLocked applies the configured login lockout window from
// CMIDPassword. The account failure counter is shared with password changes.
func (s *Store) LoginAccountLocked(account string, maxAttempts int, lockoutSeconds int, now time.Time) bool {
	return s.AccountLocked(account, maxAttempts, time.Duration(lockoutSeconds)*time.Second, now)
}

// PasswordChangeAccountLocked applies CMChangePassword's fixed 180-second
// lockout window while sharing the same account failure counter as login.
func (s *Store) PasswordChangeAccountLocked(account string, maxAttempts int, now time.Time) bool {
	return s.AccountLocked(account, maxAttempts, passwordChangeLockout, now)
}

// RecordLoginFailure records a failed CMIDPassword verification.
func (s *Store) RecordLoginFailure(account string, maxAttempts int, now time.Time) {
	s.RecordAccountFailure(account, maxAttempts, now)
}

// RecordPasswordChangeFailure records a failed CMChangePassword verification.
// It intentionally updates the same account record as RecordLoginFailure.
func (s *Store) RecordPasswordChangeFailure(account string, maxAttempts int, now time.Time) {
	s.RecordAccountFailure(account, maxAttempts, now)
}

// CompleteLogin clears shared account failures after successful authentication.
func (s *Store) CompleteLogin(account string) {
	s.ClearAccountFailures(account)
}

// CompletePasswordChange clears shared account failures after a successful
// password update.
func (s *Store) CompletePasswordChange(account string) {
	s.ClearAccountFailures(account)
}
