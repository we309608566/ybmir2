// Package mobile exposes the Ebitengine game to the Android Kotlin host.
// The local Go server must be started by the same bound Go runtime before the
// host attaches this view; server binding is added with the server extraction.
package mobile

import (
	"github.com/hajimehoshi/ebiten/v2/mobile"
	"github.com/we309608566/ybmir2/internal/client"
)

func init() {
	mobile.SetGame(client.NewGame())
}

// Dummy is required by gomobile/ebitenmobile so the package exports a symbol.
func Dummy() {}
