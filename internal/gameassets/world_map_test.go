package gameassets

import (
	"encoding/binary"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/guozi9999/marfago/clientmap"
)

func writeTestWorldMap(t *testing.T, path string, width, height uint16, cells []byte) {
	t.Helper()
	f, err := os.Create(path)
	if err != nil { t.Fatal(err) }
	defer f.Close()
	type header struct {
		Width uint16
		Height uint16
		TitleLen uint8
		Title [16]byte
		UpdateDate float64
		Reserved [23]byte
	}
	if err := binary.Write(f, binary.LittleEndian, header{Width: width, Height: height}); err != nil { t.Fatal(err) }
	if _, err := f.Write(cells); err != nil { t.Fatal(err) }
}

func TestLoadWorldMapUsesFixedCategories(t *testing.T) {
	root := t.TempDir()
	mapDir, dataDir := filepath.Join(root, "Map"), filepath.Join(root, "Data")
	if err := os.Mkdir(mapDir, 0o755); err != nil { t.Fatal(err) }
	if err := os.Mkdir(dataDir, 0o755); err != nil { t.Fatal(err) }
	cell := make([]byte, 12)
	binary.LittleEndian.PutUint16(cell[:2], 1)
	writeTestWorldMap(t, filepath.Join(mapDir, "Test.map"), 1, 1, cell)

	world, err := LoadWorldMap(root, "test")
	if err != nil { t.Fatal(err) }
	defer world.Close()
	if !strings.EqualFold(world.Name, "test") || world.Data.Width != 1 || world.Data.Height != 1 { t.Fatalf("unexpected map metadata: %+v", world) }
	if !world.CanMove(0, 0) { t.Fatal("empty map cell should be walkable") }

	// SM_NEWMAP may carry either the map stem or the complete filename.
	for _, name := range []string{"Test.map", "Test.MAP"} {
		loaded, err := LoadWorldMap(root, name)
		if err != nil { t.Fatalf("LoadWorldMap(%q): %v", name, err) }
		if loaded.Name != "Test" { t.Fatalf("LoadWorldMap(%q) name = %q, want Test", name, loaded.Name) }
		loaded.Close()
	}
	if world.CanMove(-1, 0) { t.Fatal("out-of-range cell must not be walkable") }
}

func TestLoadWorldMapRejectsTraversalAndMissingDirectories(t *testing.T) {
	root := t.TempDir()
	if _, err := LoadWorldMap(root, "../outside"); err == nil { t.Fatal("expected path traversal rejection") }
	if _, err := LoadWorldMap(root, "Test"); err == nil { t.Fatal("expected missing map directory error") }
}

func TestFrameForCellDoesNotLoadEmptyLayer(t *testing.T) {
	root := t.TempDir()
	for _, name := range []string{"map", "data"} {
		if err := os.Mkdir(filepath.Join(root, name), 0o755); err != nil { t.Fatal(err) }
	}
	writeTestWorldMap(t, filepath.Join(root, "map", "Test.map"), 1, 1, make([]byte, 12))
	world, err := LoadWorldMap(root, "Test")
	if err != nil { t.Fatal(err) }
	defer world.Close()
	if _, _, err := world.FrameForCell(1, 0, WorldLayerBack); err == nil { t.Fatal("expected bounds error") }
	if _, _, err := world.FrameForCell(0, 0, WorldLayerBack); err != nil { t.Fatalf("empty layer should not load WIL: %v", err) }
}

func TestFrontImageIndexAppliesOnlyOpenedDoorOffset(t *testing.T) {
	cases := []struct {
		name string
		info clientmap.CellInfo
		want int
	}{
		{"ordinary object", clientmap.CellInfo{FrontImage: 12, FrontDoorIndex: 0, FrontDoorOffset: 7}, 12},
		{"closed door", clientmap.CellInfo{FrontImage: 12, FrontDoorIndex: 0x81, FrontDoorOffset: 7}, 12},
		{"opened door", clientmap.CellInfo{FrontImage: 12, FrontDoorIndex: 0x81, FrontDoorOffset: 0x85}, 17},
		{"empty front", clientmap.CellInfo{FrontImage: -1, FrontDoorIndex: 0x81, FrontDoorOffset: 0x85}, -1},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := frontImageIndex(&tc.info); got != tc.want {
				t.Fatalf("frontImageIndex() = %d, want %d", got, tc.want)
			}
		})
	}
}

func TestWorldMapCanMoveHonorsTerrainAndDoorFlags(t *testing.T) {
	root := t.TempDir()
	mapDir, dataDir := filepath.Join(root, "map"), filepath.Join(root, "data")
	if err := os.Mkdir(mapDir, 0o755); err != nil { t.Fatal(err) }
	if err := os.Mkdir(dataDir, 0o755); err != nil { t.Fatal(err) }

	// Each raw map cell is 12 bytes: BkImg, MidImg, FrImg, DoorIndex,
	// DoorOffset, animation metadata. The collision flag is bit 15 of
	// BkImg/FrImg; a door uses bit 7 in DoorIndex and DoorOffset.
	cells := make([]byte, 12*5)
	// Cell 1: blocked by BkImg bit 15.
	binary.LittleEndian.PutUint16(cells[12:14], 0x8000)
	// Cell 2: blocked by FrImg bit 15.
	binary.LittleEndian.PutUint16(cells[24+4:24+6], 0x8000)
	// Cell 3: closed door group 1.
	cells[36+6] = 0x81
	// Cell 4: same door group, open.
	cells[48+6] = 0x81
	cells[48+7] = 0x80
	writeTestWorldMap(t, filepath.Join(mapDir, "Collision.map"), 5, 1, cells)

	world, err := LoadWorldMap(root, "Collision")
	if err != nil { t.Fatal(err) }
	defer world.Close()

	for _, tc := range []struct {
		x int
		want bool
	}{
		{0, true},
		{1, false},
		{2, false},
		{3, false},
		{4, true},
	} {
		if got := world.CanMove(tc.x, 0); got != tc.want {
			t.Errorf("CanMove(%d,0) = %v, want %v", tc.x, got, tc.want)
		}
	}
	if world.CanMove(-1, 0) || world.CanMove(5, 0) {
		t.Error("out-of-range cells must not be walkable")
	}
}

func TestLoadWorldMapResolvesMarfaGoTerrainAlias(t *testing.T) {
	root := t.TempDir()
	mapDir, dataDir := filepath.Join(root, "map"), filepath.Join(root, "data")
	if err := os.Mkdir(mapDir, 0o755); err != nil { t.Fatal(err) }
	if err := os.Mkdir(dataDir, 0o755); err != nil { t.Fatal(err) }
	writeTestWorldMap(t, filepath.Join(mapDir, "D011.map"), 1, 1, make([]byte, 12))

	world, err := LoadWorldMap(root, "d00x_bq1")
	if err != nil { t.Fatal(err) }
	defer world.Close()
	if world.Name != "d00x_bq1" {
		t.Fatalf("world identity = %q, want server map id d00x_bq1", world.Name)
	}
	if world.Data.Width != 1 || world.Data.Height != 1 {
		t.Fatalf("unexpected terrain dimensions: %dx%d", world.Data.Width, world.Data.Height)
	}
}
