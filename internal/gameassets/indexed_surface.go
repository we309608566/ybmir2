package gameassets

import "image/color"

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

// Reset clears the indexed scene and updates its palette without reallocating
// the backing pixel buffer. It is intended for per-frame scene reconstruction.
func (s *IndexedSurface) Reset(palette [256]color.RGBA) bool {
	if s == nil || !s.valid() { return false }
	s.Palette = palette
	clear(s.Pixels)
	return true
}

// DrawFrame performs the normal indexed WIL blit used to build the scene
// mirror. WIL palette index zero is transparent, matching the source client.
func (s *IndexedSurface) DrawFrame(frame *SceneFrame, x, y int) bool {
	if s == nil || frame == nil || !s.valid() || !validIndexedFrame(frame) || frame.Palette != s.Palette {
		return false
	}
	sourceX, sourceY, destinationX, destinationY, width, height, visible := clipIndexedBlit(frame.Width, frame.Height, s.Width, s.Height, x, y)
	if !visible {
		return true
	}
	for row := 0; row < height; row++ {
		sourceOffset := (sourceY+row)*frame.Width + sourceX
		destinationOffset := (destinationY+row)*s.Width + destinationX
		for column := 0; column < width; column++ {
			index := frame.Indices[sourceOffset+column]
			if index != 0 {
				s.Pixels[destinationOffset+column] = index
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

// clipIndexedBlit computes a source/destination intersection without negating
// arbitrary coordinates or subtracting them from dimensions. This keeps MinInt
// and MaxInt positions safe on both 32-bit and 64-bit Android targets.
func clipIndexedBlit(sourceWidth, sourceHeight, destinationWidth, destinationHeight, x, y int) (sourceX, sourceY, destinationX, destinationY, width, height int, visible bool) {
	if sourceWidth <= 0 || sourceHeight <= 0 || destinationWidth <= 0 || destinationHeight <= 0 ||
		x >= destinationWidth || y >= destinationHeight ||
		x <= -sourceWidth || y <= -sourceHeight {
		return 0, 0, 0, 0, 0, 0, false
	}
	if x < 0 {
		sourceX = -x
	} else {
		destinationX = x
	}
	if y < 0 {
		sourceY = -y
	} else {
		destinationY = y
	}
	width = minInt(sourceWidth-sourceX, destinationWidth-destinationX)
	height = minInt(sourceHeight-sourceY, destinationHeight-destinationY)
	return sourceX, sourceY, destinationX, destinationY, width, height, width > 0 && height > 0
}

func minInt(a, b int) int {
	if a < b {
		return a
	}
	return b
}
