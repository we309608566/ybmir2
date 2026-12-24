package client

import (
	"testing"
	"time"

	"github.com/we309608566/ybmir2/internal/clientflow"
)

func TestCharacterVisualsRemainHiddenWhenNoSlotIsValid(t *testing.T) {
	game := NewGame()
	slots := [2]clientflow.CharacterSlot{}

	game.updateCharacterVisuals(slots, time.Unix(1, 0))

	if game.selectedCharacter != "" {
		t.Fatalf("selected character = %q, want none", game.selectedCharacter)
	}
	for i, visual := range game.characterVisuals {
		if visual.selected || characterPreviewVisible(visual) {
			t.Errorf("empty slot %d unexpectedly has a visible selected preview", i)
		}
	}
}

func TestCharacterVisualsHonorExplicitSelectedSlot(t *testing.T) {
	game := NewGame()
	slots := [2]clientflow.CharacterSlot{
		{Name: "Warrior", Valid: true},
		{Name: "Wizard", Valid: true, Selected: true},
	}

	game.updateCharacterVisuals(slots, time.Unix(1, 0))

	if game.selectedCharacter != "Wizard" {
		t.Fatalf("selected character = %q, want Wizard", game.selectedCharacter)
	}
	if game.characterVisuals[0].selected || !game.characterVisuals[1].selected {
		t.Fatalf("selected visual flags = [%t %t], want [false true]",
			game.characterVisuals[0].selected, game.characterVisuals[1].selected)
	}
	if characterPreviewVisible(game.characterVisuals[0]) || !characterPreviewVisible(game.characterVisuals[1]) {
		t.Fatal("character preview visibility does not match the explicitly selected slot")
	}
}
