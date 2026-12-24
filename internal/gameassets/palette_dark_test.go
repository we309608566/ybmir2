package gameassets

import (
	"image"
	"image/color"
	"testing"
)

func TestDarkenFrameMatchesDelphiHeavyDarkPaletteLookup(t *testing.T) {
	var palette [256]color.RGBA
	palette[0] = color.RGBA{A: 0}
	palette[1] = color.RGBA{R: 250, G: 250, B: 250, A: 255}
	frame := &SceneFrame{
		Width: 2, Height: 1,
		Image: image.NewRGBA(image.Rect(0, 0, 2, 1)),
		Palette: palette,
		Indices: []byte{0, 1},
	}
	dark, ok := DarkenFrame(frame, 1)
	if !ok { t.Fatal("DarkenFrame rejected indexed frame") }
	if got := dark.Pix[3]; got != 0 {
		t.Fatalf("palette index 0 transparency alpha = %d, want 0", got)
	}
	if got := dark.Pix[7]; got != 0 {
		t.Fatalf("level 1 should map near-black palette index to transparent index 0, got alpha %d", got)
	}
	bright, ok := DarkenFrame(frame, 30)
	if !ok { t.Fatal("DarkenFrame rejected indexed frame at level 30") }
	if got := bright.Pix[7]; got != 255 {
		t.Fatalf("level 30 should retain nearest bright palette index, alpha=%d", got)
	}
	if got := bright.Pix[4]; got != 250 || bright.Pix[5] != 250 || bright.Pix[6] != 250 {
		t.Fatalf("level 30 RGB = (%d,%d,%d), want (250,250,250)", got, bright.Pix[5], bright.Pix[6])
	}
}

func TestDarkenFrameRejectsDimensionOverflow(t *testing.T) {
	maxInt := int(^uint(0) >> 1)
	frame := &SceneFrame{Width: maxInt, Height: 2, Image: image.NewRGBA(image.Rect(0, 0, 1, 1)), Indices: []byte{1}}
	if _, ok := DarkenFrame(frame, 1); ok {
		t.Fatal("accepted overflowing frame dimensions")
	}
}

func TestDarkenFrameRejectsRGBAOutputSizeOverflow(t *testing.T) {
	maxInt := int(^uint(0) >> 1)
	width := maxInt/4 + 1
	frame := &SceneFrame{
		Width: width, Height: 1,
		Image: &image.RGBA{Rect: image.Rect(0, 0, width, 1)},
	}
	if _, ok := DarkenFrame(frame, 1); ok {
		t.Fatal("accepted dimensions whose RGBA output byte count overflows int")
	}
}

func TestDarkenFrameRejectsImageAndIndexDimensionMismatch(t *testing.T) {
	frame := &SceneFrame{
		Width: 2, Height: 1,
		Image: image.NewRGBA(image.Rect(0, 0, 1, 1)),
		Indices: []byte{1, 1},
	}
	if _, ok := DarkenFrame(frame, 1); ok {
		t.Fatal("accepted image bounds that do not match indexed frame dimensions")
	}
}

func TestDarkenFrameRejectsNonIndexedAndInvalidLevels(t *testing.T) {
	frame := &SceneFrame{Width: 1, Height: 1, Image: image.NewRGBA(image.Rect(0, 0, 1, 1))}
	if _, ok := DarkenFrame(frame, 1); ok { t.Fatal("accepted frame without original palette indices") }
	frame.Indices = []byte{1}
	if _, ok := DarkenFrame(frame, 0); ok { t.Fatal("accepted out-of-range dark level 0") }
	if _, ok := DarkenFrame(frame, 31); ok { t.Fatal("accepted out-of-range dark level 31") }
}
