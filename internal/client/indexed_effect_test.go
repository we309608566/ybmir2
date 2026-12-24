package client

import (
	"image/color"
	"testing"

	"github.com/we309608566/ybmir2/internal/gameassets"
)

func TestIndexedAntiBlendOverlayKeepsTransparentSourcePixels(t *testing.T) {
	var palette [256]color.RGBA
	palette[1] = color.RGBA{R: 255, G: 255, B: 255, A: 255}
	palette[2] = color.RGBA{R: 0, G: 0, B: 0, A: 255}
	surface, ok := gameassets.NewIndexedSurface(4, 1, palette)
	if !ok {
		t.Fatal("NewIndexedSurface failed")
	}
	for i := range surface.Pixels { surface.Pixels[i] = 2 }
	source := &gameassets.SceneFrame{
		Width: 4, Height: 1, Palette: palette,
		Indices: []byte{1, 0, 1, 0},
	}
	if !surface.DrawAntiBlendFrame(source, 0, 0) {
		t.Fatal("DrawAntiBlendFrame failed")
	}
	overlay := indexedAntiBlendOverlay(surface, source, 0, 0)
	if overlay == nil {
		t.Fatal("indexedAntiBlendOverlay returned nil")
	}
	if got := overlay.RGBAAt(0, 0); got != palette[1] {
		t.Fatalf("opaque blended pixel = %#v, want %#v", got, palette[1])
	}
	if got := overlay.RGBAAt(1, 0).A; got != 0 {
		t.Fatalf("transparent source pixel alpha = %d, want 0", got)
	}
}


func TestIndexedAntiBlendOverlayRejectsMalformedBuffers(t *testing.T) {
	var palette [256]color.RGBA
	surface, ok := gameassets.NewIndexedSurface(2, 1, palette)
	if !ok {
		t.Fatal("NewIndexedSurface failed")
	}
	malformedFrame := &gameassets.SceneFrame{Width: 2, Height: 1, Palette: palette, Indices: []byte{1}}
	if got := indexedAntiBlendOverlay(surface, malformedFrame, 0, 0); got != nil {
		t.Fatal("indexedAntiBlendOverlay accepted a truncated source buffer")
	}
	if surface.DrawAntiBlendFrame(malformedFrame, 0, 0) {
		t.Fatal("DrawAntiBlendFrame accepted a truncated source buffer")
	}
	surface.Pixels = surface.Pixels[:1]
	validFrame := &gameassets.SceneFrame{Width: 1, Height: 1, Palette: palette, Indices: []byte{1}}
	if got := indexedAntiBlendOverlay(surface, validFrame, 0, 0); got != nil {
		t.Fatal("indexedAntiBlendOverlay accepted a truncated surface buffer")
	}
}
