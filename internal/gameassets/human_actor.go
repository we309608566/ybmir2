package gameassets

import (
	"fmt"
	"image/color"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"

	"github.com/guozi9999/marfago/wil"
)

// HumanActorLibraryKind selects one of the original Delphi dynamic appearance
// directories and owns the common body/weapon/hair libraries it loads.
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
	Palette [256]color.RGBA
}

// HumanActorAssets owns dynamically selected appearance WILs and the common
// base libraries loaded through LoadCommonLibraries.
type HumanActorAssets struct {
	mu sync.Mutex
	dataDir string
	dirs map[HumanActorLibraryKind]string
	files map[string]*wil.File
	common map[HumanActorLibraryKind]*wil.File
	hitEffects *wil.File
}

// NewHumanActorAssets resolves the original root-relative Graphics/Human and
// Graphics/Weapon directories. Delphi ClMain.pas defines these as .\\Graphics\\Human\\
// and .\\Graphics\\Weapon\\, while common WIL files live under Data/.
// Common library filenames are taken from the pinned Delphi Share.pas constants.
func NewHumanActorAssets(resourceRoot string) (*HumanActorAssets, error) {
	dataDir, err := findWorldCategory(resourceRoot, "data")
	if err != nil {
		return nil, fmt.Errorf("human assets: %w", err)
	}
	graphicsDir, err := findHumanDirectory(resourceRoot, "Graphics")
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
		dataDir: dataDir,
		dirs: map[HumanActorLibraryKind]string{
			HumanActorBodyLibrary: humanDir,
			HumanActorWeaponLibrary: weaponDir,
		},
		files: make(map[string]*wil.File),
		common: make(map[HumanActorLibraryKind]*wil.File),
	}, nil
}

// LoadCommonLibraries opens the three fixed libraries named by Delphi
// Share.pas: Data/Hum.wil, Data/Hair.wil, and Data/Weapon.wil.
// Call from a resource-loading goroutine, not from Update or Draw.
func (a *HumanActorAssets) LoadCommonLibraries() error {
	if a == nil {
		return fmt.Errorf("human assets: manager is nil")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if len(a.common) == 3 {
		return nil
	}
	files := []struct {
		kind HumanActorLibraryKind
		name string
	}{
		{HumanActorBodyLibrary, "Hum.wil"},
		{HumanActorHairLibrary, "Hair.wil"},
		{HumanActorWeaponLibrary, "Weapon.wil"},
	}
	loaded := make(map[HumanActorLibraryKind]*wil.File, len(files))
	for _, item := range files {
		kind, name := item.kind, item.name
		if a.common[kind] != nil {
			loaded[kind] = a.common[kind]
			continue
		}
		wilPath, err := findWorldFile(a.dataDir, strings.TrimSuffix(name, filepath.Ext(name)), filepath.Ext(name))
		if err != nil {
			for loadedKind, opened := range loaded {
				if a.common[loadedKind] == nil {
					opened.Close()
				}
			}
			return fmt.Errorf("human assets: locate common %s: %w", name, err)
		}
		file, err := wil.Load(wilPath)
		if err != nil {
			for loadedKind, opened := range loaded {
				if a.common[loadedKind] == nil {
					opened.Close()
				}
			}
			return fmt.Errorf("human assets: load common %s: %w", name, err)
		}
		loaded[kind] = file
	}
	for kind, file := range loaded {
		a.common[kind] = file
	}
	return nil
}

// HitEffectFrame lazily opens the Delphi hit-effect library Data/Magic.wil
// and decodes one zero-based frame. It is called only from actor preparation
// workers, never from Update or Draw.
func (a *HumanActorAssets) HitEffectFrame(frameIndex int) (*HumanActorFrame, error) {
	if a == nil {
		return nil, fmt.Errorf("human assets: manager is nil")
	}
	if frameIndex < 0 {
		return nil, fmt.Errorf("human assets: negative hit-effect frame %d", frameIndex)
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.hitEffects == nil {
		wilPath, err := findWorldFile(a.dataDir, "Magic", ".wil")
		if err != nil {
			return nil, fmt.Errorf("human assets: locate hit effects Magic.wil: %w", err)
		}
		file, err := wil.Load(wilPath)
		if err != nil {
			return nil, fmt.Errorf("human assets: load hit effects Magic.wil: %w", err)
		}
		a.hitEffects = file
	}
	if frameIndex >= a.hitEffects.Count {
		return nil, fmt.Errorf("human assets: hit-effect frame %d outside Magic.wil image count %d", frameIndex, a.hitEffects.Count)
	}
	img := a.hitEffects.GetImage(frameIndex)
	if img == nil || img.RGBA == nil || img.Width <= 0 || img.Height <= 0 {
		return nil, fmt.Errorf("human assets: Magic.wil hit-effect frame %d failed to decode", frameIndex)
	}
	return &HumanActorFrame{Image: img, HotX: img.HotX, HotY: img.HotY, Palette: a.hitEffects.Palette}, nil
}

// CommonLibrary returns a manager-owned common WIL. The pointer is valid until
// Close; callers must not close it independently.
func (a *HumanActorAssets) CommonLibrary(kind HumanActorLibraryKind) *wil.File {
	if a == nil {
		return nil
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	return a.common[kind]
}

// CommonImageCount returns the image count of a manager-owned common WIL.
func (a *HumanActorAssets) CommonImageCount(kind HumanActorLibraryKind) int {
	if a == nil {
		return 0
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if file := a.common[kind]; file != nil {
		return file.Count
	}
	return 0
}

// Frame returns one decoded frame. dynamic=false uses the caller-owned common
// WIL (or the manager-owned common WIL when common is nil); dynamic=true
// opens and caches <libraryIndex>.wil from the source-specific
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
	if !dynamic && file == nil {
		file = a.common[kind]
	}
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
			path, err := findWorldFile(dir, strconv.Itoa(libraryIndex), ".wil")
			if err != nil {
				return nil, fmt.Errorf("human assets: locate dynamic library %d: %w", libraryIndex, err)
			}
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
	return &HumanActorFrame{Image: img, HotX: img.HotX, HotY: img.HotY, Palette: file.Palette}, nil
}

// Close releases every dynamically opened and common WIL plus decoded caches.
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
	for kind, file := range a.common {
		file.Close()
		delete(a.common, kind)
	}
	if a.hitEffects != nil {
		a.hitEffects.Close()
		a.hitEffects = nil
	}
}

func findHumanDirectory(parent, name string) (string, error) {
	entries, err := os.ReadDir(parent)
	if err != nil {
		if os.IsNotExist(err) {
			// Delphi only opens dynamic appearance libraries when the selected
			// dress/weapon crosses its dynamic-library threshold.
			return filepath.Join(parent, name), nil
		}
		return "", fmt.Errorf("human assets: read directory %q: %w", parent, err)
	}
	for _, entry := range entries {
		if !strings.EqualFold(entry.Name(), name) {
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
	// Missing dynamic directories are valid for characters that use only the
	// common Hum.wil and Weapon.wil libraries. A selected dynamic file will
	// produce a precise load error when requested.
	return filepath.Join(parent, name), nil
}
