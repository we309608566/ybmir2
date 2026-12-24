// Package viewport provides deterministic letterbox scaling and inverse
// coordinate mapping between the original logical game surface and Android
// view pixels. It contains no platform APIs.
package viewport

import "math"

type Point struct {
	X float64
	Y float64
}

type Rect struct {
	X float64
	Y float64
	Width float64
	Height float64
}

type Transform struct {
	LogicalWidth float64
	LogicalHeight float64
	ViewWidth float64
	ViewHeight float64
	Scale float64
	OffsetX float64
	OffsetY float64
}

// Fit centers the logical surface in the view while preserving aspect ratio.
// Invalid or non-positive dimensions produce a zero transform.
func Fit(logicalWidth, logicalHeight, viewWidth, viewHeight float64) Transform {
	t := Transform{
		LogicalWidth: logicalWidth,
		LogicalHeight: logicalHeight,
		ViewWidth: viewWidth,
		ViewHeight: viewHeight,
	}
	if !positiveFinite(logicalWidth) || !positiveFinite(logicalHeight) ||
		!positiveFinite(viewWidth) || !positiveFinite(viewHeight) {
		return t
	}
	sx, sy := viewWidth/logicalWidth, viewHeight/logicalHeight
	t.Scale = math.Min(sx, sy)
	t.OffsetX = (viewWidth - logicalWidth*t.Scale) / 2
	t.OffsetY = (viewHeight - logicalHeight*t.Scale) / 2
	return t
}

func (t Transform) Valid() bool {
	return positiveFinite(t.Scale) && positiveFinite(t.LogicalWidth) &&
		positiveFinite(t.LogicalHeight) && positiveFinite(t.ViewWidth) &&
		positiveFinite(t.ViewHeight)
}

// ViewToLogical converts Android view pixels to logical game coordinates.
// The second return value is false for letterbox bars and outside points.
func (t Transform) ViewToLogical(p Point) (Point, bool) {
	if !t.Valid() || math.IsNaN(p.X) || math.IsNaN(p.Y) ||
		math.IsInf(p.X, 0) || math.IsInf(p.Y, 0) {
		return Point{}, false
	}
	x := (p.X - t.OffsetX) / t.Scale
	y := (p.Y - t.OffsetY) / t.Scale
	if x < 0 || y < 0 || x >= t.LogicalWidth || y >= t.LogicalHeight {
		return Point{}, false
	}
	return Point{X: x, Y: y}, true
}

func (t Transform) LogicalToView(p Point) (Point, bool) {
	if !t.Valid() || math.IsNaN(p.X) || math.IsNaN(p.Y) ||
		math.IsInf(p.X, 0) || math.IsInf(p.Y, 0) ||
		p.X < 0 || p.Y < 0 || p.X >= t.LogicalWidth || p.Y >= t.LogicalHeight {
		return Point{}, false
	}
	return Point{
		X: t.OffsetX + p.X*t.Scale,
		Y: t.OffsetY + p.Y*t.Scale,
	}, true
}

func (t Transform) ContentRect() Rect {
	if !t.Valid() {
		return Rect{}
	}
	return Rect{
		X: t.OffsetX,
		Y: t.OffsetY,
		Width: t.LogicalWidth*t.Scale,
		Height: t.LogicalHeight*t.Scale,
	}
}

func positiveFinite(v float64) bool {
	return v > 0 && !math.IsNaN(v) && !math.IsInf(v, 0)
}
