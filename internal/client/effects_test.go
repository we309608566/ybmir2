package client

import (
	"testing"

	"github.com/hajimehoshi/ebiten/v2"
)

func TestDelphiAntiBlendUsesSourceScreenEquation(t *testing.T) {
	if delphiAntiBlend.BlendFactorSourceRGB != ebiten.BlendFactorOne {
		t.Fatalf("source RGB factor = %v", delphiAntiBlend.BlendFactorSourceRGB)
	}
	if delphiAntiBlend.BlendFactorDestinationRGB != ebiten.BlendFactorOneMinusSourceColor {
		t.Fatalf("destination RGB factor = %v", delphiAntiBlend.BlendFactorDestinationRGB)
	}
	if delphiAntiBlend.BlendFactorSourceAlpha != ebiten.BlendFactorOne ||
		delphiAntiBlend.BlendFactorDestinationAlpha != ebiten.BlendFactorOneMinusSourceAlpha {
		t.Fatalf("alpha factors do not preserve transparent source pixels: %+v", delphiAntiBlend)
	}
	if delphiAntiBlend.BlendOperationRGB != ebiten.BlendOperationAdd ||
		delphiAntiBlend.BlendOperationAlpha != ebiten.BlendOperationAdd {
		t.Fatalf("blend operations must add source and destination terms: %+v", delphiAntiBlend)
	}
}
