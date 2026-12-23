// Package client contains the platform-independent Ebitengine game client.
package client

import (
	"fmt"
	"image/color"
	"sync"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/ebitenutil"
	"github.com/we309608566/ybmir2/internal/clientflow"
	"github.com/we309608566/ybmir2/internal/gameassets"
)

// Gameplay uses the original 800×445 object surface. The Delphi login,
// server-selection, and character-selection scenes use an 800×600 centered
// scene area (IntroScn.pas, TLoginScene.PlayScene). Keep these coordinate
// spaces separate; touch input must use the matching inverse viewport transform.
const (
	LogicalWidth       = 800
	LogicalHeight      = 445
	LoginSceneWidth    = 800
	LoginSceneHeight   = 600
)

// Game is the platform-independent Ebitengine host. Verified protocol state is
// surfaced here while original WIL/WIX scenes are still being ported.
type Game struct {
	mu         sync.RWMutex
	controller *clientflow.Controller
	loginAssets *gameassets.LoginSceneAssets
}

func NewGame() *Game { return &Game{} }

// AttachController binds the asynchronous login flow to the Ebitengine update
// loop. It is safe to call before or after the Android view starts.
func (g *Game) AttachController(controller *clientflow.Controller) {
	g.mu.Lock()
	g.controller = controller
	g.mu.Unlock()
}

// AttachLoginSceneAssets stores decoded Delphi UI frames for the scene renderer.
// The current bootstrap reports their availability but does not draw them until
// Delphi image-origin and control hit-test semantics are fully ported.
func (g *Game) AttachLoginSceneAssets(assets *gameassets.LoginSceneAssets) {
	g.mu.Lock()
	g.loginAssets = assets
	g.mu.Unlock()
}

func (g *Game) Update() error {
	g.mu.RLock()
	controller := g.controller
	g.mu.RUnlock()
	if controller != nil {
		controller.Poll()
	}
	return nil
}

func (g *Game) Draw(screen *ebiten.Image) {
	screen.Fill(color.RGBA{R: 12, G: 10, B: 8, A: 255})
	g.mu.RLock()
	controller := g.controller
	assets := g.loginAssets
	g.mu.RUnlock()
	if controller == nil {
		status := "YBMir2 - Ebitengine client bootstrap\nWaiting for local client connection"
		if assets != nil {
			status += fmt.Sprintf("\nLoaded Delphi login frames: %d (render integration pending)", len(assets.Frames))
		}
		ebitenutil.DebugPrint(screen, status)
		return
	}
	status := fmt.Sprintf("YBMir2 - %s", controller.State())
	if err := controller.LastError(); err != nil {
		status += "\n" + err.Error()
	}
	ebitenutil.DebugPrint(screen, status)
}

func (g *Game) Layout(outsideWidth, outsideHeight int) (int, int) {
	g.mu.RLock()
	controller := g.controller
	g.mu.RUnlock()
	if controller == nil || controller.State() != clientflow.StateInGame {
		return LoginSceneWidth, LoginSceneHeight
	}
	return LogicalWidth, LogicalHeight
}
