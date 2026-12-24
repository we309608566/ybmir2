package viewport

import (
	"math"
	"testing"
)

func closeTo(a, b float64) bool { return math.Abs(a-b) < 1e-9 }

func TestFitLandscapeViewPreservesAspectAndCenters(t *testing.T) {
	got := Fit(800, 445, 2400, 1080)
	if !closeTo(got.Scale, 1080.0/445.0) {
		t.Fatalf("scale = %v", got.Scale)
	}
	if !closeTo(got.OffsetX, (2400-800*got.Scale)/2) || got.OffsetY != 0 {
		t.Fatalf("offset = (%v,%v)", got.OffsetX, got.OffsetY)
	}
	rect := got.ContentRect()
	if !closeTo(rect.Width/rect.Height, 800.0/445.0) {
		t.Fatalf("aspect ratio changed: %+v", rect)
	}
}

func TestViewToLogicalRejectsLetterboxAndRoundTrips(t *testing.T) {
	got := Fit(800, 445, 1200, 800)
	if _, ok := got.ViewToLogical(Point{X: 600, Y: 10}); ok {
		t.Fatal("letterbox point must not hit the logical canvas")
	}
	want := Point{X: 321.5, Y: 200.25}
	view, ok := got.LogicalToView(want)
	if !ok {
		t.Fatal("logical point unexpectedly rejected")
	}
	actual, ok := got.ViewToLogical(view)
	if !ok || !closeTo(actual.X, want.X) || !closeTo(actual.Y, want.Y) {
		t.Fatalf("round trip = %+v, ok=%v; want %+v", actual, ok, want)
	}
}

func TestFitRejectsInvalidDimensions(t *testing.T) {
	for _, dims := range [][4]float64{
		{0, 445, 1200, 800},
		{800, -1, 1200, 800},
		{800, 445, math.Inf(1), 800},
	} {
		if Fit(dims[0], dims[1], dims[2], dims[3]).Valid() {
			t.Fatalf("expected invalid transform for %v", dims)
		}
	}
}
