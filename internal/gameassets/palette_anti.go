package gameassets

import (
	"image/color"
	"math"
	"sync"
)

// antiPaletteLookup is Delphi cliUtil.BuildAnti's Color256Anti table:
// [source palette index][destination palette index] -> nearest palette index.
const delphiSWH800BlendWidthLimit = 900 // SCREENWIDTH(800) + 100 in cliUtil.DrawBlendEx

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

// WarmAntiBlendPalette builds Delphi's 256x256 nearest-palette blend table.
// Call it during asynchronous asset preparation, not from the render path.
func WarmAntiBlendPalette(palette [256]color.RGBA) {
	_ = lookupAntiPalette(palette)
}

// AntiBlendIndexedFrame applies Delphi DrawBlendEx mode 1 to an indexed source
// frame over a destination index buffer. Both buffers must use source.Palette.
// Destination pixels outside the clipped source rectangle remain unchanged.
// This CPU-side primitive lets the renderer maintain an indexed scene mirror;
// it does not read pixels back from an Ebitengine GPU image.
func AntiBlendIndexedFrame(destination []byte, destinationWidth, destinationHeight int, source *SceneFrame, x, y int) bool {
	maximum := int(^uint(0) >> 1)
	if source == nil || destinationWidth <= 0 || destinationHeight <= 0 ||
		destinationWidth > maximum/destinationHeight ||
		source.Width <= 0 || source.Height <= 0 ||
		source.Width > maximum/source.Height ||
		len(destination) != destinationWidth*destinationHeight ||
		len(source.Indices) != source.Width*source.Height {
		return false
	}

	// cliUtil.DrawBlendEx uses the SWH800 destination surface dimensions
	// and copies complete 4-byte words with rep movsd.
	if x >= destinationWidth || y >= destinationHeight ||
		x <= -source.Width || y <= -source.Height {
		return true
	}
	sourceLeft, sourceTop := 0, 0
	sourceWidth, sourceBottom := source.Width, source.Height
	destX, destY := x, y
	if destX < 0 {
		sourceLeft = -destX
		sourceWidth += destX
		destX = 0
	}
	if destY < 0 {
		sourceTop = -destY
		sourceBottom = source.Height
		destY = 0
	}
	if sourceWidth > source.Width-sourceLeft {
		sourceWidth = source.Width-sourceLeft
	}
	if sourceBottom > source.Height {
		sourceBottom = source.Height
	}
	if sourceWidth > destinationWidth-destX {
		sourceWidth = (destinationWidth-destX)/4*4
	}
	if sourceBottom-sourceTop > destinationHeight-destY {
		sourceBottom = destinationHeight-destY+sourceTop
	}
	if (destX+sourceWidth)*(destY+sourceBottom-sourceTop) > destinationWidth*destinationHeight {
		sourceBottom = sourceTop+(sourceBottom-sourceTop)/2
	}
	if sourceWidth <= 0 || sourceWidth > delphiSWH800BlendWidthLimit ||
		sourceBottom <= 0 || sourceLeft >= source.Width || sourceTop >= source.Height || sourceTop >= sourceBottom {
		return true
	}
	copyWidth := sourceWidth/4*4
	if copyWidth <= 0 {
		return true
	}

	lookup := lookupAntiPalette(source.Palette)
	for sy := sourceTop; sy < sourceBottom; sy++ {
		sourceOffset := sy*source.Width
		destinationOffset := (destY+sy-sourceTop)*destinationWidth + destX
		for sx := 0; sx < copyWidth; sx++ {
			sourceIndex := source.Indices[sourceOffset+sourceLeft+sx]
			if sourceIndex == 0 { continue }
			destinationIndex := destination[destinationOffset+sx]
			destination[destinationOffset+sx] = lookup[sourceIndex][destinationIndex]
		}
	}
	return true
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

