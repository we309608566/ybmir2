package gameassets

import (
	"image"
	"image/color"
	"math"
	"sync"
)

type darkPaletteLookup [31][256]byte

var darkPaletteCache sync.Map // map[[256]color.RGBA]*darkPaletteLookup

// DarkenFrame reproduces cliUtil.MakeDark's HeavyDarkColorLevel lookup.
// The input level is the Delphi table row (1..30); palette matching uses
// Manhattan RGB distance and keeps the first palette entry on ties.
func DarkenFrame(frame *SceneFrame, level int) (*image.RGBA, bool) {
	maxInt := int(^uint(0) >> 1)
	if frame == nil || frame.Image == nil || level < 1 || level > 30 ||
		frame.Width <= 0 || frame.Height <= 0 ||
		frame.Width > maxInt/4/frame.Height ||
		frame.Image.Rect.Dx() != frame.Width || frame.Image.Rect.Dy() != frame.Height ||
		len(frame.Indices) != frame.Width*frame.Height {
		return nil, false
	}
	lookup := lookupDarkPalette(frame.Palette)
	out := image.NewRGBA(frame.Image.Rect)
	for i, sourceIndex := range frame.Indices {
		mapped := lookup[level][sourceIndex]
		c := frame.Palette[mapped]
		offset := i * 4
		out.Pix[offset+0] = c.R
		out.Pix[offset+1] = c.G
		out.Pix[offset+2] = c.B
		if mapped != 0 {
			out.Pix[offset+3] = 255
		}
	}
	return out, true
}

func lookupDarkPalette(palette [256]color.RGBA) *darkPaletteLookup {
	if cached, ok := darkPaletteCache.Load(palette); ok {
		return cached.(*darkPaletteLookup)
	}
	lookup := new(darkPaletteLookup)
	for level := 0; level <= 30; level++ {
		for source := 0; source < 256; source++ {
			c := palette[source]
			target := [3]int{
				clampPaletteChannel(int(math.RoundToEven(float64(c.R)*float64(level+1)/31)) - 5),
				clampPaletteChannel(int(math.RoundToEven(float64(c.G)*float64(level+1)/31)) - 5),
				clampPaletteChannel(int(math.RoundToEven(float64(c.B)*float64(level+1)/31)) - 5),
			}
			bestDistance, bestIndex := 768, 0
			for candidate := 0; candidate < 256; candidate++ {
				p := palette[candidate]
				distance := absInt(int(p.R)-target[0]) + absInt(int(p.G)-target[1]) + absInt(int(p.B)-target[2])
				if distance < bestDistance {
					bestDistance, bestIndex = distance, candidate
				}
			}
			lookup[level][source] = byte(bestIndex)
		}
	}
	actual, _ := darkPaletteCache.LoadOrStore(palette, lookup)
	return actual.(*darkPaletteLookup)
}

func clampPaletteChannel(value int) int {
	if value < 0 { return 0 }
	if value > 255 { return 255 }
	return value
}

func absInt(value int) int {
	if value < 0 { return -value }
	return value
}
