package client

import (
	"fmt"

	"github.com/we309608566/ybmir2/internal/gameassets"
)

// PrepareMonsterActorFromAssets prepares one verified race-10 monster frame.
func PrepareMonsterActorFromAssets(assets *gameassets.MonsterActorAssets, frameIndex int) (*PreparedHumanActor, error) {
	if assets == nil {
		return nil, fmt.Errorf("monster actor: asset manager is nil")
	}
	body, err := assets.Frame(frameIndex)
	if err != nil {
		return nil, err
	}
	return &PreparedHumanActor{Body: body, WeaponOrder: 0, ShowWeapon: false}, nil
}
