package gameassets

import (
	"image/color"
	"testing"
)

func TestIndexedSurfaceDrawAndAntiBlendFrame(t *testing.T) {
	var palette [256]color.RGBA
	palette[1] = color.RGBA{R: 255, G: 255, B: 255, A: 255}
	palette[2] = color.RGBA{R: 100, G: 100, B: 100, A: 255}
	surface, ok := NewIndexedSurface(4, 2, palette)
	if !ok { t.Fatal("failed to create indexed surface") }

	background := &SceneFrame{Width: 4, Height: 2, Palette: palette, Indices: []byte{2, 2, 2, 2, 2, 2, 2, 2}}
	if !surface.DrawFrame(background, 0, 0) { t.Fatal("background draw failed") }
	effect := &SceneFrame{Width: 4, Height: 2, Palette: palette, Indices: []byte{1, 0, 0, 1, 0, 1, 1, 0}}
	if !surface.DrawAntiBlendFrame(effect, 0, 0) { t.Fatal("effect blend failed") }

	if want := []byte{1, 2, 2, 1, 2, 1, 1, 2}; !equalBytes(surface.Pixels, want) {
		t.Fatalf("unexpected indexed composition: %v, want %v", surface.Pixels, want)
	}
}

func TestIndexedSurfaceRejectsDifferentPalette(t *testing.T) {
	var base, other [256]color.RGBA
	other[1] = color.RGBA{R: 1, A: 255}
	surface, ok := NewIndexedSurface(1, 1, base)
	if !ok { t.Fatal("failed to create indexed surface") }
	frame := &SceneFrame{Width: 1, Height: 1, Palette: other, Indices: []byte{1}}
	if surface.DrawFrame(frame, 0, 0) { t.Fatal("accepted frame with a different palette") }
	if surface.DrawAntiBlendFrame(frame, 0, 0) { t.Fatal("blended frame with a different palette") }
}

func TestNewIndexedSurfaceRejectsInvalidDimensions(t *testing.T) {
	if _, ok := NewIndexedSurface(0, 1, [256]color.RGBA{}); ok {
		t.Fatal("accepted zero width")
	}
	if _, ok := NewIndexedSurface(-1, 1, [256]color.RGBA{}); ok {
		t.Fatal("accepted negative width")
	}
}

func TestIndexedSurfaceBlitsHandleExtremeCoordinates(t *testing.T) {
	var palette [256]color.RGBA
	surface, ok := NewIndexedSurface(2, 2, palette)
	if !ok {
		t.Fatal("failed to create indexed surface")
	}
	frame := &SceneFrame{Width: 2, Height: 2, Palette: palette, Indices: []byte{0, 0, 0, 1}}
	minimum := -int(^uint(0)>>1) - 1
	maximum := int(^uint(0) >> 1)
	for _, position := range []int{minimum, maximum} {
		if !surface.DrawFrame(frame, position, 0) {
			t.Fatalf("DrawFrame rejected fully clipped extreme x=%d", position)
		}
		if !surface.DrawAntiBlendFrame(frame, position, 0) {
			t.Fatalf("DrawAntiBlendFrame rejected fully clipped extreme x=%d", position)
		}
	}
	if !surface.DrawFrame(frame, -1, -1) {
		t.Fatal("DrawFrame rejected a partially visible frame")
	}
	if surface.Pixels[0] != 1 {
		t.Fatalf("partially visible pixel = %d, want 1", surface.Pixels[0])
	}
}

func TestIndexedSurfaceResetReusesAndClearsPixelBuffer(t *testing.T) {
	var first, second [256]color.RGBA
	first[1] = color.RGBA{R: 10, A: 255}
	second[2] = color.RGBA{G: 20, A: 255}
	surface, ok := NewIndexedSurface(3, 2, first)
	if !ok { t.Fatal("failed to create indexed surface") }
	for i := range surface.Pixels { surface.Pixels[i] = 1 }
	storage := &surface.Pixels[0]
	if !surface.Reset(second) { t.Fatal("reset rejected valid surface") }
	if &surface.Pixels[0] != storage { t.Fatal("reset reallocated pixel storage") }
	for i, pixel := range surface.Pixels {
		if pixel != 0 { t.Fatalf("pixel %d after reset = %d, want 0", i, pixel) }
	}
	if surface.Palette != second { t.Fatal("reset did not update palette") }
}
