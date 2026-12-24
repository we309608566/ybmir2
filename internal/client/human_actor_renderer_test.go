package client

import (
	"image/color"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/guozi9999/marfago/wil"
	"github.com/we309608566/ybmir2/internal/gameassets"
)

func newHumanActorTestAssets(t *testing.T) *gameassets.HumanActorAssets {
	t.Helper()
	root := t.TempDir()
	for _, dir := range []string{
		filepath.Join(root, "data"),
		filepath.Join(root, "Graphics"),
		filepath.Join(root, "Graphics", "Human"),
		filepath.Join(root, "Graphics", "Weapon"),
	} {
		if err := os.Mkdir(dir, 0o755); err != nil {
			t.Fatal(err)
		}
	}
	assets, err := gameassets.NewHumanActorAssets(root)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(assets.Close)
	return assets
}

func TestPrepareHumanActorRejectsInvalidFrameAndSex(t *testing.T) {
	assets := newHumanActorTestAssets(t)
	_, err := PrepareHumanActor(assets, HumanActorLibraries{}, HumanActorAppearance{Frame: -1})
	if err == nil || !strings.Contains(err.Error(), "frame") {
		t.Fatalf("negative frame error = %v", err)
	}
	_, err = PrepareHumanActor(assets, HumanActorLibraries{}, HumanActorAppearance{Frame: 0, Sex: 2})
	if err == nil || !strings.Contains(err.Error(), "sex") {
		t.Fatalf("invalid sex error = %v", err)
	}
}

func TestPrepareHumanActorRequiresCommonBodyLibrary(t *testing.T) {
	assets := newHumanActorTestAssets(t)
	_, err := PrepareHumanActor(assets, HumanActorLibraries{}, HumanActorAppearance{Frame: 0, Sex: 0})
	if err == nil || !strings.Contains(err.Error(), "human actor body") {
		t.Fatalf("missing common body error = %v", err)
	}
}

func TestHumanActorRendererRejectsInvalidDrawOrder(t *testing.T) {
	renderer := NewHumanActorRenderer()
	if err := renderer.DrawHumanActor(nil, &PreparedHumanActor{WeaponOrder: 2}, 0, 0, 0, 0); err == nil || !strings.Contains(err.Error(), "WORDER") {
		t.Fatalf("invalid WORDER error = %v", err)
	}
	if err := renderer.DrawHumanActor(nil, &PreparedHumanActor{WeaponOrder: 0}, 0, 0, 0, 0); err == nil {
		t.Fatal("nil destination must be rejected")
	}
}

func TestDrawHumanActorIndexedUsesDelphiLayerOrder(t *testing.T) {
	var palette [256]color.RGBA
	palette[2] = color.RGBA{R: 20, A: 255}
	palette[3] = color.RGBA{G: 30, A: 255}
	palette[4] = color.RGBA{B: 40, A: 255}
	palette[5] = color.RGBA{R: 50, G: 50, A: 255}
	newFrame := func(index byte) *gameassets.HumanActorFrame {
		return &gameassets.HumanActorFrame{
			Image: &wil.Image{Width: 4, Height: 1, Indices: []byte{index, index, index, index}},
			Palette: palette,
		}
	}
	surface, ok := gameassets.NewIndexedSurface(8, 8, palette)
	if !ok { t.Fatal("failed to create indexed surface") }
	renderer := NewHumanActorRenderer()
	actor := &PreparedHumanActor{
		Weapon: newFrame(2), Body: newFrame(3), Hair: newFrame(4), HitEffect: newFrame(5),
		WeaponOrder: 0, ShowWeapon: true,
	}
	if !renderer.DrawHumanActorIndexed(surface, actor, 2, 2, 0, 0) {
		t.Fatal("indexed actor draw failed")
	}
	if got, want := surface.Pixels[2*surface.Width+2], gameassets.AntiBlendPaletteIndex(5, 4, palette); got != want {
		t.Fatalf("hit-effect blended pixel = %d, want Color256Anti result %d above hair", got, want)
	}
	clear(surface.Pixels)
	actor.WeaponOrder = 1
	if !renderer.DrawHumanActorIndexed(surface, actor, 2, 2, 0, 0) {
		t.Fatal("indexed actor draw with front weapon failed")
	}
	if got, want := surface.Pixels[2*surface.Width+2], gameassets.AntiBlendPaletteIndex(5, 2, palette); got != want {
		t.Fatalf("hit-effect blended pixel with front weapon = %d, want Color256Anti result %d above weapon", got, want)
	}
}

func TestDrawHumanActorIndexedRejectsPaletteMismatchAndMissingIndices(t *testing.T) {
	var palette [256]color.RGBA
	otherPalette := palette
	otherPalette[1] = color.RGBA{R: 255, A: 255}
	surface, ok := gameassets.NewIndexedSurface(4, 4, palette)
	if !ok { t.Fatal("failed to create indexed surface") }
	renderer := NewHumanActorRenderer()
	mismatch := &PreparedHumanActor{Body: &gameassets.HumanActorFrame{
		Image: &wil.Image{Width: 1, Height: 1, Indices: []byte{1}}, Palette: otherPalette,
	}}
	if renderer.DrawHumanActorIndexed(surface, mismatch, 0, 0, 0, 0) {
		t.Fatal("palette mismatch must disable exact indexed mirroring")
	}
	missing := &PreparedHumanActor{Body: &gameassets.HumanActorFrame{
		Image: &wil.Image{Width: 1, Height: 1}, Palette: palette,
	}}
	if renderer.DrawHumanActorIndexed(surface, missing, 0, 0, 0, 0) {
		t.Fatal("missing source indices must disable exact indexed mirroring")
	}
}
