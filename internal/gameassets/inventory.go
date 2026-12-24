// Package gameassets inspects the user's original Mir2 resource directory.
// It deliberately searches only the Data category for login UI libraries.
package gameassets

import (
	"encoding/json"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"

	"github.com/guozi9999/marfago/wil"
)

type LibraryStatus struct {
	Name       string `json:"name"`
	WIL        string `json:"wil,omitempty"`
	WIX        string `json:"wix,omitempty"`
	WILBytes   int64  `json:"wilBytes,omitempty"`
	WIXBytes   int64  `json:"wixBytes,omitempty"`
	Signature  string `json:"signature,omitempty"`
	ImageCount int    `json:"imageCount,omitempty"`
	Status     string `json:"status"`
	Error      string `json:"error,omitempty"`
	Frames     []FrameStatus `json:"frames,omitempty"`
}

type FrameStatus struct {
	Index int `json:"index"`
	Width int `json:"width"`
	Height int `json:"height"`
	HotX int16 `json:"hotX"`
	HotY int16 `json:"hotY"`
	TransparentPixels int `json:"transparentPixels"`
	DecodeStatus string `json:"decodeStatus"`
}

type Inventory struct {
	Root      string          `json:"root"`
	DataDir   string          `json:"dataDir,omitempty"`
	Libraries []LibraryStatus `json:"libraries"`
}

// Inspect checks the three active Delphi login libraries. The only permitted
// search location is root/Data (case-insensitive directory alias); it never
// searches Map, Wav, server, APK assets, or arbitrary descendants.
func Inspect(root string) Inventory {
	out := Inventory{Root: root, Libraries: make([]LibraryStatus, 0, 3)}
	dataDir := findDataDir(root)
	if dataDir == "" {
		for _, name := range []string{"Prguse", "Prguse2", "ChrSel"} {
			out.Libraries = append(out.Libraries, LibraryStatus{Name: name, Status: "missing-data-directory"})
		}
		return out
	}
	out.DataDir = dataDir
	for _, name := range []string{"Prguse", "Prguse2", "ChrSel"} {
		out.Libraries = append(out.Libraries, inspectLibrary(dataDir, name))
	}
	return out
}

func InspectJSON(root string) string {
	data, err := json.Marshal(Inspect(root))
	if err != nil {
		return fmt.Sprintf("{\"error\":%q}", err.Error())
	}
	return string(data)
}

func findDataDir(root string) string {
	entries, err := os.ReadDir(root)
	if err != nil { return "" }
	for _, entry := range entries {
		if entry.IsDir() && strings.EqualFold(entry.Name(), "Data") {
			return filepath.Join(root, entry.Name())
		}
	}
	return ""
}

func findFile(dir, base, ext string) string {
	entries, err := os.ReadDir(dir)
	if err != nil { return "" }
	for _, entry := range entries {
		if entry.IsDir() { continue }
		if strings.EqualFold(entry.Name(), base+ext) {
			return filepath.Join(dir, entry.Name())
		}
	}
	return ""
}

func inspectLibrary(dir, base string) LibraryStatus {
	result := LibraryStatus{Name: base, Status: "missing-wil"}
	wilPath := findFile(dir, base, ".wil")
	wixPath := findFile(dir, base, ".wix")
	if wilPath == "" { return result }
	result.WIL = filepath.Base(wilPath)
	if info, err := os.Stat(wilPath); err == nil { result.WILBytes = info.Size() }
	if wixPath != "" {
		result.WIX = filepath.Base(wixPath)
		if info, err := os.Stat(wixPath); err == nil { result.WIXBytes = info.Size() }
	}
	if result.WIX == "" {
		result.Status = "missing-wix"
		return result
	}
	f, err := os.Open(wilPath)
	if err != nil {
		result.Status, result.Error = "wil-open-failed", err.Error()
		return result
	}
	var magic [5]byte
	_, readErr := io.ReadFull(f, magic[:])
	_ = f.Close()
	if readErr != nil {
		result.Status, result.Error = "wil-header-read-failed", readErr.Error()
		return result
	}
	switch {
	case string(magic[:4]) == "WILI":
		result.Signature = "WILI"
	case string(magic[:]) == "#ILIB":
		result.Signature = "#ILIB"
	default:
		result.Signature = "other"
	}
	decoded, err := wil.Load(wilPath)
	if err != nil {
		result.Status, result.Error = "unsupported-or-invalid", err.Error()
		return result
	}
	result.ImageCount = decoded.Count
	result.Frames = inspectReferencedFrames(decoded, base)
	decoded.Close()
	result.Status = "decoder-accepted"
	return result
}


// inspectReferencedFrames decodes only the source-referenced login UI frames.
// It reports dimensions and hotspot values from the actual WIL payload; no
// dimensions or hit rectangles are inferred from Delphi anchors.
func inspectReferencedFrames(file *wil.File, library string) []FrameStatus {
	var indices []int
	switch library {
	case "Prguse":
		indices = []int{50, 52, 53, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 160, 256}
	case "Prguse2":
		indices = []int{2}
	case "ChrSel":
		indices = []int{22}
	default:
		return nil
	}
	frames := make([]FrameStatus, 0, len(indices))
	for _, index := range indices {
		if index < 0 || index >= file.Count {
			frames = append(frames, FrameStatus{Index: index, DecodeStatus: "index-out-of-range"})
			continue
		}
		img := file.GetImage(index)
		status := FrameStatus{Index: index, DecodeStatus: "decoded"}
		if img == nil || img.RGBA == nil || img.Width <= 0 || img.Height <= 0 {
			status.DecodeStatus = "decode-failed"
			frames = append(frames, status)
			continue
		}
		status.Width, status.Height = img.Width, img.Height
		status.HotX, status.HotY = img.HotX, img.HotY
		for alpha := 3; alpha < len(img.RGBA.Pix); alpha += 4 {
			if img.RGBA.Pix[alpha] == 0 {
				status.TransparentPixels++
			}
		}
		frames = append(frames, status)
	}
	return frames
}

// WorldActorInventory reports the source-declared map and local-player
// libraries independently from the login scene inventory. It reports file
// pairing and decoder acceptance only; it does not claim that every map frame
// or appearance-specific dynamic library is valid.
type WorldActorInventory struct {
	Root string `json:"root"`
	DataDir string `json:"dataDir,omitempty"`
	GraphicsHumanDir string `json:"graphicsHumanDir,omitempty"`
	GraphicsWeaponDir string `json:"graphicsWeaponDir,omitempty"`
	Libraries []LibraryStatus `json:"libraries"`
}

func InspectWorldActor(root string) WorldActorInventory {
	out := WorldActorInventory{Root: root, Libraries: make([]LibraryStatus, 0, 7)}
	dataDir := findDataDir(root)
	if dataDir == "" {
		for _, name := range []string{"Tiles", "SmTiles", "Hum", "Hair", "Weapon", "Magic"} {
			out.Libraries = append(out.Libraries, LibraryStatus{Name: name, Status: "missing-data-directory"})
		}
		return out
	}
	out.DataDir = dataDir
	for _, name := range []string{"Tiles", "SmTiles", "Hum", "Hair", "Weapon", "Magic"} {
		out.Libraries = append(out.Libraries, inspectLibrary(dataDir, name))
	}
	graphicsDir, err := findHumanDirectory(root, "Graphics")
	if err == nil {
		if dir, dirErr := findHumanDirectory(graphicsDir, "Human"); dirErr == nil {
			out.GraphicsHumanDir = dir
		}
		if dir, dirErr := findHumanDirectory(graphicsDir, "Weapon"); dirErr == nil {
			out.GraphicsWeaponDir = dir
		}
	}
	return out
}

func InspectWorldActorJSON(root string) string {
	data, err := json.Marshal(InspectWorldActor(root))
	if err != nil {
		return fmt.Sprintf("{\\"error\\":%q}", err.Error())
	}
	return string(data)
}
