package gameassets

import (
	"image/color"
	"testing"
)

func TestAntiBlendPaletteIndexTransparentSource(t *testing.T) {
	var palette [256]color.RGBA
	palette[7] = color.RGBA{R: 90, G: 40, B: 20, A: 255}
	if got := AntiBlendPaletteIndex(0, 7, palette); got != 7 {
		t.Fatalf("transparent source changed destination: got %d, want 7", got)
	}
}

func TestAntiBlendPaletteIndexWhiteOverBlack(t *testing.T) {
	var palette [256]color.RGBA
	palette[1] = color.RGBA{R: 255, G: 255, B: 255, A: 255}
	if got := AntiBlendPaletteIndex(1, 0, palette); got != 1 {
		t.Fatalf("white over black = %d, want palette index 1", got)
	}
}

func TestAntiBlendIndexedFrameMatchesDelphiFourByteCopyAndTransparentKey(t *testing.T) {
	var palette [256]color.RGBA
	palette[1] = color.RGBA{R: 255, G: 255, B: 255, A: 255}
	source := &SceneFrame{Width: 8, Height: 1, Palette: palette, Indices: []byte{1, 0, 1, 1, 1, 1, 1, 1}}
	destination := make([]byte, 8)
	if !AntiBlendIndexedFrame(destination, 8, 1, source, -1, 0) {
		t.Fatal("valid clipped blend was rejected")
	}
	if want := []byte{0, 1, 1, 1, 0, 0, 0, 0}; !equalBytes(destination, want) {
		t.Fatalf("clipped destination = %v, want %v", destination, want)
	}
}

func TestAntiBlendIndexedFrameAppliesWidthLimitAfterClipping(t *testing.T) {
	var palette [256]color.RGBA
	palette[1] = color.RGBA{R: 255, G: 255, B: 255, A: 255}
	source := &SceneFrame{Width: 901, Height: 1, Palette: palette, Indices: make([]byte, 901)}
	for i := range source.Indices {
		source.Indices[i] = 1
	}
	destination := make([]byte, 900)
	if !AntiBlendIndexedFrame(destination, 900, 1, source, -1, 0) {
		t.Fatal("valid clipped frame was rejected")
	}
	if destination[899] != 1 {
		t.Fatalf("last clipped destination pixel = %d, want 1", destination[899])
	}
	unclipped := make([]byte, 901)
	if !AntiBlendIndexedFrame(unclipped, 901, 1, source, 0, 0) {
		t.Fatal("oversized source should be safely skipped, not rejected")
	}
	for i, pixel := range unclipped {
		if pixel != 0 {
			t.Fatalf("oversized source unexpectedly wrote pixel %d", i)
		}
	}
}

func TestAntiBlendIndexedFrameRejectsInvalidBuffers(t *testing.T) {
	source := &SceneFrame{Width: 1, Height: 1, Indices: []byte{1}}
	if AntiBlendIndexedFrame(nil, 1, 1, source, 0, 0) {
		t.Fatal("accepted a destination with the wrong length")
	}
	if AntiBlendIndexedFrame(make([]byte, 1), 1, 1, nil, 0, 0) {
		t.Fatal("accepted a nil source frame")
	}
}

func TestAntiBlendIndexedFrameRejectsDimensionOverflow(t *testing.T) {
	maxInt := int(^uint(0) >> 1)
	source := &SceneFrame{Width: 1, Height: 1, Indices: []byte{1}}
	if AntiBlendIndexedFrame(nil, maxInt, 2, source, 0, 0) {
		t.Fatal("accepted overflowing destination dimensions")
	}
	source.Width, source.Height = maxInt, 2
	if AntiBlendIndexedFrame(nil, 1, 1, source, 0, 0) {
		t.Fatal("accepted overflowing source dimensions")
	}
}

func equalBytes(a, b []byte) bool {
	if len(a) != len(b) { return false }
	for i := range a {
		if a[i] != b[i] { return false }
	}
	return true
}

func TestAntiBlendPaletteIndexUsesDelphiColor256AntiNearestPalette(t *testing.T) {
	var palette [256]color.RGBA
	palette[1] = color.RGBA{R: 128, A: 255}
	palette[2] = color.RGBA{G: 128, A: 255}
	palette[3] = color.RGBA{R: 128, G: 128, A: 255}
	if got := AntiBlendPaletteIndex(1, 2, palette); got != 3 {
		t.Fatalf("Color256Anti(1,2) = %d, want nearest palette index 3", got)
	}
}
