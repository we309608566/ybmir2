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
	"github.com/we309608566/ybmir2/internal/loginui"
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
	textures map[gameassets.FrameKey]*ebiten.Image
}

func NewGame() *Game { return &Game{textures: make(map[gameassets.FrameKey]*ebiten.Image)} }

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
	g.textures = make(map[gameassets.FrameKey]*ebiten.Image)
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

	state := clientflow.StateConnected
	if controller != nil {
		state = controller.State()
	}
	if assets != nil {
		switch state {
		case clientflow.StateServerSelection:
			if controller != nil && g.drawServerSelectionScene(screen, assets, controller.Servers()) {
				return
			}
		case clientflow.StateCharacterSelection:
			if g.drawCharacterSelectionScene(screen, assets) {
				return
			}
		case clientflow.StateConnected, clientflow.StateAuthenticating, clientflow.StateFailed:
			if g.drawLoginScene(screen, assets) {
				return
			}
		}
		if controller == nil && g.drawLoginScene(screen, assets) {
			return
		}
	}
	if controller == nil {
		ebitenutil.DebugPrint(screen, "YBMir2 - original login resources not loaded")
		return
	}
	status := fmt.Sprintf("YBMir2 - %s", state)
	if err := controller.LastError(); err != nil {
		status += "\n" + err.Error()
	}
	ebitenutil.DebugPrint(screen, status)
}

// drawLoginScene follows IntroScn.TLoginScene.PlayScene and TDControl.DirectPaint:
// the 800x600 background is drawn at the scene origin; dialog and child controls
// use top-left coordinates with dimensions taken from their WIL frames.
func (g *Game) drawLoginScene(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) bool {
	background, ok := assets.Frame(string(loginui.LoginBackground.DefaultFrame.Library), loginui.LoginBackground.DefaultFrame.Index)
	if !ok || background.Image == nil {
		return false
	}
	if !g.drawSourceFrame(screen, assets, background.Library, background.Index, 0, 0) {
		return false
	}
	dialog, ok := assets.Frame(string(loginui.MainImages), 60)
	if !ok || dialog.Image == nil {
		return false
	}
	dialogX := (loginui.ScreenWidth - dialog.Width) / 2
	dialogY := (loginui.ScreenHeight - dialog.Height) / 2
	if !g.drawSourceFrame(screen, assets, string(loginui.MainImages), 60, dialogX, dialogY) {
		return false
	}
	for _, button := range loginui.LoginButtons {
		x := dialogX + button.Anchor.X
		y := dialogY + button.Anchor.Y
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index, x, y) {
			return false
		}
	}
	return true
}

// drawServerSelectionScene follows the English/localized branch in
// FState.Initialize. The dialog is centered from its decoded WIL dimensions;
// child button anchors are relative to the dialog's top-left. One/two-server
// vertical adjustments mirror TFrmDlg.ShowSelectServerDlg.
func (g *Game) drawServerSelectionScene(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, servers []clientflow.ServerOption) bool {
	background, ok := assets.Frame(string(loginui.ServerSelectionBackground.Library), loginui.ServerSelectionBackground.Index)
	if !ok || background.Image == nil {
		return false
	}
	dialogX := (loginui.ScreenWidth - background.Width) / 2
	dialogY := (loginui.ScreenHeight - background.Height) / 2
	if !g.drawSourceFrame(screen, assets, background.Library, background.Index, dialogX, dialogY) {
		return false
	}
	closeButton := loginui.EnglishServerCloseButton
	if !g.drawSourceFrame(screen, assets, string(closeButton.Frame.Library), closeButton.Frame.Index,
		dialogX+closeButton.Anchor.X, dialogY+closeButton.Anchor.Y) {
		return false
	}
	count := len(servers)
	if count > len(loginui.EnglishServerButtons) {
		count = len(loginui.EnglishServerButtons)
	}
	for i := 0; i < count; i++ {
		button := loginui.EnglishServerButtons[i]
		y := button.Anchor.Y
		switch count {
		case 1:
			y = 204
		case 2:
			if i == 0 {
				y = 190
			} else {
				y = 235
			}
		}
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index,
			dialogX+button.Anchor.X, dialogY+y) {
			return false
		}
	}
	return true
}

// drawCharacterSelectionScene follows TSelectChrScene.PlayScene and the
// scene-local TDControl anchors extracted from FState.Initialize.
func (g *Game) drawCharacterSelectionScene(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) bool {
	background, ok := assets.Frame(string(loginui.CharacterSelectionBackground.Library), loginui.CharacterSelectionBackground.Index)
	if !ok || background.Image == nil {
		return false
	}
	x := (loginui.ScreenWidth - background.Width) / 2
	y := (loginui.ScreenHeight - background.Height) / 2
	if !g.drawSourceFrame(screen, assets, background.Library, background.Index, x, y) {
		return false
	}
	for _, button := range loginui.CharacterSelectionButtons {
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index,
			button.Anchor.X, button.Anchor.Y) {
			return false
		}
	}
	return true
}

func (g *Game) drawSourceFrame(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, library string, index, x, y int) bool {
	frame, ok := assets.Frame(library, index)
	if !ok || frame.Image == nil {
		return false
	}
	key := gameassets.FrameKey{Library: library, Index: index}
	g.mu.Lock()
	if g.textures == nil {
		g.textures = make(map[gameassets.FrameKey]*ebiten.Image)
	}
	texture := g.textures[key]
	if texture == nil {
		texture = ebiten.NewImageFromImage(frame.Image)
		g.textures[key] = texture
	}
	g.mu.Unlock()
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(float64(x), float64(y))
	screen.DrawImage(texture, op)
	return true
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
