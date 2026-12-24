package wil

import (
	"encoding/binary"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestLoadWILIWhenStandardWILWIXStructureValidates(t *testing.T) {
	dir := t.TempDir()
	wilPath := filepath.Join(dir, "Hum.wil")
	wixPath := filepath.Join(dir, "Hum.WIX") // Android must resolve mixed-case companion extensions.

	const paletteOffset = 57
	const frameOffset = paletteOffset + 256*4
	wilData := make([]byte, frameOffset+8+4+1)
	copy(wilData[:5], []byte("WILI\x00"))
	binary.LittleEndian.PutUint32(wilData[41:45], 1)   // image count
	binary.LittleEndian.PutUint32(wilData[45:49], 256) // palette colour count
	binary.LittleEndian.PutUint32(wilData[49:53], 256) // palette size
	binary.LittleEndian.PutUint32(wilData[53:57], 1)   // version flag: 16-bit header variant
	// Palette entries are B,G,R,reserved; index zero remains transparent.
	wilData[paletteOffset+4] = 50
	wilData[paletteOffset+5] = 100
	wilData[paletteOffset+6] = 200
	binary.LittleEndian.PutUint16(wilData[frameOffset:frameOffset+2], 1)
	binary.LittleEndian.PutUint16(wilData[frameOffset+2:frameOffset+4], 1)
	binary.LittleEndian.PutUint16(wilData[frameOffset+4:frameOffset+6], 3)
	binary.LittleEndian.PutUint16(wilData[frameOffset+6:frameOffset+8], 4)
	// btVersion=0 carries four extra bytes before the indexed pixels.
	wilData[frameOffset+12] = 1
	if err := os.WriteFile(wilPath, wilData, 0o600); err != nil { t.Fatal(err) }

	wixData := make([]byte, 5+36+4+4+4)
	copy(wixData[:5], []byte("WIXI\x00"))
	binary.LittleEndian.PutUint32(wixData[41:45], 1)
	binary.LittleEndian.PutUint32(wixData[45:49], 1)
	binary.LittleEndian.PutUint32(wixData[49:53], frameOffset)
	if err := os.WriteFile(wixPath, wixData, 0o600); err != nil { t.Fatal(err) }

	loaded, err := Load(wilPath)
	if err != nil { t.Fatalf("Load WILI candidate: %v", err) }
	defer loaded.Close()
	if loaded.Count != 1 { t.Fatalf("image count=%d, want 1", loaded.Count) }
	frame := loaded.GetImage(0)
	if frame == nil || frame.RGBA == nil { t.Fatal("WILI frame failed to decode") }
	if frame.Width != 1 || frame.Height != 1 || frame.HotX != 3 || frame.HotY != 4 {
		t.Fatalf("frame metadata = %dx%d hot=(%d,%d)", frame.Width, frame.Height, frame.HotX, frame.HotY)
	}
	got := frame.RGBA.RGBAAt(0, 0)
	if got.R != 200 || got.G != 100 || got.B != 50 || got.A != 255 {
		t.Fatalf("decoded pixel = %+v, want RGBA(200,100,50,255)", got)
	}
}

func TestLoadRejectsMalformedWILIHeaderWithStructuralError(t *testing.T) {
	path := filepath.Join(t.TempDir(), "Hum.wil")
	if err := os.WriteFile(path, []byte("WILI\x00\x00\x00\x00"), 0o600); err != nil { t.Fatal(err) }
	loaded, err := Load(path)
	if loaded != nil { loaded.Close(); t.Fatal("malformed WILI unexpectedly loaded") }
	if err == nil || strings.Contains(err.Error(), "unsupported WIL variant") {
		t.Fatalf("expected normal structural validation error, got %v", err)
	}
	if !strings.Contains(err.Error(), "invalid image count") {
		t.Fatalf("error = %v, want invalid image count from standard-header validation", err)
	}
}

func TestLoadDoesNotClassifyLegacyILIBAsWILI(t *testing.T) {
	path := filepath.Join(t.TempDir(), "legacy.wil")
	if err := os.WriteFile(path, []byte("#ILIB"), 0o600); err != nil { t.Fatal(err) }
	_, err := Load(path)
	if err == nil { t.Fatal("truncated legacy ILIB fixture unexpectedly loaded") }
	if strings.Contains(err.Error(), "WILI") { t.Fatalf("legacy ILIB was misclassified: %v", err) }
}
