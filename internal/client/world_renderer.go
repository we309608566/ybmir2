package client

import (
	"fmt"
	"image"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/we309608566/ybmir2/internal/gameassets"
)

type WorldMapView struct {
	ClientLeft, ClientTop, ClientRight, ClientBottom int
	ShiftX, ShiftY int
}

// WorldMapViewForPlayer reproduces the SWH800 PlayScene client rectangle:
// Left=Rx-9, Top=Ry-9, Right=Rx+9, Bottom=Ry+8.
func WorldMapViewForPlayer(rx, ry, shiftX, shiftY int) WorldMapView {
	return WorldMapView{ClientLeft: rx-9, ClientTop: ry-9, ClientRight: rx+9, ClientBottom: ry+8, ShiftX: shiftX, ShiftY: shiftY}
}

type worldTextureKey struct { library string; index int }

// PreparedWorldMap contains CPU-decoded frames for the current viewport.
// PrepareWorldMap must run off the Ebitengine game loop; DrawBaseLayers performs no file IO or WIL decoding.
type PreparedWorldMap struct {
	World *gameassets.WorldMapAssets
	View WorldMapView
	frames map[worldTextureKey]*image.RGBA
}

// PrepareWorldMap pre-decodes only visible ground and middle frames. Call it from a worker goroutine.
func PrepareWorldMap(world *gameassets.WorldMapAssets, view WorldMapView) (*PreparedWorldMap, error) {
	if world == nil || world.Data == nil { return nil, fmt.Errorf("world renderer: map is nil") }
	if view.ClientRight < view.ClientLeft || view.ClientBottom < view.ClientTop { return nil, fmt.Errorf("world renderer: invalid client rectangle") }
	prepared := &PreparedWorldMap{World: world, View: view, frames: make(map[worldTextureKey]*image.RGBA)}
	data := world.Data
	left, right := worldMax(0, view.ClientLeft-2), worldMin(data.Width-1, view.ClientRight+1)
	top, bottom := worldMax(0, view.ClientTop-1), worldMin(data.Height-1, view.ClientBottom+1)
	if left > right || top > bottom { return prepared, nil }
	load := func(x, y int, layer gameassets.WorldLayer) error {
		info := data.InfoAt(x, y)
		var key worldTextureKey
		switch layer {
		case gameassets.WorldLayerBack:
			if info.BackImage < 0 { return nil }
			key = worldTextureKey{library:"Tiles", index:info.BackImage}
		case gameassets.WorldLayerMiddle:
			if info.MiddleImage < 0 { return nil }
			key = worldTextureKey{library:"SmTiles", index:info.MiddleImage}
		default: return fmt.Errorf("world renderer: unsupported base layer %d", layer)
		}
		if _, exists := prepared.frames[key]; exists { return nil }
		frame, _, err := world.FrameForCell(x, y, layer)
		if err != nil { return fmt.Errorf("world renderer: cell (%d,%d): %w", x, y, err) }
		if frame != nil && frame.RGBA != nil { prepared.frames[key] = frame.RGBA }
		return nil
	}
	// Delphi completes the ground pass before beginning the middle pass.
	for y:=top; y<=bottom; y++ { for x:=left; x<=right; x++ {
		if x&1 != 0 || y&1 != 0 { continue }
		if err:=load(x,y,gameassets.WorldLayerBack); err!=nil { return nil,err }
	} }
	for y:=top; y<=bottom; y++ { for x:=left; x<=right; x++ {
		if err:=load(x,y,gameassets.WorldLayerMiddle); err!=nil { return nil,err }
	} }
	return prepared,nil
}

// WorldMapRenderer draws source-verified ground and middle layers. GPU textures are created on the Draw thread.
type WorldMapRenderer struct {
	world *gameassets.WorldMapAssets
	textures map[worldTextureKey]*ebiten.Image
}

func NewWorldMapRenderer() *WorldMapRenderer { return &WorldMapRenderer{textures:make(map[worldTextureKey]*ebiten.Image)} }

// DrawBaseLayers follows GameOfMir/MirClient/PlayScn.pas: DrawTileMap and the m_MapSurface crop.
// It does not yet draw front objects, actors, effects, lighting, or UI.
func (r *WorldMapRenderer) DrawBaseLayers(dst *ebiten.Image, prepared *PreparedWorldMap, view WorldMapView) error {
	if dst==nil || prepared==nil || prepared.World==nil || prepared.World.Data==nil { return fmt.Errorf("world renderer: destination or prepared map is nil") }
	if prepared.View!=view { return fmt.Errorf("world renderer: viewport changed; prepare visible frames again") }
	if r.world!=prepared.World { r.Close(); r.world=prepared.World }
	if r.textures==nil { r.textures=make(map[worldTextureKey]*ebiten.Image) }
	data:=prepared.World.Data
	left,right:=worldMax(0,view.ClientLeft-2),worldMin(data.Width-1,view.ClientRight+1)
	top,bottom:=worldMax(0,view.ClientTop-1),worldMin(data.Height-1,view.ClientBottom+1)
	if left>right || top>bottom { return nil }
	for y:=top;y<=bottom;y++ { for x:=left;x<=right;x++ {
		if x&1!=0 || y&1!=0 { continue }
		if err:=r.drawPreparedCell(dst,prepared,x,y,gameassets.WorldLayerBack,view); err!=nil { return err }
	} }
	for y:=top;y<=bottom;y++ { for x:=left;x<=right;x++ {
		if err:=r.drawPreparedCell(dst,prepared,x,y,gameassets.WorldLayerMiddle,view); err!=nil { return err }
	} }
	return nil
}

func (r *WorldMapRenderer) drawPreparedCell(dst *ebiten.Image, prepared *PreparedWorldMap, x,y int, layer gameassets.WorldLayer, view WorldMapView) error {
	info:=prepared.World.Data.InfoAt(x,y)
	var key worldTextureKey
	switch layer {
	case gameassets.WorldLayerBack:
		if info.BackImage<0 { return nil }; key=worldTextureKey{library:"Tiles",index:info.BackImage}
	case gameassets.WorldLayerMiddle:
		if info.MiddleImage<0 { return nil }; key=worldTextureKey{library:"SmTiles",index:info.MiddleImage}
	default: return fmt.Errorf("world renderer: unsupported base layer %d",layer)
	}
	texture:=r.textures[key]
	if texture==nil {
		pixels:=prepared.frames[key]
		if pixels==nil { return fmt.Errorf("world renderer: prepared frame %s[%d] is missing",key.library,key.index) }
		texture=ebiten.NewImageFromImage(pixels)
		r.textures[key]=texture
	}
	px,py:=worldTileOrigin(x,y,layer,view)
	var options ebiten.DrawImageOptions
	options.GeoM.Translate(float64(px),float64(py))
	dst.DrawImage(texture,&options)
	return nil
}

// Origin derives from Delphi m_MapSurface offsets/crop: X=-66, ground Y=-96, middle Y=-64.
// DelphiHumanActorScreenOrigin mirrors PlayScn.DrawChr for SWH800 with
// zero actor movement shift: defx=-UNITX*2+AAX+14=-66 and defy=-UNITY*2=-64.
func DelphiHumanActorScreenOrigin(actorX, actorY int, view WorldMapView) (int, int) {
	return (actorX-view.ClientLeft)*48 - 66, (actorY-view.ClientTop-1)*32 - 64
}

func worldTileOrigin(cellX,cellY int,layer gameassets.WorldLayer,view WorldMapView)(int,int) {
	x:=(cellX-view.ClientLeft)*48-66-view.ShiftX
	yBase:=-96
	if layer==gameassets.WorldLayerMiddle { yBase=-64 }
	return x,(cellY-view.ClientTop)*32+yBase-view.ShiftY
}

func (r *WorldMapRenderer) Close() {
	if r==nil { return }
	for key,texture:=range r.textures { texture.Dispose(); delete(r.textures,key) }
	if r.world!=nil { r.world.Close() }
	r.world=nil
}

func worldMax(a,b int)int { if a>b{return a};return b }
func worldMin(a,b int)int { if a<b{return a};return b }
