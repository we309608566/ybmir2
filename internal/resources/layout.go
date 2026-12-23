// Package resources defines the on-device resource layout used by ybmir2.
// Resource categories are intentionally isolated: callers must not search
// another category when a file is missing from its designated directory.
package resources

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

const (
	DefaultRoot = "/storage/emulated/0/mir2"
	DataDir     = "data"
	MapDir      = "map"
	WavDir      = "wav"
	ServerDir   = "server"
)

type DirectoryStatus struct {
	Name   string
	Path   string
	Exists bool
	IsDir  bool
	Err    error
}

type LayoutStatus struct {
	Root        string
	RootExists  bool
	Directories []DirectoryStatus
}

func ValidateRoot(root string) LayoutStatus {
	if root == "" {
		root = DefaultRoot
	}
	status := LayoutStatus{Root: filepath.Clean(root)}
	info, err := os.Stat(status.Root)
	status.RootExists = err == nil && info.IsDir()
	for _, name := range []string{DataDir, MapDir, WavDir, ServerDir} {
		path := filepath.Join(status.Root, name)
		entry := DirectoryStatus{Name: name, Path: path}
		fi, statErr := os.Stat(path)
		if statErr == nil {
			entry.Exists = true
			entry.IsDir = fi.IsDir()
			if !entry.IsDir {
				entry.Err = fmt.Errorf("expected directory, found file")
			}
		} else {
			entry.Err = statErr
		}
		status.Directories = append(status.Directories, entry)
	}
	return status
}

func (s LayoutStatus) Ready() bool {
	if !s.RootExists || len(s.Directories) != 4 {
		return false
	}
	for _, d := range s.Directories {
		if !d.Exists || !d.IsDir || d.Err != nil {
			return false
		}
	}
	return true
}

// ResolvePath returns a path under exactly one resource category. It rejects
// absolute paths and traversal outside that category; it never searches other
// resource directories when a file is absent.
func ResolvePath(root, category, relativePath string) (string, error) {
	if root == "" {
		root = DefaultRoot
	}
	switch category {
	case DataDir, MapDir, WavDir, ServerDir:
	default:
		return "", fmt.Errorf("unknown resource category %q", category)
	}
	if relativePath == "" || filepath.IsAbs(relativePath) {
		return "", fmt.Errorf("resource path must be a non-empty relative path: %q", relativePath)
	}
	rel := filepath.Clean(filepath.FromSlash(relativePath))
	if rel == "." || rel == ".." || strings.HasPrefix(rel, ".."+string(filepath.Separator)) {
		return "", fmt.Errorf("resource path escapes category %s: %q", category, relativePath)
	}
	base := filepath.Join(filepath.Clean(root), category)
	resolved := filepath.Join(base, rel)
	within, err := filepath.Rel(base, resolved)
	if err != nil {
		return "", fmt.Errorf("resolve resource path: %w", err)
	}
	if within == ".." || strings.HasPrefix(within, ".."+string(filepath.Separator)) {
		return "", fmt.Errorf("resource path escapes category %s: %q", category, relativePath)
	}
	return resolved, nil
}
