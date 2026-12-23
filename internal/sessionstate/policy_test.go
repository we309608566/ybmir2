package sessionstate

import (
	"testing"
	"time"
)

func TestNamedMessagePoliciesUseIndependentFiveSecondBuckets(t *testing.T) {
	store := New()
	now := time.Unix(600, 0)

	if !store.AllowRegistration(31, now) {
		t.Fatal("first registration should be allowed")
	}
	if store.AllowRegistration(31, now.Add(5*time.Second)) {
		t.Fatal("registration at the five-second boundary must be throttled")
	}
	if !store.AllowPasswordChange(31, now.Add(time.Second)) {
		t.Fatal("password change must use an independent throttle bucket")
	}
	if !store.AllowAccountUpdate(31, now.Add(2*time.Second)) {
		t.Fatal("account update must use an independent throttle bucket")
	}
}

func TestCharacterMutationAndSelectionStateTransitions(t *testing.T) {
	store := New()
	now := time.Unix(700, 0)

	if store.BeginCharacterSelection(41) {
		t.Fatal("selection must require a successful character query")
	}
	if !store.BeginCharacterQuery(41, now) {
		t.Fatal("first query should be allowed")
	}
	store.CompleteCharacterQuery(41)
	if !store.BeginCharacterSelection(41) {
		t.Fatal("selection should be allowed after successful query")
	}

	// A failed selection does not call CompleteCharacterSelection, so the
	// queried state remains available for a retry.
	if !store.BeginCharacterSelection(41) {
		t.Fatal("failed selection must not consume queried state")
	}
	store.CompleteCharacterSelection(41)
	if store.BeginCharacterSelection(41) {
		t.Fatal("successful selection must consume queried state")
	}

	if !store.BeginCharacterCreate(41, now.Add(2*time.Second)) {
		t.Fatal("create should pass after the shared one-second interval")
	}
	// A successful create clears the queried state; a failed create would
	// leave it untouched because this completion method is success-only.
	store.CompleteCharacterMutation(41)
	if store.BeginCharacterSelection(41) {
		t.Fatal("successful create must require a fresh character query")
	}

	if store.BeginCharacterDelete(41, now.Add(2500*time.Millisecond)) {
		t.Fatal("create and delete must share one character-operation timestamp")
	}
}
