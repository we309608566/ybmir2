package mapformat

import (
	"bytes"
	"encoding/binary"
	"os"
	"path/filepath"
	"testing"
)

func writeTestMap(t *testing.T, width, height int, cells []Cell, trailer []byte) string {
	t.Helper()
	var data bytes.Buffer
	header := Header{Width: uint16(width), Height: uint16(height)}
	if err := binary.Write(&data, binary.LittleEndian, header); err != nil {
		t.Fatal(err)
	}
	// Delphi LoadMapArr stores the map column-major: x * height + y.
	for x := 0; x < width; x++ {
		for y := 0; y < height; y++ {
			cell := cells[y*width+x]
			if err := binary.Write(&data, binary.LittleEndian, cell); err != nil {
				t.Fatal(err)
			}
		}
	}
	if _, err := data.Write(trailer); err != nil {
		t.Fatal(err)
	}
	path := filepath.Join(t.TempDir(), "test.map")
	if err := os.WriteFile(path, data.Bytes(), 0o600); err != nil {
		t.Fatal(err)
	}
	return path
}

func TestParseUsesDelphiColumnMajorTMapInfo(t *testing.T) {
	cells := []Cell{
		{BkImg: 1}, {BkImg: 2},
		{BkImg: 3}, {BkImg: 4},
	}
	path := writeTestMap(t, 2, 2, cells, nil)
	got, err := Parse(path)
	if err != nil {
		t.Fatal(err)
	}
	if got.Width != 2 || got.Height != 2 {
		t.Fatalf("dimensions = %dx%d, want 2x2", got.Width, got.Height)
	}
	for y := 0; y < 2; y++ {
		for x := 0; x < 2; x++ {
			want := uint16(y*2 + x + 1)
			if got.At(x, y).BkImg != want {
				t.Errorf("cell (%d,%d) BkImg = %d, want %d", x, y, got.At(x, y).BkImg, want)
			}
		}
	}
}

func TestParseKeepsDelphiTwelveByteStrideWithTrailingPayload(t *testing.T) {
	cells := []Cell{{BkImg: 1}, {BkImg: 2}, {BkImg: 3}, {BkImg: 4}}
	path := writeTestMap(t, 2, 2, cells, bytes.Repeat([]byte{0xEE}, 24))
	got, err := Parse(path)
	if err != nil {
		t.Fatal(err)
	}
	if got.At(1, 1).BkImg != 4 {
		t.Fatalf("last cell BkImg = %d, want 4", got.At(1, 1).BkImg)
	}
}

func TestCanMoveMatchesDelphiTerrainAndDoorFlags(t *testing.T) {
	cells := []Cell{
		{},                                      // walkable
		{BkImg: 0x8000},                         // blocked by background bit 15
		{FrImg: 0x8000},                         // blocked by foreground bit 15
		{DoorIndex: 0x81, DoorOffset: 0x00},      // closed door
		{DoorIndex: 0x81, DoorOffset: 0x80},      // open door
	}
	path := writeTestMap(t, len(cells), 1, cells, nil)
	got, err := Parse(path)
	if err != nil {
		t.Fatal(err)
	}
	want := []bool{true, false, false, false, true}
	for x, expected := range want {
		if actual := got.CanMove(x, 0); actual != expected {
			t.Errorf("CanMove(%d,0) = %v, want %v", x, actual, expected)
		}
	}
	if got.CanMove(-1, 0) || got.CanMove(len(cells), 0) {
		t.Fatal("out-of-bounds map cells must not be walkable")
	}
}

func TestParseRejectsTruncatedDelphiCellArray(t *testing.T) {
	var data bytes.Buffer
	header := Header{Width: 2, Height: 2}
	if err := binary.Write(&data, binary.LittleEndian, header); err != nil {
		t.Fatal(err)
	}
	data.Write(make([]byte, 3*cellSize))
	path := filepath.Join(t.TempDir(), "truncated.map")
	if err := os.WriteFile(path, data.Bytes(), 0o600); err != nil {
		t.Fatal(err)
	}
	if _, err := Parse(path); err == nil {
		t.Fatal("expected truncated map error")
	}
}

func TestParseRejectsDimensionsThatCannotFitPayload(t *testing.T) {
	var data bytes.Buffer
	header := Header{Width: 0xFFFF, Height: 0xFFFF}
	if err := binary.Write(&data, binary.LittleEndian, header); err != nil {
		t.Fatal(err)
	}
	path := filepath.Join(t.TempDir(), "oversized.map")
	if err := os.WriteFile(path, data.Bytes(), 0o600); err != nil {
		t.Fatal(err)
	}
	if _, err := Parse(path); err == nil {
		t.Fatal("expected invalid dimensions or truncated payload error")
	}
}
