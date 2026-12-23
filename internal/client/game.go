// Package client contains the platform-independent Ebitengine game client.
package client

import (
	"image/color"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/ebitenutil"
)

// Logical canvas dimensions are the original Mir2 object surface dimensions
// recorded in the project baseline. The viewport transform will be introduced
// separately so input hit-testing uses the exact inverse transform.
const (
	LogicalWidth  = 800
	LogicalHeight = 445
)

// Game is the initial Ebitengine host. It intentionally contains no guessed
// game UI, resource indices, hitboxes, or protocol messages.
type Game struct{}

func NewGame() *Game { return &Game{} }

func (g *Game) Update() error { return nil }

func (g *Game) Draw(screen *ebiten.Image) {
	screen.Fill(color.RGBA{R: 12, G: 10, B: 8, A: 255})
	ebitenutil.DebugPrint(screen, "YBMir2 - Ebitengine client bootstrap\nWaiting for verified resource and protocol integration")
}

func (g *Game) Layout(outsideWidth, outsideHeight int) (int, int) {
	return LogicalWidth, LogicalHeight
}
