package gameassets

import (
	"fmt"
	"image/color"
	"os"
	"path/filepath"
	"strings"
	"sync"

	"github.com/guozi9999/marfago/clientmap"
	"github.com/guozi9999/marfago/wil"
)

type WorldLayer uint8

const (
	WorldLayerBack WorldLayer = iota
	WorldLayerMiddle
	WorldLayerFront
)

// WorldMapAssets owns parsed map data and lazily opened WIL libraries.
// Map files are resolved only under root/map; image libraries only under root/data.
type WorldMapAssets struct {
	Name string
	Data *clientmap.MapData
	dataDir string
	mu sync.Mutex
	libraries map[string]*wil.File
}

// LoadWorldMap parses one map file. mapName must be a filename stem, not a path.
func LoadWorldMap(root, mapName string) (*WorldMapAssets, error) {
	mapName = strings.TrimSpace(mapName)
	if mapName == "" || filepath.Base(mapName) != mapName || strings.ContainsAny(mapName, "/\\") || mapName == "." || mapName == ".." {
		return nil, fmt.Errorf("world map: invalid map name %q", mapName)
	}
	// SM_NEWMAP carries the server map filename. Accept both a filename stem
	// and a .map filename, while keeping the value restricted to one path component.
	if strings.EqualFold(filepath.Ext(mapName), ".map") {
		mapName = strings.TrimSuffix(mapName, filepath.Ext(mapName))
	}
	if mapName == "" || mapName == "." || mapName == ".." {
		return nil, fmt.Errorf("world map: invalid map name %q", mapName)
	}
	mapDir, err := findWorldCategory(root, "map")
	if err != nil { return nil, err }
	dataDir, err := findWorldCategory(root, "data")
	if err != nil { return nil, err }
	terrainName := clientmap.TerrainMapName(mapName)
	mapPath, err := findWorldFile(mapDir, terrainName, ".map")
	if err != nil { return nil, fmt.Errorf("world map: resolve %q to terrain %q: %w", mapName, terrainName, err) }
	data, err := clientmap.Parse(mapPath)
	if err != nil { return nil, fmt.Errorf("world map: parse %s: %w", filepath.Base(mapPath), err) }
	return &WorldMapAssets{Name: mapName, Data: data, dataDir: dataDir, libraries: make(map[string]*wil.File)}, nil
}

func frontImageIndex(info *clientmap.CellInfo) int {
	if info == nil || info.FrontImage < 0 { return -1 }
	index := info.FrontImage
	if info.FrontDoorIndex&0x7F > 0 && info.FrontDoorOffset&0x80 != 0 {
		index += int(info.FrontDoorOffset & 0x7F)
	}
	return index
}

// FrameForCell lazily decodes the source-referenced image for one map layer.
// A nil image with nil error means that the cell has no image on that layer.
func (m *WorldMapAssets) FrameForCell(x, y int, layer WorldLayer) (*wil.Image, [256]color.RGBA, error) {
	var empty [256]color.RGBA
	if m == nil || m.Data == nil { return nil, empty, fmt.Errorf("world map: map is not loaded") }
	if x < 0 || x >= m.Data.Width || y < 0 || y >= m.Data.Height {
		return nil, empty, fmt.Errorf("world map: cell (%d,%d) outside %dx%d", x, y, m.Data.Width, m.Data.Height)
	}
	info := m.Data.InfoAt(x, y)
	var library string
	var index int
	switch layer {
	case WorldLayerBack:
		library, index = "Tiles", info.BackImage
	case WorldLayerMiddle:
		library, index = "SmTiles", info.MiddleImage
	case WorldLayerFront:
		if info.FrontImage < 0 { return nil, empty, nil }
		library, index = fmt.Sprintf("Objects%d", int(info.FrontArea)+1), frontImageIndex(info)
	default:
		return nil, empty, fmt.Errorf("world map: unknown layer %d", layer)
	}
	if index < 0 { return nil, empty, nil }

	m.mu.Lock()
	defer m.mu.Unlock()
	file := m.libraries[library]
	if file == nil {
		path, err := findWorldFile(m.dataDir, library, ".wil")
		if err != nil { return nil, empty, err }
		file, err = wil.Load(path)
		if err != nil { return nil, empty, fmt.Errorf("world map: load %s: %w", filepath.Base(path), err) }
		m.libraries[library] = file
	}
	if index >= file.Count { return nil, empty, fmt.Errorf("world map: %s frame %d outside image count %d", library, index, file.Count) }
	frame := file.GetImage(index)
	if frame == nil || frame.RGBA == nil || frame.Width <= 0 || frame.Height <= 0 {
		return nil, empty, fmt.Errorf("world map: %s frame %d failed to decode", library, index)
	}
	return frame, file.Palette, nil
}

// FrameForFrontImage decodes a specific zero-based frame from the front object's
// Objects{area+1}.wil library. The caller supplies animation and door offsets
// computed from the map cell's Delphi metadata.
func (m *WorldMapAssets) FrameForFrontImage(x, y, index int) (*wil.Image, error) {
	frame, _, err := m.FrameForFrontImageWithPalette(x, y, index)
	return frame, err
}

// FrameForFrontImageWithPalette returns the decoded indexed pixels and their
// source palette as well as the RGBA view. The indexed representation is
// required to reproduce Delphi cliUtil.DrawBlendEx's Color256Anti lookup.
func (m *WorldMapAssets) FrameForFrontImageWithPalette(x, y, index int) (*wil.Image, [256]color.RGBA, error) {
	var empty [256]color.RGBA
	if m == nil || m.Data == nil { return nil, empty, fmt.Errorf("world map: map is not loaded") }
	if x < 0 || x >= m.Data.Width || y < 0 || y >= m.Data.Height { return nil, empty, fmt.Errorf("world map: cell (%d,%d) outside %dx%d",x,y,m.Data.Width,m.Data.Height) }
	info:=m.Data.InfoAt(x,y)
	if info.FrontImage < 0 || index < 0 { return nil, empty, nil }
	library:=fmt.Sprintf("Objects%d",int(info.FrontArea)+1)
	m.mu.Lock()
	defer m.mu.Unlock()
	file:=m.libraries[library]
	if file==nil {
		path,err:=findWorldFile(m.dataDir,library,".wil"); if err!=nil{return nil, empty, err}
		file,err=wil.Load(path); if err!=nil{return nil, empty, fmt.Errorf("world map: load %s: %w",filepath.Base(path),err)}
		m.libraries[library]=file
	}
	if index>=file.Count{return nil, empty, fmt.Errorf("world map: %s frame %d outside image count %d",library,index,file.Count)}
	frame:=file.GetImage(index)
	if frame==nil||frame.RGBA==nil||frame.Width<=0||frame.Height<=0{return nil, empty, fmt.Errorf("world map: %s frame %d failed to decode",library,index)}
	return frame, file.Palette, nil
}

// CanMove delegates collision and door checks to the shared map parser.
func (m *WorldMapAssets) CanMove(x, y int) bool { return m != nil && m.Data != nil && m.Data.CanMove(x, y) }

// Close releases opened WIL handles and their decoded pixel caches.
func (m *WorldMapAssets) Close() {
	if m == nil { return }
	m.mu.Lock()
	defer m.mu.Unlock()
	for name, file := range m.libraries { file.Close(); delete(m.libraries, name) }
}

func findWorldCategory(root, category string) (string, error) {
	if root == "" { return "", fmt.Errorf("world map: resource root is empty") }
	entries, err := os.ReadDir(root)
	if err != nil { return "", fmt.Errorf("world map: read resource root: %w", err) }
	for _, entry := range entries {
		if !entry.IsDir() || !strings.EqualFold(entry.Name(), category) { continue }
		path := filepath.Join(root, entry.Name())
		info, err := os.Lstat(path)
		if err != nil { return "", err }
		if info.Mode()&os.ModeSymlink != 0 || !info.IsDir() { return "", fmt.Errorf("world map: %s category must be a real directory", category) }
		return path, nil
	}
	return "", fmt.Errorf("world map: %s directory not found under %q", category, root)
}

func findWorldFile(dir, stem, extension string) (string, error) {
	entries, err := os.ReadDir(dir)
	if err != nil { return "", fmt.Errorf("world map: read %s: %w", dir, err) }
	for _, entry := range entries {
		if entry.IsDir() || !strings.EqualFold(entry.Name(), stem+extension) { continue }
		path := filepath.Join(dir, entry.Name())
		info, err := os.Lstat(path)
		if err != nil { return "", err }
		if info.Mode()&os.ModeSymlink != 0 || !info.Mode().IsRegular() { return "", fmt.Errorf("world map: %s must be a regular file", filepath.Base(path)) }
		return path, nil
	}
	return "", fmt.Errorf("world map: %s%s not found in %s", stem, extension, dir)
}
