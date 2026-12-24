package sessionstate

import (
	"testing"
	"time"
)

func TestBeginCharacterQueryPreservesFirstAndRepeatQuerySemantics(t *testing.T) {
	store := New()
	now := time.Unix(400, 0)

	if !store.BeginCharacterQuery(21, now) {
		t.Fatal("first character query must not be rejected by the repeat-query interval")
	}
	if store.CharacterQueried(21) {
		t.Fatal("beginning a query must not mark it successful")
	}

	store.CompleteCharacterQuery(21)
	if !store.CharacterQueried(21) {
		t.Fatal("successful character-list send must mark the session queried")
	}

	if store.BeginCharacterQuery(21, now.Add(199*time.Millisecond)) {
		t.Fatal("repeat query before 200ms must be rejected")
	}
	if !store.BeginCharacterQuery(21, now.Add(201*time.Millisecond)) {
		t.Fatal("repeat query after 200ms must be allowed")
	}
}

func TestFailedCharacterQueryDoesNotSetQueriedState(t *testing.T) {
	store := New()
	now := time.Unix(500, 0)

	if !store.BeginCharacterQuery(22, now) {
		t.Fatal("first query should be allowed")
	}
	// Simulate sendCharacterList failure: CompleteCharacterQuery is not called.
	if store.CharacterQueried(22) {
		t.Fatal("failed character-list send must leave queried state false")
	}
	if !store.BeginCharacterQuery(22, now.Add(time.Millisecond)) {
		t.Fatal("an unsuccessful first query must not activate repeat-query throttling")
	}
}
