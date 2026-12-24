package clientflow

import (
	"encoding/binary"
	"testing"

	"github.com/we309608566/ybmir2/internal/clientnet"
	wire "github.com/guozi9999/marfago/clientprotocol"
)

func actorEvent(id uint16, recog int32, x, y int, race uint8) clientnet.Event {
	body := make([]byte, 8)
	binary.LittleEndian.PutUint32(body[0:4], uint32(race))
	binary.LittleEndian.PutUint32(body[4:8], 0x1234)
	return clientnet.Event{
		Message: wire.MakeDefaultMsg(id, recog, uint16(x), uint16(y), uint16(3|(7<<8))),
		Body: string(body),
	}
}

func TestActorRegistryTracksVisibleHoldingActors(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 11, 20, 30, 0))
	if got := registry.Entries(); len(got) != 1 || got[0].RecogID != 11 || got[0].Race != 0 ||
		got[0].X != 20 || got[0].Y != 30 || !got[0].Visible || !got[0].HoldPlace {
		t.Fatalf("actor snapshot = %+v", got)
	}
	if !registry.BlockedAt(20, 30, false, RunThroughPolicy{}) {
		t.Fatal("visible living actor must block ordinary walk")
	}
	if registry.BlockedAt(20, 31, false, RunThroughPolicy{}) {
		t.Fatal("different tile must not be blocked")
	}
}

func TestActorRegistryAppliesDelphiRunThroughCategories(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 1, 1, 1, 0))  // human
	registry.Apply(actorEvent(wire.SMTurn, 2, 2, 2, 50)) // merchant
	registry.Apply(actorEvent(wire.SMTurn, 3, 3, 3, 12)) // monster

	cases := []struct {
		name string
		x, y int
		policy RunThroughPolicy
		wantBlocked bool
	}{
		{"human default", 1, 1, RunThroughPolicy{}, true},
		{"human pass-through", 1, 1, RunThroughPolicy{Humans:true}, false},
		{"merchant default", 2, 2, RunThroughPolicy{}, true},
		{"merchant pass-through", 2, 2, RunThroughPolicy{NPCs:true}, false},
		{"monster default", 3, 3, RunThroughPolicy{}, true},
		{"monster pass-through", 3, 3, RunThroughPolicy{Monsters:true}, false},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := registry.BlockedAt(tc.x, tc.y, true, tc.policy); got != tc.wantBlocked {
				t.Fatalf("BlockedAt() = %v, want %v", got, tc.wantBlocked)
			}
		})
	}
	if !registry.BlockedAt(1, 1, false, RunThroughPolicy{Humans:true}) {
		t.Fatal("run-through options must not affect normal walk")
	}
}

func TestActorRegistryUpdatesMovementDeathAndRemoval(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 22, 5, 5, 12))
	registry.Apply(actorEvent(wire.SMWalk, 22, 6, 5, 12))
	if !registry.BlockedAt(6, 5, false, RunThroughPolicy{}) || registry.BlockedAt(5, 5, false, RunThroughPolicy{}) {
		t.Fatal("walk action must update actor's authoritative tile")
	}
	registry.Apply(actorEvent(wire.SMDeath, 22, 6, 5, 12))
	if registry.BlockedAt(6, 5, false, RunThroughPolicy{}) {
		t.Fatal("dead actor must not block movement")
	}
	registry.Apply(actorEvent(wire.SMAlive, 22, 6, 5, 12))
	if !registry.BlockedAt(6, 5, false, RunThroughPolicy{}) {
		t.Fatal("SM_ALIVE must restore living actor collision")
	}
	registry.Apply(clientnet.Event{Message:wire.MakeDefaultMsg(29,22,0,0,0)})
	if len(registry.Entries()) != 0 {
		t.Fatal("SM_HIDE must remove actor")
	}
}

func TestActorRegistryIgnoresMalformedAndUnknownActorUpdates(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(clientnet.Event{Message:wire.MakeDefaultMsg(wire.SMWalk, 99, 2, 3, 0), Body:"short"})
	if len(registry.Entries()) != 0 {
		t.Fatal("truncated actor descriptor must not create a collision actor")
	}
	registry.Apply(clientnet.Event{Message:wire.MakeDefaultMsg(wire.SMNowDeath, 99, 2, 3, 0), Body:""})
	if len(registry.Entries()) != 0 {
		t.Fatal("SM_NOWDEATH must not create an unknown actor")
	}
}

func TestControllerCollectsOnlyOtherActorsDuringGame(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	controller.state = StateInGame
	controller.playerEntry.RecogID = 77

	if err := controller.HandleEvent(actorEvent(wire.SMTurn, 88, 9, 10, 12)); err != nil {
		t.Fatal(err)
	}
	if err := controller.HandleEvent(actorEvent(wire.SMTurn, 77, 9, 11, 0)); err != nil {
		t.Fatal(err)
	}
	entries := controller.ActorEntries()
	if len(entries) != 1 || entries[0].RecogID != 88 {
		t.Fatalf("controller actor snapshot = %+v; self actor must remain in PlayerEntry", entries)
	}
	if !controller.ActorBlockedAt(9, 10, false, RunThroughPolicy{}) {
		t.Fatal("server-observed other actor should block the occupied tile")
	}
}

func TestActorRegistryAppliesCharacterStatusChanged(t *testing.T) {
	var registry ActorRegistry
	body := string([]byte{0, 0, 0, 0, 0, 0, 0, 0})
	registry.Apply(clientnet.Event{
		Message: wire.MakeDefaultMsg(wire.SMWalk, 99, 10, 20, 2),
		Body: body,
	})
	registry.Apply(clientnet.Event{
		Message: wire.MakeDefaultMsg(wire.SMCharStatusChanged, 99, 0x1234, 0x5678, 0x00fe),
	})
	entries := registry.Entries()
	if len(entries) != 1 {
		t.Fatalf("actor count = %d, want 1", len(entries))
	}
	got := entries[0]
	if got.Status != 0x56781234 {
		t.Fatalf("actor status = %#08x, want %#08x", got.Status, uint32(0x56781234))
	}
	if got.HitSpeed != -2 {
		t.Fatalf("actor hit speed = %d, want -2", got.HitSpeed)
	}
	if got.Race != 0 {
		t.Fatalf("character status update changed race = %d, want unchanged 0", got.Race)
	}
}

func TestActorRegistryFeatureChangedPreservesCharacterState(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 123, 10, 20, 0))
	before := registry.Entries()[0]
	if before.Status != 0x1234 {
		t.Fatalf("initial actor status = %#x, want %#x", before.Status, uint32(0x1234))
	}
	registry.Apply(clientnet.Event{
		Message: wire.MakeDefaultMsg(wire.SMFeatureChanged, 123, 0x1234, 0x5678, 0xabcd),
	})
	entries := registry.Entries()
	if len(entries) != 1 { t.Fatalf("actor count = %d, want 1", len(entries)) }
	got := entries[0]
	if got.Feature != 0x56781234 {
		t.Fatalf("feature = %#x, want %#x", got.Feature, uint32(0x56781234))
	}
	if got.FeatureEx != 0xabcd {
		t.Fatalf("feature extension = %#x, want %#x", got.FeatureEx, uint32(0xabcd))
	}
	if got.Status != before.Status {
		t.Fatalf("character state changed from %#x to %#x during feature update", before.Status, got.Status)
	}
}
