package loginui

import (
	"image"
	"image/color"
	"testing"
)

func opaqueFrame() *image.RGBA {
	img := image.NewRGBA(image.Rect(0, 0, 4, 4))
	img.SetRGBA(1, 1, color.RGBA{R: 255, A: 255})
	return img
}

func TestHitUsesDecodedFrameAlphaAndOrigin(t *testing.T) {
	frame := opaqueFrame()
	target := HitTarget{Name: "login", Frame: frame, Origin: image.Pt(20, 30)}
	if !target.Hit(image.Pt(21, 31)) {
		t.Fatal("opaque source pixel was not hit")
	}
	if target.Hit(image.Pt(20, 30)) {
		t.Fatal("transparent source pixel was treated as a hit")
	}
	if target.Hit(image.Pt(24, 31)) {
		t.Fatal("point outside decoded frame was treated as a hit")
	}
}

func TestHitTopmostUsesReversePaintOrder(t *testing.T) {
	back := HitTarget{Name: "back", Frame: opaqueFrame(), Origin: image.Pt(5, 7)}
	front := HitTarget{Name: "front", Frame: opaqueFrame(), Origin: image.Pt(5, 7)}
	if got := HitTopmost([]HitTarget{back, front}, image.Pt(6, 8)); got != "front" {
		t.Fatalf("HitTopmost() = %q, want front", got)
	}
	if got := HitTopmost([]HitTarget{back, front}, image.Pt(5, 7)); got != "" {
		t.Fatalf("transparent overlap HitTopmost() = %q, want empty", got)
	}
}

func TestPointerCaptureRequiresReleaseOnSameOpaqueControl(t *testing.T) {
	targets := []HitTarget{
		{Name: "first", Frame: opaqueFrame(), Origin: image.Pt(0, 0)},
		{Name: "second", Frame: opaqueFrame(), Origin: image.Pt(10, 0)},
	}
	var capture PointerCapture
	if got := capture.Begin(targets, image.Pt(1, 1)); got != "first" {
		t.Fatalf("Begin() = %q, want first", got)
	}
	if got := capture.End(targets, image.Pt(11, 1)); got != "" {
		t.Fatalf("release on another control = %q, want empty", got)
	}
	if got := capture.Begin(targets, image.Pt(1, 1)); got != "first" {
		t.Fatalf("second Begin() = %q, want first", got)
	}
	if got := capture.End(targets, image.Pt(1, 1)); got != "first" {
		t.Fatalf("release on same control = %q, want first", got)
	}
	if got := capture.End(targets, image.Pt(2, 2)); got != "" {
		t.Fatalf("capture was not cleared, got %q", got)
	}
}

func TestPointerCaptureCancel(t *testing.T) {
	target := []HitTarget{{Name: "button", Frame: opaqueFrame()}}
	var capture PointerCapture
	capture.Begin(target, image.Pt(1, 1))
	capture.Cancel()
	if got := capture.End(target, image.Pt(1, 1)); got != "" {
		t.Fatalf("End after Cancel() = %q, want empty", got)
	}
}
