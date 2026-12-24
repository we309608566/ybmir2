// Package wil exposes the MarfaGo WIL decoder to applications embedding the
// server module. The implementation remains in internal/wil.
package wil

import internal "github.com/guozi9999/marfago/internal/wil"

type File = internal.File
type Image = internal.Image

const DefaultCacheLimit = internal.DefaultCacheLimit

var SetCacheLimit = internal.SetCacheLimit

func Load(path string) (*File, error) { return internal.Load(path) }
