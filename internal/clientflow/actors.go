package clientflow

import (
	"encoding/binary"
	"sort"
	"sync"

	"github.com/we309608566/ybmir2/internal/clientnet"
	wire "github.com/guozi9999/marfago/clientprotocol"
)

// applyDelphiActorAppearance mirrors Grobal2.pas feature helpers and
// TPlayScene.NewActor. Feature is packed as race|weapon|hair|dress bytes;
// FeatureEx carries horse|effect in its low word; APPRfeature comes from Feature's high word.
func applyDelphiActorAppearance(actor *ActorEntry) {
	if actor == nil {
		return
	}
	feature := actor.Feature
	featureEx := actor.FeatureEx
	actor.Race = uint8(feature)
	actor.Weapon = uint8(feature >> 8)
	actor.Hair = uint8(feature >> 16)
	actor.Dress = uint8(feature >> 24)
	if actor.Race == 0 {
		actor.Sex = actor.Dress % 2
	} else {
		actor.Sex = 0
	}
	actor.Appearance = uint16(feature >> 16)
	actor.Horse = uint8(featureEx)
	actor.Effect = uint8(featureEx >> 8)
}

// ActorEntry is the collision-relevant subset of a visible Delphi TActor.
// NewActor initializes Visible and HoldPlace to true; Actor.pas does not
// mutate HoldPlace in this source revision. Hide/disappear removes the entry.
type ActorEntry struct {
	RecogID int32
	X, Y int
	PreviousX, PreviousY int
	HasMovementOrigin bool
	ActionRevision uint64
	RushRight bool
	Sequence uint64
	Direction uint8
	Light uint8
	Feature uint32
	FeatureEx uint32
	Status uint32
	HitSpeed int8
	Race uint8
	Sex uint8
	Dress uint8
	Hair uint8
	Weapon uint8
	Appearance uint16
	Horse uint8
	Effect uint8
	WaitForRecogID int32
	WaitForFeature uint32
	WaitForStatus uint32
	ActionIdent uint16
	HitEffectEnabled bool
	HitEffectNumber uint8
	MagLight uint8
	Visible bool
	HoldPlace bool
	Death bool
}

// RunThroughPolicy mirrors Delphi g_boCanRunHuman/Npc/Mon. Defaults are
// false, matching the original client unless server configuration enables
// an individual pass-through category.
type RunThroughPolicy struct {
	Humans bool
	NPCs bool
	Monsters bool
}

type ActorRegistry struct {
	mu sync.RWMutex
	actors map[int32]ActorEntry
	nextSequence uint64
}

func (r *ActorRegistry) ensure() {
	if r.actors == nil {
		r.actors = make(map[int32]ActorEntry)
	}
}

// Apply consumes only the actor-presence/action messages that TPlayScene.SendMsg
// uses to create, update, or remove actors. event.Body begins with TCharDesc
// (Feature, Status), each a little-endian 32-bit value, for these messages.
func (r *ActorRegistry) Apply(event clientnet.Event) {
	if r == nil || event.Control != "" || event.Message.Recog == 0 {
		return
	}
	msg := event.Message
	r.mu.Lock()
	defer r.mu.Unlock()
	r.ensure()

	switch msg.Ident {
	case 29, 30, 803: // SM_HIDE, SM_DISAPPEAR, SM_GHOST all become local SM_HIDE in ClMain.pas.
		if actor, ok := r.actors[msg.Recog]; ok && actor.WaitForRecogID != 0 {
			return
		}
		delete(r.actors, msg.Recog)
		return
	case wire.SMChangeFace:
		actor, ok := r.actors[msg.Recog]
		if !ok || len(event.Body) < 8 {
			return
		}
		target := int32(uint32(msg.Param) | uint32(msg.Tag)<<16)
		if target == 0 {
			return
		}
		body := []byte(event.Body)
		actor.WaitForRecogID = target
		actor.WaitForFeature = binary.LittleEndian.Uint32(body[0:4])
		actor.WaitForStatus = binary.LittleEndian.Uint32(body[4:8])
		r.actors[msg.Recog] = actor
		return
	case wire.SMFeatureChanged:
		actor, ok := r.actors[msg.Recog]
		if !ok {
			return
		}
		actor.Feature = uint32(msg.Param) | uint32(msg.Tag)<<16
		actor.FeatureEx = uint32(msg.Series)
		applyDelphiActorAppearance(&actor)
		r.actors[msg.Recog] = actor
		return
	case wire.SMCharStatusChanged:
		actor, ok := r.actors[msg.Recog]
		if !ok {
			return
		}
		// ClMain.pas passes MakeLong(Param, Tag) as m_nState and
		// Series as the signed ShortInt m_nHitSpeed.
		actor.Status = uint32(msg.Param) | uint32(msg.Tag)<<16
		actor.HitSpeed = int8(msg.Series & 0xff)
		r.actors[msg.Recog] = actor
		return
	case wire.SMNowDeath:
		if actor, ok := r.actors[msg.Recog]; ok {
			actor.Death = true
			actor.ActionIdent = msg.Ident
			actor.PreviousX, actor.PreviousY = actor.X, actor.Y
			actor.HasMovementOrigin = false
			actor.ActionRevision++
			r.actors[msg.Recog] = actor
			return
		}
		// ClMain.pas creates a new actor with SM_DEATH when SM_NOWDEATH
		// arrives before the actor has been observed in the scene.
		msg.Ident = wire.SMDeath
	}

	createsOrUpdates := false
	switch msg.Ident {
	case wire.SMTurn, wire.SMWalk, wire.SMRun, wire.SMHorseRun, wire.SMBackStep,
		wire.SMRush, wire.SMRushKung, wire.SMThrow, wire.SMFireHit, wire.SMHit,
		wire.SMHeavyHit, wire.SMBigHit, wire.SMSpell, wire.SMSitdown, wire.SMPowerHit, wire.SMLongHit,
		wire.SMWideHit, wire.SMCrsHit, wire.SMTwinHit, wire.SMStruck,
		wire.SMDeath, wire.SMSkeleton, wire.SMDigUp, wire.SMAlive:
		createsOrUpdates = true
	default:
		return
	}
	if !createsOrUpdates || len(event.Body) < 8 {
		return
	}

	feature := binary.LittleEndian.Uint32([]byte(event.Body)[0:4])
	status := binary.LittleEndian.Uint32([]byte(event.Body)[4:8])
	actor, existed := r.actors[msg.Recog]
	targetX, targetY := int(msg.Param), int(msg.Tag)
	actor.PreviousX, actor.PreviousY = actor.X, actor.Y
	actor.HasMovementOrigin = existed && (actor.X != targetX || actor.Y != targetY)
	if !existed {
		actor.PreviousX, actor.PreviousY = targetX, targetY
		actor.HasMovementOrigin = false
	}
	switch msg.Ident {
	case wire.SMWalk, wire.SMRun, wire.SMHorseRun, wire.SMBackStep, wire.SMRush, wire.SMRushKung:
		// Preserve the last server-confirmed tile as the animation origin.
	default:
		actor.PreviousX, actor.PreviousY = targetX, targetY
		actor.HasMovementOrigin = false
	}
	actor.ActionRevision++
	if !existed {
		r.nextSequence++
		actor.Sequence = r.nextSequence
	}
	if msg.Ident == wire.SMRush {
		actor.RushRight = !actor.RushRight
	}
	actor.RecogID = msg.Recog
	actor.X, actor.Y = targetX, targetY
	actor.Direction = uint8(msg.Series & 0xff)
	actor.Light = uint8(msg.Series >> 8)
	actor.Feature, actor.Status = feature, status
	// NewActor initializes m_nFeature/m_btRace and derives human sex from
	// dress parity. m_nFeatureEx remains zero until SM_FEATURECHANGED.
	actor.FeatureEx = 0
	applyDelphiActorAppearance(&actor)
	actor.ActionIdent = msg.Ident
	// Actor.pas selects the thrusting hit overlay on SM_LONGHIT.
	// The effect number and MagLight are source values, not guessed WIL indices.
	actor.HitEffectEnabled = msg.Ident == wire.SMLongHit
	actor.HitEffectNumber = 0
	actor.MagLight = 0
	if actor.HitEffectEnabled {
		actor.HitEffectNumber = 2
		actor.MagLight = 2
	}
	actor.Visible = true
	actor.HoldPlace = true
	if msg.Ident == wire.SMDeath || msg.Ident == wire.SMSkeleton {
		actor.Death = true
	} else if msg.Ident == wire.SMAlive {
		actor.Death = false
	}
	r.actors[msg.Recog] = actor
}

// AppendEntries appends a stable actor snapshot into caller-owned storage.
// The caller may reuse dst between ticks to avoid repeated allocations.
func (r *ActorRegistry) AppendEntries(dst []ActorEntry) []ActorEntry {
	dst = dst[:0]
	if r == nil {
		return dst
	}
	r.mu.RLock()
	for _, actor := range r.actors {
		dst = append(dst, actor)
	}
	r.mu.RUnlock()
	sort.Slice(dst, func(i, j int) bool {
		if dst[i].Sequence == dst[j].Sequence {
			return dst[i].RecogID < dst[j].RecogID
		}
		return dst[i].Sequence < dst[j].Sequence
	})
	return dst
}

// Entries returns a stable snapshot for callers that do not own reusable storage.
func (r *ActorRegistry) Entries() []ActorEntry {
	return r.AppendEntries(nil)
}

// BlockedAt mirrors Delphi PlayScene.CrashMan (walk) and CrashManEx (run).
// Walk always blocks on a visible, holding, living actor. Run can selectively
// pass humans, merchants (NPCs), and monsters according to RunThroughPolicy.
func (r *ActorRegistry) BlockedAt(x, y int, running bool, policy RunThroughPolicy) bool {
	if r == nil {
		return false
	}
	r.mu.RLock()
	defer r.mu.RUnlock()
	for _, actor := range r.actors {
		if !actor.Visible || !actor.HoldPlace || actor.Death || actor.X != x || actor.Y != y {
			continue
		}
		if running {
			switch {
			case actor.Race == 0 && policy.Humans:
				continue
			case actor.Race == 50 && policy.NPCs:
				continue
			case actor.Race > 0 && actor.Race != 50 && policy.Monsters:
				continue
			}
		}
		return true
	}
	return false
}
 
// CompleteChangeFace must be called only after the source actor reaches
// TActor.IsIdle. It mirrors PlayScn's deferred SM_CHANGEFACE replacement.
func (r *ActorRegistry) CompleteChangeFace(recogID int32) bool {
	if r == nil || recogID == 0 {
		return false
	}
	r.mu.Lock()
	defer r.mu.Unlock()

	actor, ok := r.actors[recogID]
	if !ok || actor.WaitForRecogID == 0 {
		return false
	}
	targetID := actor.WaitForRecogID
	if _, exists := r.actors[targetID]; !exists {
		replacement := ActorEntry{
			RecogID: targetID,
			Sequence: actor.Sequence,
			ActionRevision: actor.ActionRevision + 1,
			X:       actor.X,
			Y:       actor.Y,
			Direction: actor.Direction,
			Light:     actor.Light,
			Feature:   actor.WaitForFeature,
			Status:    actor.WaitForStatus,
			ActionIdent: wire.SMTurn,
			Visible:    true,
			HoldPlace:  true,
		}
		applyDelphiActorAppearance(&replacement)
		r.actors[targetID] = replacement
	}
	delete(r.actors, recogID)
	return true
}

func (r *ActorRegistry) Reset() {
	if r == nil {
		return
	}
	r.mu.Lock()
	r.actors = make(map[int32]ActorEntry)
	r.nextSequence = 0
	r.mu.Unlock()
}
