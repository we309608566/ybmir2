package client

import "github.com/hajimehoshi/ebiten/v2"

// DrawBlendEx blendmode 1 uses Color256Anti. The exact nearest-palette lookup
// is applied through the indexed world-scene mirror when palettes match. This
// Ebitengine blend is the continuous-RGB fallback when an indexed mirror cannot
// represent a layer; it preserves palette index 0 transparency.
var delphiAntiBlend = ebiten.Blend{
	BlendFactorSourceRGB:        ebiten.BlendFactorOne,
	BlendFactorSourceAlpha:      ebiten.BlendFactorOne,
	BlendFactorDestinationRGB:   ebiten.BlendFactorOneMinusSourceColor,
	BlendFactorDestinationAlpha: ebiten.BlendFactorOneMinusSourceAlpha,
	BlendOperationRGB:           ebiten.BlendOperationAdd,
	BlendOperationAlpha:         ebiten.BlendOperationAdd,
}
