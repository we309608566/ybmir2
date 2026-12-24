package client

import (
	"os"
	"github.com/hajimehoshi/ebiten/v2"
	"path/filepath"
	"strings"
	"testing"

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
	dst := ebiten.NewImage(1, 1)
	defer dst.Dispose()
	if err := renderer.DrawHumanActor(dst, &PreparedHumanActor{WeaponOrder: 2}, 0, 0, 0, 0); err == nil || !strings.Contains(err.Error(), "WORDER") {
		t.Fatalf("invalid WORDER error = %v", err)
	}
	if err := renderer.DrawHumanActor(nil, &PreparedHumanActor{WeaponOrder: 0}, 0, 0, 0, 0); err == nil {
		t.Fatal("nil destination must be rejected")
	}
}
