package clientflow

import (
	"encoding/binary"
	"strconv"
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
	movement := registry.Entries()[0]
	if movement.PreviousX != 5 || movement.PreviousY != 5 || movement.X != 6 || movement.Y != 5 ||
		!movement.HasMovementOrigin || movement.ActionRevision != 2 {
		t.Fatalf("walk transition state = %+v; want origin (5,5), target (6,5), revision 2", movement)
	}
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

func TestActorRegistryNowDeathStartsNewActionRevision(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 98, 4, 7, 12))
	registry.Apply(actorEvent(wire.SMWalk, 98, 5, 7, 12))
	before := registry.Entries()[0]
	if !before.HasMovementOrigin {
		t.Fatal("second observed actor action should retain movement origin")
	}
	registry.Apply(actorEvent(wire.SMNowDeath, 98, 5, 7, 12))
	after := registry.Entries()[0]
	if !after.Death || after.ActionIdent != wire.SMNowDeath || after.ActionRevision != before.ActionRevision+1 {
		t.Fatalf("SM_NOWDEATH transition = %+v; previous action %+v", after, before)
	}
	if after.HasMovementOrigin || after.PreviousX != after.X || after.PreviousY != after.Y {
		t.Fatalf("immediate death must clear stale movement origin: %+v", after)
	}
}

func TestActorRegistryDefersAllDelphiHideVariantsDuringChangeFace(t *testing.T) {
	for _, ident := range []uint16{29, 30, 803} {
		t.Run(strconv.Itoa(int(ident)), func(t *testing.T) {
			var registry ActorRegistry
			registry.Apply(actorEvent(wire.SMWalk, 101, 25, 31, 0))
			body := make([]byte, 8)
			binary.LittleEndian.PutUint32(body[:4], 0x02010400)
			registry.Apply(clientnet.Event{
				Message: wire.MakeDefaultMsg(wire.SMChangeFace, 101, 201, 0, 0),
				Body: string(body),
			})
			registry.Apply(clientnet.Event{Message: wire.MakeDefaultMsg(ident, 101, 0, 0, 0)})
			entries := registry.Entries()
			if len(entries) != 1 || entries[0].WaitForRecogID != 201 {
				t.Fatalf("hide variant %d removed pending change-face actor: %+v", ident, entries)
			}
		})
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
		t.Fatal("truncated SM_NOWDEATH must not create an actor")
	}
	registry.Apply(actorEvent(wire.SMNowDeath, 99, 2, 3, 12))
	entries := registry.Entries()
	if len(entries) != 1 || entries[0].RecogID != 99 || entries[0].ActionIdent != wire.SMDeath || !entries[0].Death {
		t.Fatalf("unseen SM_NOWDEATH should follow Delphi's new-actor SM_DEATH path: %+v", entries)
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

func TestActorRegistryDecodesDelphiHumanAppearance(t *testing.T) {
	var registry ActorRegistry
	// MakeHumanFeature(0, 3, 7, 2) packs race, weapon, hair and dress
	// into the four bytes in the order defined by Grobal2.pas.
	feature := uint32(0x03020700)
	registry.Apply(clientnet.Event{
		Message: wire.MakeDefaultMsg(wire.SMTurn, 456, 10, 20, 0),
		Body: string([]byte{
			byte(feature), byte(feature >> 8), byte(feature >> 16), byte(feature >> 24),
			0x34, 0x12, 0, 0,
		}),
	})
	entries := registry.Entries()
	if len(entries) != 1 { t.Fatalf("actor count = %d, want 1", len(entries)) }
	got := entries[0]
	if got.Race != 0 || got.Dress != 3 || got.Sex != 1 || got.Hair != 2 || got.Weapon != 7 {
		t.Fatalf("decoded human appearance = race:%d dress:%d sex:%d hair:%d weapon:%d", got.Race, got.Dress, got.Sex, got.Hair, got.Weapon)
	}
	if got.FeatureEx != 0 || got.Horse != 0 || got.Effect != 0 {
		t.Fatalf("new actor feature extension = %#x horse:%d effect:%d; NewActor defaults FeatureEx to zero", got.FeatureEx, got.Horse, got.Effect)
	}

	registry.Apply(clientnet.Event{
		Message: wire.MakeDefaultMsg(wire.SMFeatureChanged, 456, 0x0700, 0x0302, 0x0905),
	})
	got = registry.Entries()[0]
	if got.Horse != 5 || got.Effect != 9 || got.Status != 0x1234 {
		t.Fatalf("feature extension update = horse:%d effect:%d status:%#x", got.Horse, got.Effect, got.Status)
	}
}

func TestActorRegistryDefersHideUntilChangeFaceCompletes(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMWalk, 100, 25, 31, 0))
	feature := uint32(0x02010400) // human, weapon 4, hair 1, dress 2
	body := make([]byte, 8)
	binary.LittleEndian.PutUint32(body[:4], feature)
	binary.LittleEndian.PutUint32(body[4:], 0x7788)
	registry.Apply(clientnet.Event{
		Message: wire.MakeDefaultMsg(wire.SMChangeFace, 100, 200, 0, 0),
		Body: string(body),
	})
	registry.Apply(clientnet.Event{Message: wire.MakeDefaultMsg(29, 100, 0, 0, 0)})
	if got := registry.Entries(); len(got) != 1 || got[0].RecogID != 100 || got[0].WaitForRecogID != 200 {
		t.Fatalf("SM_HIDE removed actor with pending change-face: %+v", got)
	}
	if registry.CompleteChangeFace(100) != true {
		t.Fatal("CompleteChangeFace() = false, want true")
	}
	entries := registry.Entries()
	if len(entries) != 1 || entries[0].RecogID != 200 {
		t.Fatalf("actors after change-face completion = %+v, want replacement recog 200", entries)
	}
	got := entries[0]
	if got.X != 25 || got.Y != 31 || got.Direction != 3 || got.Feature != feature || got.Status != 0x7788 {
		t.Fatalf("replacement actor did not preserve source fields: %+v", got)
	}
	if got.Dress != 2 || got.Sex != 0 || got.Hair != 1 || got.Weapon != 4 {
		t.Fatalf("replacement appearance decode = %+v", got)
	}
	if registry.CompleteChangeFace(100) {
		t.Fatal("second CompleteChangeFace() must be a no-op")
	}
}

func TestActorRegistryPreservesDelphiActorCreationOrder(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMWalk, 20, 10, 10, 0))
	registry.Apply(actorEvent(wire.SMWalk, 10, 11, 10, 0))
	entries := registry.Entries()
	if len(entries) != 2 {
		t.Fatalf("actor count = %d, want 2", len(entries))
	}
	if entries[0].RecogID != 20 || entries[1].RecogID != 10 {
		t.Fatalf("actor order = [%d,%d], want insertion order [20,10]", entries[0].RecogID, entries[1].RecogID)
	}
	if entries[0].Sequence == 0 || entries[1].Sequence <= entries[0].Sequence {
		t.Fatalf("actor sequence values = [%d,%d], want increasing nonzero order", entries[0].Sequence, entries[1].Sequence)
	}
	if entries[0].ActionRevision != 1 || entries[1].ActionRevision != 1 {
		t.Fatalf("initial action revisions = [%d,%d], want [1,1]", entries[0].ActionRevision, entries[1].ActionRevision)
	}
	registry.Apply(actorEvent(wire.SMTurn, 20, 10, 10, 0))
	entries = registry.Entries()
	if entries[0].RecogID != 20 || entries[0].ActionRevision != 2 {
		t.Fatalf("updated first actor = %+v; action revision must advance without changing creation order", entries[0])
	}
	if entries[1].RecogID != 10 || entries[1].ActionRevision != 1 {
		t.Fatalf("second actor unexpectedly changed: %+v", entries[1])
	}
}

func TestActorRegistryTracksRushAlternationForRemoteActors(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 77, 20, 21, 0))
	before := registry.Entries()[0]
	if before.RushRight || before.ActionRevision != 1 {
		t.Fatalf("initial actor rush state = %+v", before)
	}
	registry.Apply(actorEvent(wire.SMRush, 77, 22, 21, 0))
	after := registry.Entries()[0]
	if !after.RushRight || after.ActionIdent != wire.SMRush || after.ActionRevision != 2 {
		t.Fatalf("first rush state = %+v, want right toggle and revision 2", after)
	}
	if !after.HasMovementOrigin || after.PreviousX != 20 || after.X != 22 {
		t.Fatalf("first rush movement origin = %+v, want source x=20 and target x=22", after)
	}
	registry.Apply(actorEvent(wire.SMRush, 77, 23, 21, 0))
	after = registry.Entries()[0]
	if after.RushRight || after.ActionRevision != 3 {
		t.Fatalf("second rush state = %+v, want left toggle and revision 3", after)
	}
}

func TestActorRegistryAppendEntriesReusesCallerCapacity(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 3, 10, 10, 0))
	registry.Apply(actorEvent(wire.SMTurn, 1, 11, 10, 0))
	dst := make([]ActorEntry, 0, 4)
	before := &dst[:1][0]
	got := registry.AppendEntries(dst)
	after := &got[:1][0]
	if before != after {
		t.Fatal("AppendEntries allocated a new backing array despite sufficient caller capacity")
	}
	if len(got) != 2 || got[0].RecogID != 3 || got[1].RecogID != 1 {
		t.Fatalf("appended actor entries = %+v, want stable insertion order [3,1]", got)
	}
}

func TestActorRegistryTracksHitAndStruckActions(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 91, 12, 13, 0))
	registry.Apply(actorEvent(wire.SMHit, 91, 12, 13, 0))
	got := registry.Entries()[0]
	if got.ActionIdent != wire.SMHit || got.ActionRevision != 2 {
		t.Fatalf("hit action state = %+v, want SM_HIT revision 2", got)
	}
	registry.Apply(actorEvent(wire.SMStruck, 91, 12, 13, 0))
	got = registry.Entries()[0]
	if got.ActionIdent != wire.SMStruck || got.ActionRevision != 3 {
		t.Fatalf("struck action state = %+v, want SM_STRUCK revision 3", got)
	}
}

func TestActorRegistryTracksSourceMappedCombatActions(t *testing.T) {
	var registry ActorRegistry
	registry.Apply(actorEvent(wire.SMTurn, 92, 12, 13, 0))
	actions := []uint16{
		wire.SMThrow, wire.SMFireHit, wire.SMHit, wire.SMHeavyHit, wire.SMBigHit,
		wire.SMSpell, wire.SMSitdown, wire.SMPowerHit, wire.SMLongHit,
		wire.SMWideHit, wire.SMCrsHit, wire.SMTwinHit, wire.SMStruck,
	}
	for i, action := range actions {
		registry.Apply(actorEvent(action, 92, 12, 13, 0))
		got := registry.Entries()[0]
		if got.ActionIdent != action || got.ActionRevision != uint64(i+2) {
			t.Fatalf("action %d state = %+v, want ident %d revision %d", i, got, action, i+2)
		}
		if action == wire.SMLongHit {
			if !got.HitEffectEnabled || got.HitEffectNumber != 2 || got.MagLight != 2 {
				t.Fatalf("SM_LONGHIT effect state = %+v, want enabled effect 2 / MagLight 2", got)
			}
		} else if got.HitEffectEnabled || got.HitEffectNumber != 0 || got.MagLight != 0 {
			t.Fatalf("non-thrust action %d retained thrust effect state: %+v", action, got)
		}
	}
}
