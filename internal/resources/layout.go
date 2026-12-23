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
	// ServerDir is reserved for optional third-party extensions. It is not
	// required for the native client or the embedded MarfaGo runtime.
	ServerDir   = "server"
)

var requiredDirectories = []string{DataDir, MapDir, WavDir}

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

func categoryNames(category string) []string {
	switch strings.ToLower(category) {
	case DataDir:
		return []string{"Data", "data"}
	case MapDir:
		return []string{"Map", "map"}
	case WavDir:
		return []string{"Wav", "wav"}
	case ServerDir:
		return []string{"server", "Server"}
	default:
		return nil
	}
}

// resolveCategoryDir resolves only the requested top-level category. It
// supports the original resource pack's capitalization on case-sensitive
// Android filesystems without searching inside another category.
func resolveCategoryDir(root, category string) (string, error) {
	names := categoryNames(category)
	if len(names) == 0 {
		return "", fmt.Errorf("unknown resource category %q", category)
	}
	for _, name := range names {
		path := filepath.Join(filepath.Clean(root), name)
		info, err := os.Stat(path)
		if err == nil {
			if !info.IsDir() {
				return "", fmt.Errorf("resource category %s is not a directory: %s", category, path)
			}
			return path, nil
		}
		if !os.IsNotExist(err) {
			return "", err
		}
	}
	return filepath.Join(filepath.Clean(root), names[0]), os.ErrNotExist
}

func ValidateRoot(root string) LayoutStatus {
	if root == "" {
		root = DefaultRoot
	}
	status := LayoutStatus{Root: filepath.Clean(root)}
	info, err := os.Stat(status.Root)
	status.RootExists = err == nil && info.IsDir()
	for _, name := range requiredDirectories {
		path, resolveErr := resolveCategoryDir(status.Root, name)
		entry := DirectoryStatus{Name: name, Path: path}
		if resolveErr == nil {
			entry.Exists, entry.IsDir = true, true
		} else {
			entry.Err = resolveErr
		}
		status.Directories = append(status.Directories, entry)
	}
	return status
}

func (s LayoutStatus) Ready() bool {
	if !s.RootExists || len(s.Directories) != len(requiredDirectories) {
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
	if relativePath == "" || filepath.IsAbs(relativePath) {
		return "", fmt.Errorf("resource path must be a non-empty relative path: %q", relativePath)
	}
	base, err := resolveCategoryDir(root, category)
	if err != nil {
		return "", fmt.Errorf("resolve resource category %s: %w", category, err)
	}
	rel := filepath.Clean(filepath.FromSlash(relativePath))
	if rel == "." || rel == ".." || strings.HasPrefix(rel, ".."+string(filepath.Separator)) {
		return "", fmt.Errorf("resource path escapes category %s: %q", category, relativePath)
	}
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
