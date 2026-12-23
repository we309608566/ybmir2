package client

import (
	"image"
	"image/color"
	"testing"

	"github.com/we309608566/ybmir2/internal/gameassets"
	"github.com/we309608566/ybmir2/internal/loginui"
)

func sceneAssetsWithFrames(refs []loginui.FrameRef) *gameassets.LoginSceneAssets {
	assets := &gameassets.LoginSceneAssets{
		Frames: make([]gameassets.SceneFrame, 0, len(refs)),
	}
	for _, ref := range refs {
		key := gameassets.FrameKey{Library: string(ref.Library), Index: ref.Index}
		frame := image.NewRGBA(image.Rect(0, 0, 8, 8))
		frame.SetRGBA(3, 4, color.RGBA{R: 255, G: 255, B: 255, A: 255})
		assets.Frames = append(assets.Frames, gameassets.SceneFrame{
			FrameKey: key, Width: 8, Height: 8, Image: frame,
		})
	}
	return assets
}

func TestCharacterSelectionHitTargetsUseDecodedSourceFramesAndAnchors(t *testing.T) {
	refs := make([]loginui.FrameRef, 0, len(loginui.CharacterSelectionButtons))
	for _, button := range loginui.CharacterSelectionButtons {
		refs = append(refs, button.Frame)
	}
	assets := sceneAssetsWithFrames(refs)
	targets := characterSelectionHitTargets(assets)
	if len(targets) != len(loginui.CharacterSelectionButtons) {
		t.Fatalf("hit targets = %d, want %d", len(targets), len(loginui.CharacterSelectionButtons))
	}
	for i, button := range loginui.CharacterSelectionButtons {
		got := targets[i]
		if got.Name != button.Name {
			t.Errorf("target %d name = %q, want %q", i, got.Name, button.Name)
		}
		if got.Origin != image.Pt(button.Anchor.X, button.Anchor.Y) {
			t.Errorf("target %q origin = %v, want source anchor (%d,%d)", got.Name, got.Origin, button.Anchor.X, button.Anchor.Y)
		}
		if !got.Hit(image.Pt(button.Anchor.X+3, button.Anchor.Y+4)) {
			t.Errorf("target %q did not hit its decoded opaque pixel", got.Name)
		}
		if got.Hit(image.Pt(button.Anchor.X, button.Anchor.Y)) {
			t.Errorf("target %q treated transparent frame pixel as interactive", got.Name)
		}
	}
}

func TestCharacterSelectionHitTargetsSkipMissingDecodedFrames(t *testing.T) {
	assets := sceneAssetsWithFrames([]loginui.FrameRef{
		loginui.CharacterSelectionButtons[0].Frame,
		loginui.CharacterSelectionButtons[2].Frame,
	})
	targets := characterSelectionHitTargets(assets)
	if len(targets) != 2 {
		t.Fatalf("hit targets = %d, want only two decoded source frames", len(targets))
	}
	if targets[0].Name != "select-left" || targets[1].Name != "start" {
		t.Fatalf("targets include missing frames or wrong order: %+v", targets)
	}
}

func TestConsumeHostActionIsOneShot(t *testing.T) {
	game := NewGame()
	game.pendingHostAction = "finish-activity"
	if got := game.ConsumeHostAction(); got != "finish-activity" {
		t.Fatalf("first action = %q, want finish-activity", got)
	}
	if got := game.ConsumeHostAction(); got != "" {
		t.Fatalf("second action = %q, want empty", got)
	}
}

func TestSetLoginFieldAppliesDelphiMaximumLengths(t *testing.T) {
	game := NewGame()
	game.SetLoginField("account", "abcdefghijklmnopq")
	game.SetLoginField("password", "123456789012345")
	if got := len([]rune(game.account)); got != 14 {
		t.Fatalf("account rune count = %d, want 14", got)
	}
	if got := len([]rune(game.password)); got != 10 {
		t.Fatalf("password rune count = %d, want 10", got)
	}
	if game.pendingHostAction != "" {
		t.Fatalf("setting credentials unexpectedly queued host action %q", game.pendingHostAction)
	}
}
