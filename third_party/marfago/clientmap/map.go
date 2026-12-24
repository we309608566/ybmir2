// Package clientmap exposes the shared MarfaGo map parser to the Android client.
package clientmap

import "github.com/guozi9999/marfago/internal/mapformat"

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
