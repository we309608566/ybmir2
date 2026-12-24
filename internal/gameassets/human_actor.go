package gameassets

import (
	"fmt"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"

	"github.com/guozi9999/marfago/wil"
)

// HumanActorLibraryKind selects one of the original Delphi dynamic appearance
// directories. Common body/weapon/hair libraries are supplied by the caller.
type HumanActorLibraryKind uint8

const (
	HumanActorBodyLibrary HumanActorLibraryKind = iota
	HumanActorWeaponLibrary
	HumanActorHairLibrary
)

// HumanActorFrame keeps the decoded WIL frame and its original independent
// hotspot. The caller applies actor position and shift on the Draw thread.
type HumanActorFrame struct {
	Image *wil.Image
	HotX  int16
	HotY  int16
}

// HumanActorAssets owns only dynamically selected appearance WILs.
// Common base libraries remain owned by the caller and are never closed here.
type HumanActorAssets struct {
	mu sync.Mutex
	dirs map[HumanActorLibraryKind]string
	files map[string]*wil.File
}

// NewHumanActorAssets resolves the original Graphics/Human and
// Graphics/Weapon directories under the selected Data resource directory.
// It does not guess names for the common WHumImg/WWeapon/WHair libraries.
func NewHumanActorAssets(resourceRoot string) (*HumanActorAssets, error) {
	dataDir, err := findWorldCategory(resourceRoot, "data")
	if err != nil {
		return nil, fmt.Errorf("human assets: %w", err)
	}
	graphicsDir, err := findHumanDirectory(dataDir, "Graphics")
	if err != nil {
		return nil, err
	}
	humanDir, err := findHumanDirectory(graphicsDir, "Human")
	if err != nil {
		return nil, err
	}
	weaponDir, err := findHumanDirectory(graphicsDir, "Weapon")
	if err != nil {
		return nil, err
	}
	return &HumanActorAssets{
		dirs: map[HumanActorLibraryKind]string{
			HumanActorBodyLibrary: humanDir,
			HumanActorWeaponLibrary: weaponDir,
		},
		files: make(map[string]*wil.File),
	}, nil
}

// Frame returns one decoded frame. dynamic=false uses the caller-owned common
// WIL; dynamic=true opens and caches <libraryIndex>.wil from the source-specific
// Human or Weapon directory. Hair always uses its supplied common library.
func (a *HumanActorAssets) Frame(kind HumanActorLibraryKind, dynamic bool, libraryIndex, frameIndex int, common *wil.File) (*HumanActorFrame, error) {
	if a == nil {
		return nil, fmt.Errorf("human assets: manager is nil")
	}
	if frameIndex < 0 || libraryIndex < 0 {
		return nil, fmt.Errorf("human assets: negative library or frame index")
	}
	a.mu.Lock()
	defer a.mu.Unlock()

	file := common
	if dynamic {
		if kind == HumanActorHairLibrary {
			return nil, fmt.Errorf("human assets: Delphi hair uses the common library")
		}
		dir, ok := a.dirs[kind]
		if !ok {
			return nil, fmt.Errorf("human assets: unknown dynamic library kind %d", kind)
		}
		key := fmt.Sprintf("%d/%d", kind, libraryIndex)
		file = a.files[key]
		if file == nil {
			path := filepath.Join(dir, strconv.Itoa(libraryIndex)+".wil")
			loaded, err := wil.Load(path)
			if err != nil {
				return nil, fmt.Errorf("human assets: load %s: %w", filepath.Base(path), err)
			}
			file = loaded
			a.files[key] = file
		}
	}
	if file == nil {
		return nil, fmt.Errorf("human assets: common WIL library is nil")
	}
	if frameIndex >= file.Count {
		return nil, fmt.Errorf("human assets: frame %d outside %s image count %d", frameIndex, filepath.Base(file.Path()), file.Count)
	}
	img := file.GetImage(frameIndex)
	if img == nil || img.RGBA == nil || img.Width <= 0 || img.Height <= 0 {
		return nil, fmt.Errorf("human assets: %s frame %d failed to decode", filepath.Base(file.Path()), frameIndex)
	}
	return &HumanActorFrame{Image: img, HotX: img.HotX, HotY: img.HotY}, nil
}

// Close releases every dynamically opened WIL and its decoded pixel cache.
// It deliberately leaves common libraries to their original owner.
func (a *HumanActorAssets) Close() {
	if a == nil {
		return
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	for key, file := range a.files {
		file.Close()
		delete(a.files, key)
	}
}

func findHumanDirectory(parent, name string) (string, error) {
	entries, err := os.ReadDir(parent)
	if err != nil {
		return "", fmt.Errorf("human assets: read directory %q: %w", parent, err)
	}
	for _, entry := range entries {
		if !entry.IsDir() || !strings.EqualFold(entry.Name(), name) {
			continue
		}
		path := filepath.Join(parent, entry.Name())
		info, err := os.Lstat(path)
		if err != nil {
			return "", err
		}
		if info.Mode()&os.ModeSymlink != 0 || !info.IsDir() {
			return "", fmt.Errorf("human assets: %s must be a real directory", name)
		}
		return path, nil
	}
	return "", fmt.Errorf("human assets: %s directory not found under %q", name, parent)
}
