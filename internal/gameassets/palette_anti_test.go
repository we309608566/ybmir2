package gameassets

import (
	"image/color"
	"testing"
)

func TestAntiBlendPaletteIndexUsesDelphiNearestPaletteLookup(t *testing.T) {
	var palette [256]color.RGBA
	// A deliberately sparse palette makes the expected nearest entry explicit.
	palette[0] = color.RGBA{A: 0}
	palette[1] = color.RGBA{R: 0, G: 0, B: 0, A: 255}
	palette[2] = color.RGBA{R: 255, G: 255, B: 255, A: 255}
	palette[3] = color.RGBA{R: 128, G: 128, B: 128, A: 255}

	if got := AntiBlendPaletteIndex(0, 2, palette); got != 2 {
		t.Fatalf("transparent source returned palette index %d, want destination index 2", got)
	}
	// White over black resolves to white. The original Delphi routine performs
	// the RGB anti equation, then selects the closest palette entry.
	if got := AntiBlendPaletteIndex(2, 1, palette); got != 2 {
		t.Fatalf("white over black mapped to index %d, want 2", got)
	}
	// Black over white remains white under the anti equation.
	if got := AntiBlendPaletteIndex(1, 2, palette); got != 2 {
		t.Fatalf("black over white mapped to index %d, want 2", got)
	}
}

func TestAntiBlendChannelUsesDelphiBankersRounding(t *testing.T) {
	cases := []struct {
		source, destination uint8
		want int
	}{
		{0, 0, 0},
		{255, 0, 255},
		{0, 255, 255},
		{0, 128, 128},
	}
	for _, tc := range cases {
		if got := antiBlendChannel(tc.source, tc.destination); got != tc.want {
			t.Errorf("antiBlendChannel(%d,%d)=%d, want %d", tc.source, tc.destination, got, tc.want)
		}
	}
}
