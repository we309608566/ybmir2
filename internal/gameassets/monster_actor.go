package gameassets

import (
	"fmt"
	"path/filepath"
	"sync"

	"github.com/guozi9999/marfago/wil"
)

// MonsterActorAssets owns the Delphi Data/Mon1.wil library selected by
// aGetMonImg for appearances 0..9.
type MonsterActorAssets struct {
	mu sync.Mutex
	dataDir string
	file *wil.File
}

func NewMonsterActorAssets(resourceRoot string) (*MonsterActorAssets, error) {
	dataDir, err := findWorldCategory(resourceRoot, "data")
	if err != nil {
		return nil, fmt.Errorf("monster assets: %w", err)
	}
	return &MonsterActorAssets{dataDir: dataDir}, nil
}

// Load opens Data/Mon1.wil and its paired WIX index on a worker goroutine.
func (a *MonsterActorAssets) Load() error {
	if a == nil {
		return fmt.Errorf("monster assets: manager is nil")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.file != nil {
		return nil
	}
	path, err := findWorldFile(a.dataDir, "Mon1", ".wil")
	if err != nil {
		return fmt.Errorf("monster assets: %w", err)
	}
	file, err := wil.Load(filepath.Clean(path))
	if err != nil {
		return fmt.Errorf("monster assets: load Mon1.wil: %w", err)
	}
	a.file = file
	return nil
}

// Frame returns one decoded monster frame and its source WIL hotspot.
func (a *MonsterActorAssets) Frame(frameIndex int) (*HumanActorFrame, error) {
	if a == nil {
		return nil, fmt.Errorf("monster assets: manager is nil")
	}
	if frameIndex < 0 {
		return nil, fmt.Errorf("monster assets: negative frame index %d", frameIndex)
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.file == nil {
		return nil, fmt.Errorf("monster assets: Mon1.wil is not loaded")
	}
	if frameIndex >= a.file.Count {
		return nil, fmt.Errorf("monster assets: frame %d outside Mon1.wil image count %d", frameIndex, a.file.Count)
	}
	img := a.file.GetImage(frameIndex)
	if img == nil || img.RGBA == nil || img.Width <= 0 || img.Height <= 0 {
		return nil, fmt.Errorf("monster assets: Mon1.wil frame %d failed to decode", frameIndex)
	}
	return &HumanActorFrame{Image: img, HotX: img.HotX, HotY: img.HotY, Palette: a.file.Palette}, nil
}

func (a *MonsterActorAssets) Close() {
	if a == nil {
		return
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.file != nil {
		a.file.Close()
		a.file = nil
	}
}
