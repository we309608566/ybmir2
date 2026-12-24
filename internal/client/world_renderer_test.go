package client

import (
	"testing"
	"time"

	"github.com/hajimehoshi/ebiten/v2"

	"github.com/we309608566/ybmir2/internal/gameassets"
)

func TestDelphiFrontAntiBlendMatchesCliUtilBlendModeOne(t *testing.T) {
	if delphiFrontAntiBlend.BlendFactorSourceRGB != ebiten.BlendFactorOne ||
		delphiFrontAntiBlend.BlendFactorDestinationRGB != ebiten.BlendFactorOneMinusSourceColor ||
		delphiFrontAntiBlend.BlendOperationRGB != ebiten.BlendOperationAdd {
		t.Fatalf("unexpected RGB blend factors: %+v", delphiFrontAntiBlend)
	}
	if delphiFrontAntiBlend.BlendFactorSourceAlpha != ebiten.BlendFactorOne ||
		delphiFrontAntiBlend.BlendFactorDestinationAlpha != ebiten.BlendFactorZero ||
		delphiFrontAntiBlend.BlendOperationAlpha != ebiten.BlendOperationAdd {
		t.Fatalf("unexpected alpha blend factors: %+v", delphiFrontAntiBlend)
	}
}

func TestWorldTileOriginMatchesDelphiMapSurfaceCrop(t *testing.T) {
	view := WorldMapView{ClientLeft: 100, ClientTop: 200, ShiftX: 5, ShiftY: -3}
	cases := []struct {
		name string
		x, y int
		layer gameassets.WorldLayer
		wantX, wantY int
	}{
		{"ground origin", 100, 200, gameassets.WorldLayerBack, -71, -93},
		{"middle origin", 100, 200, gameassets.WorldLayerMiddle, -71, -61},
		{"ground offset cell", 102, 203, gameassets.WorldLayerBack, 25, 3},
		{"middle offset cell", 102, 203, gameassets.WorldLayerMiddle, 25, 35},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			x, y := worldTileOrigin(tc.x, tc.y, tc.layer, view)
			if x != tc.wantX || y != tc.wantY {
				t.Fatalf("origin=(%d,%d), want (%d,%d)", x, y, tc.wantX, tc.wantY)
			}
		})
	}
}

func TestWorldMapRendererRejectsInvalidView(t *testing.T) {
	r := NewWorldMapRenderer()
	defer r.Close()
	if err := r.DrawBaseLayers(nil, nil, WorldMapView{}); err == nil {
		t.Fatal("expected nil destination/map error")
	}
}

func TestWorldMapViewForPlayerMatchesDelphiSWH800ClientRect(t *testing.T) {
	got := WorldMapViewForPlayer(320, 240, -4, 7)
	want := WorldMapView{
		ClientLeft: 311, ClientTop: 231,
		ClientRight: 329, ClientBottom: 248,
		ShiftX: -4, ShiftY: 7,
	}
	if got != want {
		t.Fatalf("view = %+v, want %+v", got, want)
	}
}


func TestDelphiHumanActorScreenOrigin(t *testing.T) {
	view := WorldMapViewForPlayer(100, 200, 0, 0)
	x, y := DelphiHumanActorScreenOrigin(100, 200, view)
	if x != 366 || y != 192 {
		t.Fatalf("player screen origin = (%d,%d), want (366,192)", x, y)
	}
	x, y = DelphiHumanActorScreenOrigin(101, 202, view)
	if x != 414 || y != 256 {
		t.Fatalf("offset actor screen origin = (%d,%d), want (414,256)", x, y)
	}
}

func TestFrontObjectScanBoundsMatchDelphiDrawChrMap(t *testing.T) {
	view := WorldMapView{ClientLeft: 100, ClientTop: 200, ClientRight: 118, ClientBottom: 217}
	left, right, top, bottom := frontObjectScanBounds(view, 500, 600)
	if left != 98 || right != 120 || top != 199 || bottom != 252 {
		t.Fatalf("front scan bounds = (%d,%d)-(%d,%d), want (98,199)-(120,252)", left, right, top, bottom)
	}
	left, right, top, bottom = frontObjectScanBounds(view, 110, 220)
	if left != 98 || right != 109 || top != 199 || bottom != 219 {
		t.Fatalf("clamped front scan bounds = (%d,%d)-(%d,%d), want (98,199)-(109,219)", left, right, top, bottom)
	}
}

func TestWorldFrontObjectOriginMatchesDelphiDrawChrMap(t *testing.T) {
	view := WorldMapViewForPlayer(100, 200, 5, -3)
	x, y := worldFrontObjectOrigin(100, 200, 32, 0, 0, true, false, view)
	if x != 361 || y != 195 {
		t.Fatalf("tile-sized front origin = (%d,%d), want (361,195)", x, y)
	}
	x, y = worldFrontObjectOrigin(101, 201, 80, 2, 20, false, true, view)
	if x != 409 || y != 179 {
		t.Fatalf("alpha tall front origin = (%d,%d), want (409,179)", x, y)
	}
	x, y = worldFrontObjectOrigin(101, 201, 80, 50, 60, false, false, view)
	if x != 409 || y != 179 {
		t.Fatalf("normal tall front origin = (%d,%d), want (409,179)", x, y)
	}
}

func TestWorldViewportShiftDoesNotRequireFrameReload(t *testing.T) {
	prepared := WorldMapViewForPlayer(100, 200, 0, 0)
	moving := WorldMapViewForPlayer(100, 200, 17, -9)
	if !sameWorldMapViewport(prepared, moving) {
		t.Fatal("pixel movement shift should reuse the same prepared map cells")
	}
	if sameWorldMapViewport(prepared, WorldMapViewForPlayer(101, 200, 0, 0)) {
		t.Fatal("a changed player tile must request a new prepared map viewport")
	}
}

func TestDelphiHumanActorOriginIncludesMapScrollOffset(t *testing.T) {
	base := WorldMapViewForPlayer(100, 200, 0, 0)
	shifted := WorldMapViewForPlayer(100, 200, 17, -9)
	baseX, baseY := DelphiHumanActorScreenOrigin(100, 200, base)
	shiftX, shiftY := DelphiHumanActorScreenOrigin(100, 200, shifted)
	if shiftX != baseX-17 || shiftY != baseY+9 {
		t.Fatalf("shifted actor origin = (%d,%d), base=(%d,%d)", shiftX, shiftY, baseX, baseY)
	}
}

func TestFrontAnimationOffsetMatchesDelphi50msFormula(t *testing.T) {
	cases:=[]struct{count,frames,tick,want int}{
		{0,3,0,0},{1,3,0,1},{2,3,0,2},{3,3,0,0},
		{0,3,1,0},{1,3,1,0},{2,3,1,1},{3,3,1,1},{4,3,1,2},{5,3,1,2},{6,3,1,0},
		{99,0,0,0},
	}
	for _,tc:=range cases{
		if got:=frontAnimationOffset(tc.count,tc.frames,tc.tick);got!=tc.want{
			t.Fatalf("frontAnimationOffset(%d,%d,%d)=%d, want %d",tc.count,tc.frames,tc.tick,got,tc.want)
		}
	}
}

func TestAdvanceWorldAnimationClockMatchesDelphiSingleStep(t *testing.T) {
	base := time.Unix(100, 0)
	count, last := advanceWorldAnimationClock(0, time.Time{}, base)
	if count != 0 || !last.Equal(base) {
		t.Fatalf("initial clock=(%d,%v)", count, last)
	}
	// A delayed 120ms update still advances only once and resets the timer.
	count, last = advanceWorldAnimationClock(count, last, base.Add(120*time.Millisecond))
	if count != 1 || !last.Equal(base.Add(120*time.Millisecond)) {
		t.Fatalf("120ms clock=(%d,%v), want count 1 and last +120ms", count, last)
	}
	count, last = advanceWorldAnimationClock(count, last, base.Add(169*time.Millisecond))
	if count != 1 || !last.Equal(base.Add(120*time.Millisecond)) {
		t.Fatalf("169ms clock=(%d,%v), want unchanged", count, last)
	}
	count, last = advanceWorldAnimationClock(count, last, base.Add(170*time.Millisecond))
	if count != 2 || !last.Equal(base.Add(170*time.Millisecond)) {
		t.Fatalf("170ms clock=(%d,%v), want count 2 and last +170ms", count, last)
	}
}

func TestAdvanceWorldAnimationClockWrapsAtDelphiLimit(t *testing.T) {
	base:=time.Unix(200,0)
	count,last:=advanceWorldAnimationClock(100000,base,base.Add(50*time.Millisecond))
	if count!=0 || !last.Equal(base.Add(50*time.Millisecond)) {
		t.Fatalf("wrapped clock=(%d,%v), want 0 and +50ms",count,last)
	}
}
