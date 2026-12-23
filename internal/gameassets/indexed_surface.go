package gameassets

import (
	"image/color"
)

// IndexedSurface is a CPU-side 8-bit scene mirror for Delphi-style indexed
// compositing. All frames drawn onto it must use the same 256-color palette.
// It is deliberately independent of Ebitengine so no GPU readback is needed.
type IndexedSurface struct {
	Width   int
	Height  int
	Palette [256]color.RGBA
	Pixels  []byte
}

func NewIndexedSurface(width, height int, palette [256]color.RGBA) (*IndexedSurface, bool) {
	if width <= 0 || height <= 0 || width > int(^uint(0)>>1)/height {
		return nil, false
	}
	return &IndexedSurface{
		Width: width, Height: height, Palette: palette,
		Pixels: make([]byte, width*height),
	}, true
}

// DrawFrame performs the normal indexed WIL blit used to build the scene
// mirror. WIL palette index zero is transparent, matching the source client.
func (s *IndexedSurface) DrawFrame(frame *SceneFrame, x, y int) bool {
	if s == nil || frame == nil || !s.valid() || !validIndexedFrame(frame) || frame.Palette != s.Palette {
		return false
	}
	left, top := maxInt(0, -x), maxInt(0, -y)
	right, bottom := minInt(frame.Width, s.Width-x), minInt(frame.Height, s.Height-y)
	if left >= right || top >= bottom {
		return true
	}
	for sy := top; sy < bottom; sy++ {
		sourceOffset := sy * frame.Width
		destinationOffset := (y+sy)*s.Width + x
		for sx := left; sx < right; sx++ {
			index := frame.Indices[sourceOffset+sx]
			if index != 0 {
				s.Pixels[destinationOffset+sx] = index
			}
		}
	}
	return true
}

// DrawAntiBlendFrame applies the Delphi Color256Anti lookup to this scene
// mirror. Call it at the same draw-order point as the original DrawBlend.
func (s *IndexedSurface) DrawAntiBlendFrame(frame *SceneFrame, x, y int) bool {
	if s == nil || frame == nil || !s.valid() || !validIndexedFrame(frame) || frame.Palette != s.Palette {
		return false
	}
	return AntiBlendIndexedFrame(s.Pixels, s.Width, s.Height, frame, x, y)
}

func (s *IndexedSurface) valid() bool {
	return s.Width > 0 && s.Height > 0 &&
		s.Width <= int(^uint(0)>>1)/s.Height &&
		len(s.Pixels) == s.Width*s.Height
}

func validIndexedFrame(frame *SceneFrame) bool {
	return frame.Width > 0 && frame.Height > 0 &&
		frame.Width <= int(^uint(0)>>1)/frame.Height &&
		len(frame.Indices) == frame.Width*frame.Height
}
