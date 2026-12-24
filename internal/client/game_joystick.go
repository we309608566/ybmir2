package client

import (
	"math"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/inpututil"
	"github.com/we309608566/ybmir2/internal/clientflow"
)

func (g *Game) cancelGameJoystick() {
	if g == nil {
		return
	}
	g.mu.Lock()
	g.joystickInput.Cancel()
	g.hasJoystickTouch = false
	g.mu.Unlock()
}

func (g *Game) updateGameJoystick(controller *clientflow.Controller) {
	if g == nil || controller == nil {
		g.cancelGameJoystick()
		return
	}

	g.mu.Lock()
	region := g.joystickRegion
	if !region.Enabled {
		g.joystickInput.Cancel()
		g.hasJoystickTouch = false
		g.mu.Unlock()
		return
	}

	// A touch must begin inside the measured joystick base. The same measured
	// radius drives the direction dead-zone calculation; no screen constants
	// are invented by this input layer.
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		if g.hasJoystickTouch {
			break
		}
		x, y := ebiten.TouchPosition(id)
		dx, dy := float64(x)-region.CenterX, float64(y)-region.CenterY
		if math.Hypot(dx, dy) > region.Radius {
			continue
		}
		if g.joystickInput.Begin(int(id), region.CenterX, region.CenterY, region.Radius) {
			g.activeJoystickTouch = id
			g.hasJoystickTouch = true
		}
	}

	g.releasedTouches = inpututil.AppendJustReleasedTouchIDs(g.releasedTouches[:0])
	for _, id := range g.releasedTouches {
		if g.hasJoystickTouch && id == g.activeJoystickTouch {
			g.joystickInput.End(int(id))
			g.hasJoystickTouch = false
			break
		}
	}

	if !g.hasJoystickTouch {
		g.mu.Unlock()
		return
	}
	x, y := ebiten.TouchPosition(g.activeJoystickTouch)
	direction, active := g.joystickInput.Update(int(g.activeJoystickTouch), float64(x), float64(y))
	running := g.joystickRunning
	g.mu.Unlock()

	if active {
		// Controller.Move serializes one outstanding action and waits for the
		// server GOOD/FAIL or movement event before accepting the next tick.
		// Thus a held stick produces continuous server-authoritative movement
		// without flooding the transport or advancing local coordinates.
		_ = g.RequestMovement(direction, running)
	}
}
