package gameassets

import (
	"fmt"
	"image"
	"image/color"
	"path/filepath"
	"sort"

	"github.com/guozi9999/marfago/wil"
)

// FrameKey identifies one source-referenced WIL frame.
type FrameKey struct {
	Library string `json:"library"`
	Index   int    `json:"index"`
}

// SceneFrame keeps decoded pixels and the WIL's runtime geometry together.
// Image is intentionally omitted from JSON; the Android host receives only
// metadata through the bridge, while the Ebitengine client owns the pixels.
type SceneFrame struct {
	FrameKey
	Width  int    `json:"width"`
	Height int    `json:"height"`
	HotX   int16  `json:"hotX"`
	HotY   int16  `json:"hotY"`
	Image  *image.RGBA `json:"-"`
	Palette [256]color.RGBA `json:"-"`
	Indices []byte `json:"-"`
}

// LoginSceneAssets contains only frames referenced by the pinned Delphi
// login, server-selection and character-selection scene declarations.
type LoginSceneAssets struct {
	Root   string                 `json:"root"`
	Frames []SceneFrame           `json:"frames"`
	byKey  map[FrameKey]int
}

var loginSceneFrameRefs = []struct {
	library string
	indices []int
}{
	{library: "Prguse", indices: []int{50, 52, 53, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 160, 256, 360, 361, 363, 365, 367, 380, 381}},
	{library: "Prguse2", indices: []int{2}},
	{library: "ChrSel", indices: characterSelectionAnimationFrameRefs()},
}


// characterSelectionAnimationFrameRefs derives the exact ChrSel.wil frames
// used by IntroScn.TSelectChrScene.PlayScene. The source constants are
// SELECTEDFRAME=16, FREEZEFRAME=13, EFFECTFRAME=14; each job/sex pair uses
// the corresponding 40-frame character block and 120-frame sex offset.
func characterSelectionAnimationFrameRefs() []int {
	frames := make(map[int]struct{}, 128)
	addRange := func(first, last int) {
		for index := first; index <= last; index++ {
			frames[index] = struct{}{}
		}
	}
	frames[22] = struct{}{} // Existing source-referenced login transition frame.
	addRange(4, 4+14-1) // Unfreezing effect frames.
	for job := 0; job < 3; job++ {
		for sex := 0; sex < 2; sex++ {
			sexOffset := sex * 120
			addRange(40+job*40+sexOffset, 40+job*40+sexOffset+16-1)
			addRange(60+job*40+sexOffset, 60+job*40+sexOffset+13-1)
		}
	}
	out := make([]int, 0, len(frames))
	for index := range frames {
		out = append(out, index)
	}
	sort.Ints(out)
	return out
}

// LoadLoginScene decodes the source-referenced UI frames from root/Data only.
// It does not invent draw origins, control rectangles, or pixel-hit behavior;
// those require the corresponding Delphi drawing/hit-test implementation.
func LoadLoginScene(root string) (*LoginSceneAssets, error) {
	dataDir := findDataDir(root)
	if dataDir == "" {
		return nil, fmt.Errorf("login assets: Data directory not found under %q", root)
	}
	scene := &LoginSceneAssets{
		Root: root,
		Frames: make([]SceneFrame, 0, 200),
		byKey: make(map[FrameKey]int, 200),
	}
	for _, ref := range loginSceneFrameRefs {
		wilPath := findFile(dataDir, ref.library, ".wil")
		if wilPath == "" {
			return nil, fmt.Errorf("login assets: %s.wil not found in %s", ref.library, dataDir)
		}
		file, err := wil.Load(wilPath)
		if err != nil {
			return nil, fmt.Errorf("login assets: load %s: %w", filepath.Base(wilPath), err)
		}
		for _, index := range ref.indices {
			if index < 0 || index >= file.Count {
				file.Close()
				return nil, fmt.Errorf("login assets: %s frame %d out of range (count %d)", ref.library, index, file.Count)
			}
			decoded := file.GetImage(index)
			if decoded == nil || decoded.RGBA == nil || decoded.Width <= 0 || decoded.Height <= 0 {
				file.Close()
				return nil, fmt.Errorf("login assets: %s frame %d failed to decode", ref.library, index)
			}
			key := FrameKey{Library: ref.library, Index: index}
			scene.byKey[key] = len(scene.Frames)
			scene.Frames = append(scene.Frames, SceneFrame{
				FrameKey: key,
				Width: decoded.Width, Height: decoded.Height,
				HotX: decoded.HotX, HotY: decoded.HotY,
				Image: decoded.RGBA,
				Palette: file.Palette,
				Indices: decoded.Indices,
			})
		}
		file.Close()
	}
	return scene, nil
}

// Frame returns a decoded source frame without copying its pixel buffer.
func canonicalLibraryName(library string) string {
	switch library {
	case "WMainImages":
		return "Prguse"
	case "WMain2Images":
		return "Prguse2"
	case "WChrSelImages":
		return "ChrSel"
	default:
		return library
	}
}

func (s *LoginSceneAssets) Frame(library string, index int) (*SceneFrame, bool) {
	if s == nil {
		return nil, false
	}
	requestedKey := FrameKey{Library: library, Index: index}
	key := FrameKey{Library: canonicalLibraryName(library), Index: index}
	if position, ok := s.byKey[key]; ok && position >= 0 && position < len(s.Frames) {
		return &s.Frames[position], true
	}
	if requestedKey != key {
		if position, ok := s.byKey[requestedKey]; ok && position >= 0 && position < len(s.Frames) {
			return &s.Frames[position], true
		}
	}
	// A linear fallback keeps manually assembled/test assets usable and also
	// tolerates a missing auxiliary index without hiding absent frame data.
	for i := range s.Frames {
		if s.Frames[i].FrameKey == key || s.Frames[i].FrameKey == requestedKey {
			return &s.Frames[i], true
		}
	}
	return nil, false
}

// SourceFrameReferences returns a defensive copy of the source frame index
// list for tests and diagnostics.
func SourceFrameReferences() map[string][]int {
	out := make(map[string][]int, len(loginSceneFrameRefs))
	for _, ref := range loginSceneFrameRefs {
		out[ref.library] = append([]int(nil), ref.indices...)
	}
	return out
}
