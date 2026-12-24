package client

import "github.com/hajimehoshi/ebiten/v2"

// DrawBlendEx blendmode 1 uses Color256Anti. Before its final nearest-palette
// lookup, the source RGB equation is src + (255-src)*dst/255. This Ebitengine
// blend reproduces that continuous-RGB equation and preserves palette index 0
// transparency; the original nearest-palette quantization is still pending.
var delphiAntiBlend = ebiten.Blend{
	BlendFactorSourceRGB:        ebiten.BlendFactorOne,
	BlendFactorSourceAlpha:      ebiten.BlendFactorOne,
	BlendFactorDestinationRGB:   ebiten.BlendFactorOneMinusSourceColor,
	BlendFactorDestinationAlpha: ebiten.BlendFactorOneMinusSourceAlpha,
	BlendOperationRGB:           ebiten.BlendOperationAdd,
	BlendOperationAlpha:         ebiten.BlendOperationAdd,
}
