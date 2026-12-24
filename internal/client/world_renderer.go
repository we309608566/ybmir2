package client

import (
	"fmt"
	"image"
	"sort"
	"time"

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
type worldCellKey struct { x, y int }
type preparedFrontCell struct { texture worldTextureKey; blend bool; animationFrames, animationTick, doorOffset int }
type frontFrameMeta struct { width, height, hotX, hotY int }

// PreparedWorldMap contains CPU-decoded frames for the current viewport.
// PrepareWorldMap must run off the Ebitengine game loop; DrawBaseLayers performs no file IO or WIL decoding.
type PreparedWorldMap struct {
	World *gameassets.WorldMapAssets
	View WorldMapView
	frames map[worldTextureKey]*image.RGBA
	indexedFrames map[worldTextureKey]*gameassets.SceneFrame
	frontCells map[worldCellKey]preparedFrontCell
	frontMeta map[worldTextureKey]frontFrameMeta
}

// PrepareWorldMap pre-decodes visible ground, middle, and front frames. Call it from a worker goroutine.
func PrepareWorldMap(world *gameassets.WorldMapAssets, view WorldMapView) (*PreparedWorldMap, error) {
	if world == nil || world.Data == nil { return nil, fmt.Errorf("world renderer: map is nil") }
	if view.ClientRight < view.ClientLeft || view.ClientBottom < view.ClientTop { return nil, fmt.Errorf("world renderer: invalid client rectangle") }
	prepared := &PreparedWorldMap{World: world, View: view, frames: make(map[worldTextureKey]*image.RGBA), indexedFrames: make(map[worldTextureKey]*gameassets.SceneFrame), frontCells: make(map[worldCellKey]preparedFrontCell), frontMeta: make(map[worldTextureKey]frontFrameMeta)}
	data := world.Data
	left, right := worldMax(0, view.ClientLeft-2), worldMin(data.Width-1, view.ClientRight+1)
	top, bottom := worldMax(0, view.ClientTop-1), worldMin(data.Height-1, view.ClientBottom+1)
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
		frame, palette, err := world.FrameForCell(x, y, layer)
		if err != nil { return fmt.Errorf("world renderer: cell (%d,%d): %w", x, y, err) }
		if frame != nil && frame.RGBA != nil {
			prepared.frames[key] = frame.RGBA
			if len(frame.Indices) == frame.Width*frame.Height {
				prepared.indexedFrames[key] = &gameassets.SceneFrame{
					Width: frame.Width, Height: frame.Height, HotX: frame.HotX, HotY: frame.HotY,
					Image: frame.RGBA, Palette: palette, Indices: frame.Indices,
				}
			}
		}
		return nil
	}
	// Delphi completes the ground pass before beginning the middle pass.
	if left <= right && top <= bottom {
		for y:=top; y<=bottom; y++ { for x:=left; x<=right; x++ {
			if x&1 != 0 || y&1 != 0 { continue }
			if err:=load(x,y,gameassets.WorldLayerBack); err!=nil { return nil,err }
		} }
		for y:=top; y<=bottom; y++ { for x:=left; x<=right; x++ {
			if err:=load(x,y,gameassets.WorldLayerMiddle); err!=nil { return nil,err }
		} }
	}

	// Delphi DrawChrMap scans front objects from ClientTop-1 through
	// ClientBottom+LONGHEIGHT_IMAGE (35 rows), and two cells beyond X.
	frontLeft, frontRight, frontTop, frontBottom := frontObjectScanBounds(view, data.Width, data.Height)
	for y:=frontTop; y<=frontBottom; y++ { for x:=frontLeft; x<=frontRight; x++ {
		info := data.InfoAt(x,y)
		if info.FrontImage < 0 { continue }
		baseIndex := info.FrontImage
		animationFrames := int(info.FrontAniFrame & 0x7F)
		animationTick := int(info.FrontAniTick)
		doorOffset := 0
		if info.FrontDoorIndex&0x7F > 0 && info.FrontDoorOffset&0x80 != 0 {
			doorOffset = int(info.FrontDoorOffset & 0x7F)
		}
		library := fmt.Sprintf("Objects%d", int(info.FrontArea)+1)
		frameCount := animationFrames
		if frameCount < 1 { frameCount = 1 }
		baseFrameLoaded := false
		for animationStep:=0; animationStep<frameCount; animationStep++ {
			index := baseIndex + animationStep + doorOffset
			key := worldTextureKey{library:library,index:index}
			if _, exists := prepared.frames[key]; exists {
				if animationStep == 0 {
					baseFrameLoaded = true
					if info.FrontAniFrame&0x80 != 0 {
						meta := prepared.frontMeta[key]
						if (meta.width != 48 || meta.height != 32) {
							if indexedFrame := prepared.indexedFrames[key]; indexedFrame != nil {
								gameassets.WarmAntiBlendPalette(indexedFrame.Palette)
							}
						}
					}
				}
				continue
			}
			frame, palette, err := world.FrameForFrontImageWithPalette(x,y,index)
			if err != nil { return nil, fmt.Errorf("world renderer: front cell (%d,%d) frame %d: %w",x,y,index,err) }
			if frame==nil||frame.RGBA==nil { continue }
			// Build the expensive Delphi nearest-palette table on this asset-preparation
			// worker. The first Draw must not stall while constructing 256x256x256 entries.
			if animationStep == 0 && info.FrontAniFrame&0x80 != 0 && (frame.Width != 48 || frame.Height != 32) {
				gameassets.WarmAntiBlendPalette(palette)
			}
			prepared.frames[key] = frame.RGBA
			if len(frame.Indices) == frame.Width*frame.Height {
				prepared.indexedFrames[key] = &gameassets.SceneFrame{
					Width: frame.Width, Height: frame.Height, HotX: frame.HotX, HotY: frame.HotY,
					Image: frame.RGBA, Palette: palette, Indices: frame.Indices,
				}
			}
			prepared.frontMeta[key] = frontFrameMeta{width:frame.Width,height:frame.Height,hotX:int(frame.HotX),hotY:int(frame.HotY)}
			if animationStep == 0 { baseFrameLoaded = true }
		}
		if !baseFrameLoaded { continue }
		key:=worldTextureKey{library:library,index:baseIndex+doorOffset}
		prepared.frontCells[worldCellKey{x:x,y:y}]=preparedFrontCell{texture:key,blend:info.FrontAniFrame&0x80!=0,animationFrames:animationFrames,animationTick:animationTick,doorOffset:doorOffset}
	} }
	return prepared,nil
}

// WorldMapRenderer draws source-verified ground and middle layers. GPU textures are created on the Draw thread.
type WorldMapRenderer struct {
	world *gameassets.WorldMapAssets
	textures map[worldTextureKey]*ebiten.Image
	indexedScene *gameassets.IndexedSurface
	indexedSceneStorage *gameassets.IndexedSurface
	blendOverlay indexedOverlayBuffer
}

func NewWorldMapRenderer() *WorldMapRenderer { return &WorldMapRenderer{textures:make(map[worldTextureKey]*ebiten.Image)} }

// DrawBaseLayers follows GameOfMir/MirClient/PlayScn.pas: DrawTileMap and the m_MapSurface crop.
// Front objects are drawn separately by DrawFrontLayers; effects, lighting, and UI remain pending.
func (r *WorldMapRenderer) DrawBaseLayers(dst *ebiten.Image, prepared *PreparedWorldMap, view WorldMapView, mainPalette *gameassets.SceneFrame) error {
	if dst==nil || prepared==nil || prepared.World==nil || prepared.World.Data==nil { return fmt.Errorf("world renderer: destination or prepared map is nil") }
	if !sameWorldMapViewport(prepared.View,view) { return fmt.Errorf("world renderer: viewport changed; prepare visible frames again") }
	if r.world!=prepared.World { r.Close(); r.world=prepared.World }
	if r.textures==nil { r.textures=make(map[worldTextureKey]*ebiten.Image) }
	data:=prepared.World.Data
	r.resetIndexedScene(dst, mainPalette)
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
	if r.indexedScene != nil {
		indexedFrame := prepared.indexedFrames[key]
		if indexedFrame == nil || !r.indexedScene.DrawFrame(indexedFrame, px, py) {
			r.indexedScene = nil
		}
	}
	return nil
}

// DrawFrontLayers follows the two Delphi front-object passes: 48x32 objects
// first, then larger objects in map-row order with the actor callback inserted
// on its row. Animation follows PlayScn's 50ms m_nAniCount formula;
// DrawBlend blendmode=1 uses the indexed scene mirror when all visible layers share
// one palette; unmatched palettes fall back to the continuous RGB blend equation.
// WorldActorDraw is one actor's callback at its Delphi map-row pass.
// Row is the actor's world Y (m_nRy); Order preserves m_ActorList order
// within a row. FocusOverlay is used for the local player/focus redraw pass.
type WorldActorDraw struct {
	Row int
	Order uint64
	Draw func()
	DrawIndexed func() bool
	FocusOverlay bool
}

// SortWorldActorDraws orders actors by world row, retaining source actor-list
// order for actors sharing a row. Call when the actor snapshot changes, not
// once per rendered frame.
func SortWorldActorDraws(actors []WorldActorDraw) {
	sort.SliceStable(actors, func(i, j int) bool {
		if actors[i].Row == actors[j].Row {
			return actors[i].Order < actors[j].Order
		}
		return actors[i].Row < actors[j].Row
	})
}

// DrawFrontLayers preserves the original single-player callback API.
func (r *WorldMapRenderer) DrawFrontLayers(dst *ebiten.Image, prepared *PreparedWorldMap, view WorldMapView, actorRow, animationCount int, drawActor func(), drawActorIndexed func() bool) error {
	var actors []WorldActorDraw
	if drawActor != nil {
		actors = []WorldActorDraw{{
			Row: actorRow, Draw: drawActor, DrawIndexed: drawActorIndexed,
			FocusOverlay: true,
		}}
	}
	return r.DrawFrontLayersWithActors(dst, prepared, view, actors, animationCount)
}

// DrawFrontLayersWithActors follows PlayScn.DrawChrMap: draw all tile-sized
// front objects first, then scan tall front objects row-by-row and draw each
// actor after the front objects at that row. Actors must be sorted by
// SortWorldActorDraws. The local player may be redrawn in the final focus pass.
func (r *WorldMapRenderer) DrawFrontLayersWithActors(dst *ebiten.Image, prepared *PreparedWorldMap, view WorldMapView, actors []WorldActorDraw, animationCount int) error {
	if dst == nil || prepared == nil || prepared.World == nil || prepared.World.Data == nil {
		return fmt.Errorf("world renderer: destination or prepared map is nil")
	}
	if !sameWorldMapViewport(prepared.View, view) {
		return fmt.Errorf("world renderer: viewport changed; prepare visible frames again")
	}
	if r.world != prepared.World {
		r.Close()
		r.world = prepared.World
	}
	if r.textures == nil {
		r.textures = make(map[worldTextureKey]*ebiten.Image)
	}
	data := prepared.World.Data
	left, right, top, bottom := frontObjectScanBounds(view, data.Width, data.Height)
	drawCell := func(x, y int, tileSized bool) error {
		cell, ok := prepared.frontCells[worldCellKey{x: x, y: y}]
		if !ok {
			return nil
		}
		index := cell.texture.index
		if cell.animationFrames > 0 {
			cycle := cell.animationFrames * (1 + cell.animationTick)
			if cycle > 0 {
				index += frontAnimationOffset(animationCount, cell.animationFrames, cell.animationTick)
			}
		}
		key := worldTextureKey{library: cell.texture.library, index: index}
		meta, metaOK := prepared.frontMeta[key]
		if !metaOK {
			return fmt.Errorf("world renderer: front frame metadata %s[%d] is missing", key.library, key.index)
		}
		isTile := meta.width == 48 && meta.height == 32
		if isTile != tileSized {
			return nil
		}
		texture := r.textures[key]
		if texture == nil {
			pixels := prepared.frames[key]
			if pixels == nil {
				return fmt.Errorf("world renderer: prepared front frame %s[%d] is missing", key.library, key.index)
			}
			texture = ebiten.NewImageFromImage(pixels)
			r.textures[key] = texture
		}
		px, py := worldFrontObjectOrigin(x, y, meta.height, meta.hotX, meta.hotY, tileSized, cell.blend, view)
		if cell.blend && !tileSized {
			indexedFrame := prepared.indexedFrames[key]
			if r.indexedScene != nil && indexedFrame != nil &&
				r.blendOverlay.Draw(dst, r.indexedScene, indexedFrame, px, py) {
				return nil
			}
			// The palette-index mirror is unavailable (for example, the
			// frame uses a different palette). Keep the verified RGB equation
			// as a fallback, but do not claim nearest-palette equivalence.
			r.indexedScene = nil
			options := ebiten.DrawImageOptions{Blend: delphiAntiBlend}
			options.GeoM.Translate(float64(px), float64(py))
			dst.DrawImage(texture, &options)
			return nil
		}
		var options ebiten.DrawImageOptions
		options.GeoM.Translate(float64(px), float64(py))
		dst.DrawImage(texture, &options)
		if r.indexedScene != nil {
			indexedFrame := prepared.indexedFrames[key]
			if indexedFrame == nil || !r.indexedScene.DrawFrame(indexedFrame, px, py) {
				r.indexedScene = nil
			}
		}
		return nil
	}
	// Delphi's first front pass only draws exactly one-cell-sized objects.
	for y := top; y <= bottom; y++ {
		for x := left; x <= right; x++ {
			if err := drawCell(x, y, true); err != nil {
				return err
			}
		}
	}
	drawActor := func(actor WorldActorDraw) {
		if actor.Draw != nil {
			actor.Draw()
		}
		if r.indexedScene != nil && actor.DrawIndexed != nil && !actor.DrawIndexed() {
			r.indexedScene = nil
		}
	}
	actorIndex := 0
	for actorIndex < len(actors) && actors[actorIndex].Row < top {
		drawActor(actors[actorIndex])
		actorIndex++
	}
	for y := top; y <= bottom; y++ {
		for x := left; x <= right; x++ {
			if err := drawCell(x, y, false); err != nil {
				return err
			}
		}
		for actorIndex < len(actors) && actors[actorIndex].Row == y {
			drawActor(actors[actorIndex])
			actorIndex++
		}
	}
	// Actors below the viewport's front-object scan are still drawn after
	// the scanned map layers, matching the existing player fallback.
	for actorIndex < len(actors) {
		drawActor(actors[actorIndex])
		actorIndex++
	}
	// Delphi's focus overlay redraws the local player and selected actors.
	for _, actor := range actors {
		if actor.FocusOverlay {
			drawActor(actor)
		}
	}
	return nil
}

// DelphiHumanActorScreenOrigin mirrors PlayScn.DrawChr for SWH800:
// defx=-66-view.ShiftX and defy=-64-view.ShiftY. DrawHumanActor adds the
// actor's own shift back, while map layers use the negative viewport shift.
func DelphiHumanActorScreenOrigin(actorX, actorY int, view WorldMapView) (int, int) {
	return (actorX-view.ClientLeft)*48 - 66 - view.ShiftX, (actorY-view.ClientTop-1)*32 - 64 - view.ShiftY
}

// worldFrontObjectOrigin mirrors PlayScn's second front pass:
// n=defx-UNITX*2, m=defy-UNITY, then mmm=m+UNITY-imageHeight.
func worldFrontObjectOrigin(cellX, cellY, imageHeight, hotX, hotY int, tileSized, blend bool, view WorldMapView) (int, int) {
	x, y := worldTileOrigin(cellX, cellY, gameassets.WorldLayerBack, view)
	if tileSized || !blend { return x, y + 32 - imageHeight }
	// Delphi uses GetObjsEx hotspots only for alpha-special front objects.
	return x + hotX - 2, y + hotY - 68
}

func worldTileOrigin(cellX,cellY int,layer gameassets.WorldLayer,view WorldMapView)(int,int) {
	x:=(cellX-view.ClientLeft)*48-66-view.ShiftX
	yBase:=-96
	if layer==gameassets.WorldLayerMiddle { yBase=-64 }
	return x,(cellY-view.ClientTop)*32+yBase-view.ShiftY
}

func (r *WorldMapRenderer) resetIndexedScene(dst *ebiten.Image, mainPalette *gameassets.SceneFrame) {
	r.indexedScene = nil
	if dst == nil || mainPalette == nil { return }
	width, height := dst.Bounds().Dx(), dst.Bounds().Dy()
	if r.indexedSceneStorage == nil ||
		r.indexedSceneStorage.Width != width || r.indexedSceneStorage.Height != height {
		surface, ok := gameassets.NewIndexedSurface(width, height, mainPalette.Palette)
		if !ok { r.indexedSceneStorage = nil; return }
		r.indexedSceneStorage = surface
	} else if !r.indexedSceneStorage.Reset(mainPalette.Palette) {
		r.indexedSceneStorage = nil
		return
	}
	// Delphi initializes Color256Anti from DxDraw.ColorTable, which is set
	// from g_WMainImages.MainPalette (Prguse.wil), not from the map's WIL.
	r.indexedScene = r.indexedSceneStorage
}

// IndexedSurface exposes the CPU mirror used for source-accurate indexed blends.
func (r *WorldMapRenderer) IndexedSurface() *gameassets.IndexedSurface {
	if r == nil { return nil }
	return r.indexedScene
}

// InvalidateIndexedSurface disables exact palette blending after a layer cannot
// be represented in the same source palette as the existing mirror.
func (r *WorldMapRenderer) InvalidateIndexedSurface() {
	if r != nil { r.indexedScene = nil }
}

func (r *WorldMapRenderer) Close() {
	if r==nil { return }
	for key,texture:=range r.textures { texture.Dispose(); delete(r.textures,key) }
	if r.world!=nil { r.world.Close() }
	r.world=nil
	r.indexedScene=nil
	r.indexedSceneStorage=nil
	r.blendOverlay.Close()
}

// advanceWorldAnimationClock mirrors PlayScn's one-step timer: when at least
// 50ms elapsed, increment once and reset the baseline to the current tick.
// Delphi does not catch up multiple animation frames after a delayed update.
func advanceWorldAnimationClock(count int, last, now time.Time) (int, time.Time) {
	if last.IsZero() || now.Before(last) {
		return count, now
	}
	if now.Sub(last) < 50*time.Millisecond {
		return count, last
	}
	count++
	if count > 100000 {
		count = 0
	}
	return count, now
}

// frontAnimationOffset ports PlayScn.DrawChrMap's 50ms animation formula.
func frontAnimationOffset(animationCount, frameCount, tick int) int {
	if frameCount<=0 { return 0 }
	cycle:=frameCount*(1+tick)
	if cycle<=0 { return 0 }
	return (animationCount%cycle)/(1+tick)
}

// frontObjectScanBounds ports the Delphi DrawChrMap scan window:
// two columns of horizontal overhang and 35 rows of tall-object overhang.
func frontObjectScanBounds(view WorldMapView, mapWidth, mapHeight int) (left, right, top, bottom int) {
	return worldMax(0,view.ClientLeft-2), worldMin(mapWidth-1,view.ClientRight+2),
		worldMax(0,view.ClientTop-1), worldMin(mapHeight-1,view.ClientBottom+35)
}

func sameWorldMapViewport(a, b WorldMapView) bool {
	return a.ClientLeft == b.ClientLeft && a.ClientTop == b.ClientTop &&
		a.ClientRight == b.ClientRight && a.ClientBottom == b.ClientBottom
}

func worldMax(a,b int)int { if a>b{return a};return b }
func worldMin(a,b int)int { if a<b{return a};return b }
