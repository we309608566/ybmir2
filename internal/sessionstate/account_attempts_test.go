package sessionstate

import (
	"testing"
	"time"
)

func TestAccountFailureLockoutAndExpiry(t *testing.T) {
	store := New()
	now := time.Unix(900, 0)

	for i := 0; i < 4; i++ {
		store.RecordAccountFailure("player", 5, now.Add(time.Duration(i)*time.Second))
	}
	if store.AccountLocked("player", 5, 60*time.Second, now.Add(4*time.Second)) {
		t.Fatal("account must not lock before threshold")
	}

	lockStarted := now.Add(4 * time.Second)
	store.RecordAccountFailure("player", 5, lockStarted)
	if !store.AccountLocked("player", 5, 60*time.Second, lockStarted.Add(time.Second)) {
		t.Fatal("account should be locked after threshold")
	}
	if store.AccountLocked("player", 5, 60*time.Second, lockStarted.Add(60*time.Second)) {
		t.Fatal("lock must expire at the configured duration boundary")
	}
}

func TestAccountFailuresSharedAcrossAuthFlowsAndClearedOnSuccess(t *testing.T) {
	store := New()
	now := time.Unix(1000, 0)

	store.RecordAccountFailure("shared-account", 3, now)
	store.RecordAccountFailure("shared-account", 3, now.Add(time.Second))
	if store.AccountLocked("shared-account", 3, 180*time.Second, now.Add(2*time.Second)) {
		t.Fatal("account should not lock before third failure")
	}

	// The third failure may originate from either password login or password
	// change; both flows use the same account-keyed store.
	store.RecordAccountFailure("shared-account", 3, now.Add(2*time.Second))
	if !store.AccountLocked("shared-account", 3, 180*time.Second, now.Add(3*time.Second)) {
		t.Fatal("third shared failure should lock the account")
	}
	store.ClearAccountFailures("shared-account")
	if store.AccountLocked("shared-account", 3, 180*time.Second, now.Add(4*time.Second)) {
		t.Fatal("successful authentication must clear the lockout state")
	}
	if _, ok := store.AccountAttempt("shared-account"); ok {
		t.Fatal("cleared account must not retain an attempt record")
	}
}

func TestAccountFailureStateIsIsolatedPerRuntime(t *testing.T) {
	first := New()
	second := New()
	now := time.Unix(1100, 0)

	first.RecordAccountFailure("same-account", 1, now)
	if !first.AccountLocked("same-account", 1, time.Minute, now) {
		t.Fatal("first runtime should have its own lockout state")
	}
	if second.AccountLocked("same-account", 1, time.Minute, now) {
		t.Fatal("second runtime must not observe first runtime's account state")
	}
}
