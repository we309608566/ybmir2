// Package loginui contains source-verified Delphi scene layout and hit testing.
package loginui

import (
	"image"
)

// HitTarget describes one visible Delphi control. Origin is the top-left
// coordinate used by TDControl.DirectPaint; WIL HotX/HotY are deliberately
// not added here. The decoded frame itself supplies the pixel-alpha mask.
type HitTarget struct {
	Name   string
	Frame  image.Image
	Origin image.Point
}

// Hit reports whether p falls on a non-transparent pixel of the decoded WIL
// frame. Bounds and alpha both come from the frame; no guessed rectangle is
// introduced. A nil/empty frame is never interactive.
func (t HitTarget) Hit(p image.Point) bool {
	if t.Name == "" || t.Frame == nil {
		return false
	}
	bounds := t.Frame.Bounds()
	x := p.X - t.Origin.X + bounds.Min.X
	y := p.Y - t.Origin.Y + bounds.Min.Y
	if x < bounds.Min.X || x >= bounds.Max.X || y < bounds.Min.Y || y >= bounds.Max.Y {
		return false
	}
	_, _, _, alpha := t.Frame.At(x, y).RGBA()
	return alpha != 0
}

// HitTopmost returns the last (front-most) target whose actual frame pixel is
// opaque at p. Callers should provide targets in Delphi paint order.
func HitTopmost(targets []HitTarget, p image.Point) string {
	for i := len(targets) - 1; i >= 0; i-- {
		if targets[i].Hit(p) {
			return targets[i].Name
		}
	}
	return ""
}

// PointerCapture mirrors TButton's press/release rule: capture the control
// under pointer-down, then activate only if pointer-up is still over that
// same control. The caller supplies current targets in paint order on release.
type PointerCapture struct {
	name string
}

// Begin captures the front-most opaque target under p.
func (c *PointerCapture) Begin(targets []HitTarget, p image.Point) string {
	c.name = HitTopmost(targets, p)
	return c.name
}

// End returns the captured control only when pointer-up remains on it, then
// always clears the capture. A drag-off or release over another control does
// not activate either control.
func (c *PointerCapture) End(targets []HitTarget, p image.Point) string {
	name := c.name
	c.name = ""
	if name == "" {
		return ""
	}
	for i := len(targets) - 1; i >= 0; i-- {
		if targets[i].Name == name && targets[i].Hit(p) {
			return name
		}
	}
	return ""
}

// Cancel discards an in-progress pointer capture.
func (c *PointerCapture) Cancel() { c.name = "" }
