// Package clientmap exposes the shared MarfaGo map parser to the Android client.
package clientmap

import (
	"github.com/guozi9999/marfago/internal/mapformat"
	"github.com/guozi9999/marfago/internal/worldexpansion"
)

type Header = mapformat.Header
type Cell = mapformat.Cell
type CellInfo = mapformat.CellInfo
type MapData = mapformat.MapData

const (
	LibTiles = mapformat.LibTiles
	LibSmTiles = mapformat.LibSmTiles
	LibObjects = mapformat.LibObjects
)

// Parse reads a Mir2 map file using the same parser as the embedded server.
func Parse(path string) (*MapData, error) { return mapformat.Parse(path) }

// TerrainMapName resolves a server map identifier to its original terrain filename.
// This mirrors MarfaGo cmd/client PlayScene.loadMap and keeps expansion-map aliases
// consistent between the server and the Android client.
func TerrainMapName(mapName string) string { return worldexpansion.Terrain(mapName) }
