// Package client contains the platform-independent Ebitengine game client.
package client

import (
	"fmt"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/we309608566/ybmir2/internal/gameassets"
)

// WorldMapView is the Delphi PlayScene map viewport in map-cell coordinates.
// ClientRight and ClientBottom follow the inclusive loops in PlayScn.DrawTileMap.
type WorldMapView struct {
	ClientLeft, ClientTop, ClientRight, ClientBottom int
	ShiftX, ShiftY int
}

// WorldMapViewForPlayer reproduces the SWH800 PlayScene client rectangle:
// Left=Rx-9, Top=Ry-9, Right=Rx+9, Bottom=Ry+8.
func WorldMapViewForPlayer(rx, ry, shiftX, shiftY int) WorldMapView {
	return WorldMapView{
		ClientLeft: rx - 9, ClientTop: ry - 9,
		ClientRight: rx + 9, ClientBottom: ry + 8,
		ShiftX: shiftX, ShiftY: shiftY,
	}
}

type worldTextureKey struct {
	library string
	index int
}

// WorldMapRenderer draws the source-verified ground and middle layers.
// Keep one renderer per active world map; textures are recreated if the map changes.
type WorldMapRenderer struct {
	world *gameassets.WorldMapAssets
	textures map[worldTextureKey]*ebiten.Image
}

func NewWorldMapRenderer() *WorldMapRenderer {
	return &WorldMapRenderer{textures: make(map[worldTextureKey]*ebiten.Image)}
}

// DrawBaseLayers follows GameOfMir/MirClient/PlayScn.pas:
// TPlayScene.DrawTileMap and the subsequent m_MapSurface crop in PlayScene.
// It deliberately does not draw front objects, actors, effects, lighting, or UI.
func (r *WorldMapRenderer) DrawBaseLayers(dst *ebiten.Image, world *gameassets.WorldMapAssets, view WorldMapView) error {
	if dst == nil || world == nil || world.Data == nil {
		return fmt.Errorf("world renderer: destination or map is nil")
	}
	if view.ClientRight < view.ClientLeft || view.ClientBottom < view.ClientTop {
		return fmt.Errorf("world renderer: invalid client rectangle")
	}
	if r.world != world {
		r.Close()
		r.world = world
	}
	if r.textures == nil {
		r.textures = make(map[worldTextureKey]*ebiten.Image)
	}

	data := world.Data
	left := worldMax(0, view.ClientLeft-2)
	right := worldMin(data.Width-1, view.ClientRight+1)
	top := worldMax(0, view.ClientTop-1)
	bottom := worldMin(data.Height-1, view.ClientBottom+1)
	if left > right || top > bottom {
		return nil
	}

	// Delphi draws the complete background pass before the middle pass.
	for y := top; y <= bottom; y++ {
		for x := left; x <= right; x++ {
			// Original DrawTileMap only paints ground images on even/even cells.
			if x&1 != 0 || y&1 != 0 {
				continue
			}
			if err := r.drawCellLayer(dst, world, x, y, gameassets.WorldLayerBack, view); err != nil {
				return err
			}
		}
	}
	for y := top; y <= bottom; y++ {
		for x := left; x <= right; x++ {
			if err := r.drawCellLayer(dst, world, x, y, gameassets.WorldLayerMiddle, view); err != nil {
				return err
			}
		}
	}
	return nil
}

func (r *WorldMapRenderer) drawCellLayer(dst *ebiten.Image, world *gameassets.WorldMapAssets, x, y int, layer gameassets.WorldLayer, view WorldMapView) error {
	info := world.Data.InfoAt(x, y)
	var key worldTextureKey
	switch layer {
	case gameassets.WorldLayerBack:
		if info.BackImage < 0 { return nil }
		key = worldTextureKey{library: "Tiles", index: info.BackImage}
	case gameassets.WorldLayerMiddle:
		if info.MiddleImage < 0 { return nil }
		key = worldTextureKey{library: "SmTiles", index: info.MiddleImage}
	default:
		return fmt.Errorf("world renderer: base layer %d is unsupported", layer)
	}
	texture := r.textures[key]
	if texture == nil {
		frame, _, err := world.FrameForCell(x, y, layer)
		if err != nil { return fmt.Errorf("world renderer: cell (%d,%d): %w", x, y, err) }
		if frame == nil || frame.RGBA == nil { return nil }
		texture = ebiten.NewImageFromImage(frame.RGBA)
		r.textures[key] = texture
	}
	px, py := worldTileOrigin(x, y, layer, view)
	var options ebiten.DrawImageOptions
	options.GeoM.Translate(float64(px), float64(py))
	dst.DrawImage(texture, &options)
	return nil
}

// worldTileOrigin is derived from Delphi's m_MapSurface offsets and crop:
// x = AAX+14-UNITX - UNITX*3 = -66; ground y = -UNITY*2-UNITY*2,
// middle y = -UNITY-UNITY*2. PlayScene then subtracts the player's pixel shifts.
func worldTileOrigin(cellX, cellY int, layer gameassets.WorldLayer, view WorldMapView) (int, int) {
	x := (cellX-view.ClientLeft)*48 - 66 - view.ShiftX
	yBase := -96
	if layer == gameassets.WorldLayerMiddle {
		yBase = -64
	}
	return x, (cellY-view.ClientTop)*32 + yBase - view.ShiftY
}

// Close releases GPU textures owned by this renderer.
func (r *WorldMapRenderer) Close() {
	if r == nil { return }
	for key, texture := range r.textures {
		texture.Dispose()
		delete(r.textures, key)
	}
	r.world = nil
}

func worldMax(a, b int) int { if a > b { return a }; return b }
func worldMin(a, b int) int { if a < b { return a }; return b }
