package client

import (
	"image"
	"image/color"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/we309608566/ybmir2/internal/gameassets"
)

// indexedAntiBlendOverlay returns only the pixels changed by a Delphi
// Color256Anti blit. Transparent source pixels stay transparent, so drawing
// this overlay over the already-rendered scene reproduces the indexed result.
func indexedAntiBlendOverlay(surface *gameassets.IndexedSurface, source *gameassets.SceneFrame, x, y int) *image.RGBA {
	if surface == nil || source == nil || surface.Width <= 0 || surface.Height <= 0 ||
		surface.Width > int(^uint(0)>>1)/surface.Height ||
		len(surface.Pixels) != surface.Width*surface.Height ||
		source.Width <= 0 || source.Height <= 0 ||
		source.Width > int(^uint(0)>>1)/source.Height ||
		len(source.Indices) != source.Width*source.Height {
		return nil
	}
	out := image.NewRGBA(image.Rect(0, 0, source.Width, source.Height))
	for sy := 0; sy < source.Height; sy++ {
		dy := y + sy
		if dy < 0 || dy >= surface.Height {
			continue
		}
		for sx := 0; sx < source.Width; sx++ {
			dx := x + sx
			if dx < 0 || dx >= surface.Width || source.Indices[sy*source.Width+sx] == 0 {
				continue
			}
			index := surface.Pixels[dy*surface.Width+dx]
			c := surface.Palette[index]
			out.SetRGBA(sx, sy, color.RGBA{R: c.R, G: c.G, B: c.B, A: 255})
		}
	}
	return out
}

func drawIndexedAntiBlendOverlay(screen *ebiten.Image, surface *gameassets.IndexedSurface, source *gameassets.SceneFrame, x, y int) bool {
	if screen == nil || surface == nil || source == nil ||
		surface.Width <= 0 || surface.Height <= 0 ||
		surface.Width > int(^uint(0)>>1)/surface.Height ||
		len(surface.Pixels) != surface.Width*surface.Height ||
		source.Width <= 0 || source.Height <= 0 ||
		source.Width > int(^uint(0)>>1)/source.Height ||
		len(source.Indices) != source.Width*source.Height ||
		!surface.DrawAntiBlendFrame(source, x, y) {
		return false
	}
	overlay := indexedAntiBlendOverlay(surface, source, x, y)
	if overlay == nil {
		return false
	}
	texture := ebiten.NewImageFromImage(overlay)
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(float64(x), float64(y))
	screen.DrawImage(texture, op)
	return true
}
