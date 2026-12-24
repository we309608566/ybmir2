package gameassets

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestNewHumanActorAssetsResolvesOriginalDynamicDirectories(t *testing.T) {
	root := t.TempDir()
	for _, dir := range []string{
		filepath.Join(root, "Data"),
		filepath.Join(root, "Graphics"),
		filepath.Join(root, "Graphics", "Human"),
		filepath.Join(root, "Graphics", "Weapon"),
	} {
		if err := os.Mkdir(dir, 0o755); err != nil {
			t.Fatal(err)
		}
	}
	assets, err := NewHumanActorAssets(root)
	if err != nil {
		t.Fatal(err)
	}
	defer assets.Close()

	if _, err := assets.Frame(HumanActorBodyLibrary, true, 51, 0, nil); err == nil {
		t.Fatal("missing dynamic body WIL must be reported")
	}
	if _, err := assets.Frame(HumanActorWeaponLibrary, true, 101, 0, nil); err == nil {
		t.Fatal("missing dynamic weapon WIL must be reported")
	}
	if _, err := assets.Frame(HumanActorHairLibrary, true, 1, 0, nil); err == nil {
		t.Fatal("hair must not open a dynamic library")
	}
}

func TestNewHumanActorAssetsAllowsMissingOptionalDynamicDirectories(t *testing.T) {
	root := t.TempDir()
	if err := os.Mkdir(filepath.Join(root, "data"), 0o755); err != nil {
		t.Fatal(err)
	}
	assets, err := NewHumanActorAssets(root)
	if err != nil {
		t.Fatalf("common-only resource tree should be accepted: %v", err)
	}
	defer assets.Close()
	if _, err := assets.Frame(HumanActorBodyLibrary, true, 51, 0, nil); err == nil {
		t.Fatal("requesting a missing dynamic library must report an error")
	}
}

func TestHumanActorAssetsRejectsNegativeIndices(t *testing.T) {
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
	assets, err := NewHumanActorAssets(root)
	if err != nil {
		t.Fatal(err)
	}
	defer assets.Close()
	if _, err := assets.Frame(HumanActorBodyLibrary, true, -1, 0, nil); err == nil {
		t.Fatal("negative library index must be rejected")
	}
	if _, err := assets.Frame(HumanActorBodyLibrary, true, 51, -1, nil); err == nil {
		t.Fatal("negative frame index must be rejected")
	}
}

func TestLoadCommonHumanLibrariesUsesDelphiFilenames(t *testing.T) {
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
	assets, err := NewHumanActorAssets(root)
	if err != nil {
		t.Fatal(err)
	}
	defer assets.Close()
	if err := assets.LoadCommonLibraries(); err == nil {
		t.Fatal("missing common Hum.wil must be reported")
	} else if !strings.Contains(err.Error(), "Hum.wil") {
		t.Fatalf("missing common library error = %v, want Hum.wil", err)
	}
	if assets.CommonLibrary(HumanActorBodyLibrary) != nil ||
		assets.CommonLibrary(HumanActorHairLibrary) != nil ||
		assets.CommonLibrary(HumanActorWeaponLibrary) != nil {
		t.Fatal("failed common-library load must not publish a partial library set")
	}
}


func TestHitEffectFrameLoadsOnlyFromDataMagicWil(t *testing.T) {
	root := t.TempDir()
	for _, dir := range []string{
		filepath.Join(root, "data"),
		filepath.Join(root, "Graphics"),
		filepath.Join(root, "Graphics", "Human"),
		filepath.Join(root, "Graphics", "Weapon"),
		filepath.Join(root, "map"),
	} {
		if err := os.MkdirAll(dir, 0o755); err != nil {
			t.Fatal(err)
		}
	}
	assets, err := NewHumanActorAssets(root)
	if err != nil {
		t.Fatal(err)
	}
	defer assets.Close()
	if _, err := assets.HitEffectFrame(1410); err == nil || !strings.Contains(err.Error(), "Magic.wil") {
		t.Fatalf("missing Data/Magic.wil error = %v, want Magic.wil diagnostic", err)
	}
}
