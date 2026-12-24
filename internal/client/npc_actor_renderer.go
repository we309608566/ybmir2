package client

import (
	"fmt"

	"github.com/we309608566/ybmir2/internal/gameassets"
)

// PrepareNpcActorFromAssets prepares a single Delphi TNpcActor body frame.
// NPCs use Npc.wil directly; the common actor frame wrapper lets the existing
// renderer reuse WIL hotspots, texture caching, and indexed-surface composition.
func PrepareNpcActorFromAssets(assets *gameassets.NpcActorAssets, frameIndex int) (*PreparedHumanActor, error) {
	if assets == nil {
		return nil, fmt.Errorf("npc actor: asset manager is nil")
	}
	if err := assets.Load(); err != nil {
		return nil, err
	}
	body, err := assets.Frame(frameIndex)
	if err != nil {
		return nil, err
	}
	return &PreparedHumanActor{Body: body, WeaponOrder: 0, ShowWeapon: false}, nil
}
