package gameassets

import (
	"fmt"
	"path/filepath"
	"sync"

	"github.com/guozi9999/marfago/wil"
)

// NpcActorAssets owns the Delphi Data/Npc.wil library used by TNpcActor.
// The source variable g_WNpcImgImages is initialized from NPCIMAGESFILE,
// which Share.pas defines as Data\\Npc.wil.
type NpcActorAssets struct {
	mu sync.Mutex
	dataDir string
	file *wil.File
}

func NewNpcActorAssets(resourceRoot string) (*NpcActorAssets, error) {
	dataDir, err := findWorldCategory(resourceRoot, "data")
	if err != nil {
		return nil, fmt.Errorf("npc assets: %w", err)
	}
	return &NpcActorAssets{dataDir: dataDir}, nil
}

// Load opens Data/Npc.wil and its paired index on a worker goroutine.
func (a *NpcActorAssets) Load() error {
	if a == nil {
		return fmt.Errorf("npc assets: manager is nil")
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.file != nil {
		return nil
	}
	path, err := findWorldFile(a.dataDir, "Npc", ".wil")
	if err != nil {
		return fmt.Errorf("npc assets: %w", err)
	}
	file, err := wil.Load(filepath.Clean(path))
	if err != nil {
		return fmt.Errorf("npc assets: load Npc.wil: %w", err)
	}
	a.file = file
	return nil
}

// Frame returns one decoded NPC frame and its source WIL hotspot.
func (a *NpcActorAssets) Frame(frameIndex int) (*HumanActorFrame, error) {
	if a == nil {
		return nil, fmt.Errorf("npc assets: manager is nil")
	}
	if frameIndex < 0 {
		return nil, fmt.Errorf("npc assets: negative frame index %d", frameIndex)
	}
	a.mu.Lock()
	defer a.mu.Unlock()
	if a.file == nil {
		return nil, fmt.Errorf("npc assets: Npc.wil is not loaded")
	}
	if frameIndex >= a.file.Count {
		return nil, fmt.Errorf("npc assets: frame %d outside Npc.wil image count %d", frameIndex, a.file.Count)
	}
	img := a.file.GetImage(frameIndex)
	if img == nil || img.RGBA == nil || img.Width <= 0 || img.Height <= 0 {
		return nil, fmt.Errorf("npc assets: Npc.wil frame %d failed to decode", frameIndex)
	}
	return &HumanActorFrame{Image: img, HotX: img.HotX, HotY: img.HotY, Palette: a.file.Palette}, nil
}

func (a *NpcActorAssets) Close() {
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
