package gameassets

import (
	"image/color"
	"math"
	"sync"
)

// antiPaletteLookup is Delphi cliUtil.BuildAnti's Color256Anti table:
// [source palette index][destination palette index] -> nearest palette index.
type antiPaletteLookup [256][256]byte

var antiPaletteCache sync.Map // map[[256]color.RGBA]*antiPaletteLookup

// AntiBlendPaletteIndex reproduces Color256Anti lookup for one indexed pixel.
// Source index zero is transparent in DrawBlendEx and leaves destination intact.
func AntiBlendPaletteIndex(source, destination byte, palette [256]color.RGBA) byte {
	if source == 0 {
		return destination
	}
	return lookupAntiPalette(palette)[source][destination]
}

func lookupAntiPalette(palette [256]color.RGBA) *antiPaletteLookup {
	if cached, ok := antiPaletteCache.Load(palette); ok {
		return cached.(*antiPaletteLookup)
	}
	lookup := new(antiPaletteLookup)
	for source := 0; source < 256; source++ {
		src := palette[source]
		for destination := 0; destination < 256; destination++ {
			dst := palette[destination]
			target := [3]int{
				antiBlendChannel(src.R, dst.R),
				antiBlendChannel(src.G, dst.G),
				antiBlendChannel(src.B, dst.B),
			}
			bestDistance, bestIndex := 768, 0
			for candidate := 0; candidate < 256; candidate++ {
				p := palette[candidate]
				distance := absInt(int(p.R)-target[0]) +
					absInt(int(p.G)-target[1]) +
					absInt(int(p.B)-target[2])
				if distance < bestDistance {
					bestDistance, bestIndex = distance, candidate
				}
			}
			lookup[source][destination] = byte(bestIndex)
		}
	}
	actual, _ := antiPaletteCache.LoadOrStore(palette, lookup)
	return actual.(*antiPaletteLookup)
}

// Delphi Round uses banker's rounding for exact half-way values.
func antiBlendChannel(source, destination uint8) int {
	value := float64(source) + (255-float64(source))*float64(destination)/255
	return clampPaletteChannel(int(math.RoundToEven(value)))
}
