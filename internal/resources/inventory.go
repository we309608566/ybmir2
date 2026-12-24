// Package resources audits the user's on-device resource tree without
// assuming a particular WIL/WIX variant or searching across categories.
package resources

import (
	"encoding/hex"
	"fmt"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
	"strings"
)

type FileRecord struct {
	RelativePath string
	Size         int64
	Extension    string
	HeaderHex    string
	HeaderASCII  string
}

type CategoryInventory struct {
	Directory string
	Files     []FileRecord
	TotalSize int64
}

type Inventory struct {
	Root       string
	Categories map[string]CategoryInventory
}

// Scan inventories each client resource category independently. The optional
// server/ extension directory is inventoried only when present; it is never
// required for client startup. Symlinks are not followed.
func Scan(root string) (Inventory, error) {
	if root == "" {
		root = DefaultRoot
	}
	root = filepath.Clean(root)
	if !filepath.IsAbs(root) {
		return Inventory{}, fmt.Errorf("resource root must be absolute: %q", root)
	}
	rootInfo, err := os.Lstat(root)
	if err != nil {
		return Inventory{}, fmt.Errorf("resource root: %w", err)
	}
	if rootInfo.Mode()&os.ModeSymlink != 0 {
		return Inventory{}, fmt.Errorf("resource root must not be a symlink: %q", root)
	}
	if !rootInfo.IsDir() {
		return Inventory{}, fmt.Errorf("resource root is not a directory: %q", root)
	}
	categories := append([]string(nil), requiredDirectories...)
	if _, err := resolveCategoryDir(root, ServerDir); err == nil {
		categories = append(categories, ServerDir)
	} else if !os.IsNotExist(err) {
		return Inventory{}, fmt.Errorf("resource directory %s: %w", ServerDir, err)
	}

	result := Inventory{Root: root, Categories: make(map[string]CategoryInventory, len(categories))}
	for _, category := range categories {
		dir, err := resolveCategoryDir(root, category)
		if err != nil {
			return Inventory{}, fmt.Errorf("resource directory %s: %w", category, err)
		}
		info, err := os.Lstat(dir)
		if err != nil {
			return Inventory{}, fmt.Errorf("resource directory %s: %w", category, err)
		}
		if info.Mode()&os.ModeSymlink != 0 {
			return Inventory{}, fmt.Errorf("resource directory %s must not be a symlink", category)
		}
		if !info.IsDir() {
			return Inventory{}, fmt.Errorf("resource directory %s is not a directory", category)
		}
		item := CategoryInventory{Directory: dir, Files: make([]FileRecord, 0)}
		err = filepath.WalkDir(dir, func(path string, entry fs.DirEntry, walkErr error) error {
			if walkErr != nil {
				return walkErr
			}
			if entry.Type()&fs.ModeSymlink != 0 {
				if entry.IsDir() {
					return filepath.SkipDir
				}
				return nil
			}
			if entry.IsDir() {
				return nil
			}
			info, err := entry.Info()
			if err != nil {
				return err
			}
			rel, err := filepath.Rel(dir, path)
			if err != nil {
				return err
			}
			record := FileRecord{
				RelativePath: filepath.ToSlash(rel),
				Size: info.Size(),
				Extension: strings.ToLower(filepath.Ext(entry.Name())),
			}
			if record.Extension == ".wil" || record.Extension == ".wix" {
				f, err := os.Open(path)
				if err != nil {
					return err
				}
				header := make([]byte, 4)
				n, readErr := io.ReadFull(f, header)
				closeErr := f.Close()
				if readErr != nil && readErr != io.ErrUnexpectedEOF && readErr != io.EOF {
					return readErr
				}
				if closeErr != nil {
					return closeErr
				}
				header = header[:n]
				record.HeaderHex = hex.EncodeToString(header)
				for _, b := range header {
					if b >= 32 && b <= 126 {
						record.HeaderASCII += string(b)
					} else {
						record.HeaderASCII += "."
					}
				}
			}
			item.Files = append(item.Files, record)
			item.TotalSize += info.Size()
			return nil
		})
		if err != nil {
			return Inventory{}, fmt.Errorf("scan resource directory %s: %w", category, err)
		}
		sort.Slice(item.Files, func(i, j int) bool {
			return item.Files[i].RelativePath < item.Files[j].RelativePath
		})
		result.Categories[category] = item
	}
	return result, nil
}
