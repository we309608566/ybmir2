// Package gameassets inspects the user's original Mir2 resource directory.
// It deliberately searches only the Data category for login UI libraries.
package gameassets

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"

	"github.com/guozi9999/marfago/wil"
)

type LibraryStatus struct {
	Name       string `json:"name"`
	WIL        string `json:"wil,omitempty"`
	WIX        string `json:"wix,omitempty"`
	WILBytes   int64  `json:"wilBytes,omitempty"`
	WIXBytes   int64  `json:"wixBytes,omitempty"`
	Signature  string `json:"signature,omitempty"`
	ImageCount int    `json:"imageCount,omitempty"`
	Status     string `json:"status"`
	Error      string `json:"error,omitempty"`
}

type Inventory struct {
	Root      string          `json:"root"`
	DataDir   string          `json:"dataDir,omitempty"`
	Libraries []LibraryStatus `json:"libraries"`
}

// Inspect checks the three active Delphi login libraries. The only permitted
// search location is root/Data (case-insensitive directory alias); it never
// searches Map, Wav, server, APK assets, or arbitrary descendants.
func Inspect(root string) Inventory {
	out := Inventory{Root: root, Libraries: make([]LibraryStatus, 0, 3)}
	dataDir := findDataDir(root)
	if dataDir == "" {
		for _, name := range []string{"Prguse", "Prguse2", "ChrSel"} {
			out.Libraries = append(out.Libraries, LibraryStatus{Name: name, Status: "missing-data-directory"})
		}
		return out
	}
	out.DataDir = dataDir
	for _, name := range []string{"Prguse", "Prguse2", "ChrSel"} {
		out.Libraries = append(out.Libraries, inspectLibrary(dataDir, name))
	}
	return out
}

func InspectJSON(root string) string {
	data, err := json.Marshal(Inspect(root))
	if err != nil {
		return fmt.Sprintf("{\"error\":%q}", err.Error())
	}
	return string(data)
}

func findDataDir(root string) string {
	entries, err := os.ReadDir(root)
	if err != nil { return "" }
	for _, entry := range entries {
		if entry.IsDir() && strings.EqualFold(entry.Name(), "Data") {
			return filepath.Join(root, entry.Name())
		}
	}
	return ""
}

func findFile(dir, base, ext string) string {
	entries, err := os.ReadDir(dir)
	if err != nil { return "" }
	for _, entry := range entries {
		if entry.IsDir() { continue }
		if strings.EqualFold(entry.Name(), base+ext) {
			return filepath.Join(dir, entry.Name())
		}
	}
	return ""
}

func inspectLibrary(dir, base string) LibraryStatus {
	result := LibraryStatus{Name: base, Status: "missing-wil"}
	wilPath := findFile(dir, base, ".wil")
	wixPath := findFile(dir, base, ".wix")
	if wilPath == "" { return result }
	result.WIL = filepath.Base(wilPath)
	if info, err := os.Stat(wilPath); err == nil { result.WILBytes = info.Size() }
	if wixPath != "" {
		result.WIX = filepath.Base(wixPath)
		if info, err := os.Stat(wixPath); err == nil { result.WIXBytes = info.Size() }
	}
	if result.WIX == "" {
		result.Status = "missing-wix"
		return result
	}
	f, err := os.Open(wilPath)
	if err != nil {
		result.Status, result.Error = "wil-open-failed", err.Error()
		return result
	}
	var magic [5]byte
	_, readErr := f.Read(magic[:])
	_ = f.Close()
	if readErr != nil {
		result.Status, result.Error = "wil-header-read-failed", readErr.Error()
		return result
	}
	switch {
	case string(magic[:4]) == "WILI":
		result.Signature = "WILI"
	case string(magic[:]) == "#ILIB":
		result.Signature = "#ILIB"
	default:
		result.Signature = "legacy"
	}
	decoded, err := wil.Load(wilPath)
	if err != nil {
		result.Status, result.Error = "unsupported-or-invalid", err.Error()
		return result
	}
	result.ImageCount = decoded.Count
	decoded.Close()
	result.Status = "decoder-accepted"
	return result
}
