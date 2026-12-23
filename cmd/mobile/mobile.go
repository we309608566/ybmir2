// Package mobile exposes the Ebitengine game to the Android Kotlin host.
// The host must start the local Go game server first, then call StartGame and
// attach the generated com.ybmir2.mobile.EbitenView. The server binding is added
// with extraction. ebitenmobile bind must target this package, not the desktop
// game entry point.
package mobile

import (
	"sync"

	"github.com/hajimehoshi/ebiten/v2/mobile"
	"github.com/we309608566/ybmir2/internal/client"
)

var startOnce sync.Once

// StartGame registers the Ebitengine game. Call this only after the local
// server has successfully started in the same Android application runtime.
func StartGame() {
	startOnce.Do(func() {
		mobile.SetGame(client.NewGame())
	})
}

// Dummy is required by ebitenmobile so the package exports a symbol.
func Dummy() {}
