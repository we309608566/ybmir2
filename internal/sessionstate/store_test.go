package sessionstate

import (
	"testing"
	"time"
)

func TestMessageThrottleAndSessionCleanup(t *testing.T) {
	store := New()
	now := time.Unix(100, 0)
	if !store.AllowMessage(7, "register", 5*time.Second, now) {
		t.Fatal("first message should be allowed")
	}
	if store.AllowMessage(7, "register", 5*time.Second, now.Add(5*time.Second)) {
		t.Fatal("message at interval boundary should remain throttled")
	}
	if !store.AllowMessage(7, "password", 5*time.Second, now.Add(time.Second)) {
		t.Fatal("different message class should have an independent throttle")
	}
	if !store.AllowMessage(8, "register", 5*time.Second, now.Add(time.Second)) {
		t.Fatal("different session should have an independent throttle")
	}

	store.ClearSession(7)
	if !store.AllowMessage(7, "register", 5*time.Second, now.Add(2*time.Second)) {
		t.Fatal("cleared session should not retain throttle state")
	}
	if store.AllowMessage(8, "register", 5*time.Second, now.Add(2*time.Second)) {
		t.Fatal("clearing one session must not clear another session")
	}
}

func TestCharacterActionsShareThrottleAndQueryState(t *testing.T) {
	store := New()
	now := time.Unix(200, 0)
	if !store.AllowCharacterAction(11, 200*time.Millisecond, now) {
		t.Fatal("first character action should be allowed")
	}
	// Query/create/delete use one timestamp; the interval threshold is
	// message-specific. Use the query threshold again to verify shared state.
	if store.AllowCharacterAction(11, 200*time.Millisecond, now.Add(150*time.Millisecond)) {
		t.Fatal("character actions should share one timestamp")
	}
	if !store.AllowCharacterAction(12, time.Second, now) {
		t.Fatal("another session should be independent")
	}

	if store.CharacterQueried(11) {
		t.Fatal("query state should initially be false")
	}
	store.SetCharacterQueried(11, true)
	if !store.CharacterQueried(11) {
		t.Fatal("query state should be true after successful query")
	}
	store.ClearSession(11)
	if store.CharacterQueried(11) {
		t.Fatal("query state should be cleared on disconnect")
	}
	if !store.AllowCharacterAction(11, time.Second, now.Add(time.Second)) {
		t.Fatal("character throttle should be cleared on disconnect")
	}
}

func TestStoresAreIsolated(t *testing.T) {
	first, second := New(), New()
	now := time.Unix(300, 0)
	if !first.AllowMessage(1, "login", time.Minute, now) {
		t.Fatal("first store should allow initial message")
	}
	if !second.AllowMessage(1, "login", time.Minute, now) {
		t.Fatal("second store must not share state with first store")
	}
	first.SetCharacterQueried(1, true)
	if second.CharacterQueried(1) {
		t.Fatal("character query state leaked between stores")
	}
}
