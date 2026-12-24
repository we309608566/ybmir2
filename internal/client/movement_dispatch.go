package client

import (
	"errors"
	"strings"

	"github.com/we309608566/ybmir2/internal/clientflow"
)

var (
	ErrMovementWorldUnavailable = errors.New("client: movement map is not ready")
	ErrMovementPathBlocked = errors.New("client: no walkable movement path")
	ErrMovementPlayerUnavailable = errors.New("client: player actor is not initialized")
)

type movementMap interface {
	CanMove(x, y int) bool
}

type movementController interface {
	PlayerEntry() clientflow.PlayerEntry
	ActorBlockedAt(x, y int, running bool, policy clientflow.RunThroughPolicy) bool
	Move(direction uint16, running bool) error
}

// DispatchMovement validates terrain, doors, and source-tracked actor occupancy
// before asking the controller to queue one server-authoritative action. A
// blocked run destination falls back to one-tile walking when that tile is
// still valid. No local position is advanced here.
func DispatchMovement(
	controller movementController,
	world movementMap,
	direction uint16,
	running bool,
	runThrough clientflow.RunThroughPolicy,
) error {
	if controller == nil || world == nil {
		return ErrMovementWorldUnavailable
	}
	player := controller.PlayerEntry()
	if player.RecogID == 0 {
		return ErrMovementPlayerUnavailable
	}
	path := EvaluateMovementPath(
		player.X, player.Y, direction, world.CanMove,
		func(x, y int) bool {
			return controller.ActorBlockedAt(x, y, false, runThrough)
		},
		func(x, y int) bool {
			return controller.ActorBlockedAt(x, y, true, runThrough)
		},
	)
	if running && path.RunOK {
		return controller.Move(direction, true)
	}
	if path.WalkOK {
		return controller.Move(direction, false)
	}
	return ErrMovementPathBlocked
}

// RequestMovement is the game-loop entry point for joystick/touch movement.
// It uses the already-prepared world map; it never performs resource IO.
func (g *Game) RequestMovement(direction uint16, running bool) error {
	if g == nil {
		return ErrMovementWorldUnavailable
	}
	g.mu.RLock()
	controller := g.controller
	prepared := g.worldMap
	g.mu.RUnlock()
	if controller == nil || prepared == nil || prepared.World == nil || prepared.World.Data == nil {
		return ErrMovementWorldUnavailable
	}
	// A map transition is server-authoritative. Until the matching terrain has
	// finished loading, never validate movement against the previous map.
	if !worldMatchesMapEntry(prepared.World.Name, controller.WorldEntry()) {
		return ErrMovementWorldUnavailable
	}
	// Until the original g_boCanRun* settings are loaded from verified
	// server configuration, keep all three run-through exceptions disabled.
	return DispatchMovement(controller, prepared.World, direction, running, clientflow.RunThroughPolicy{})
}

// worldMatchesMapEntry prevents stale terrain from validating movement after SM_NEWMAP.
func worldMatchesMapEntry(loadedMap string, entry clientflow.WorldEntry) bool {
	normalize := func(name string) string {
		name = strings.ToLower(strings.TrimSpace(name))
		return strings.TrimSuffix(name, ".map")
	}
	return normalize(loadedMap) != "" && normalize(entry.MapName) != "" && normalize(loadedMap) == normalize(entry.MapName)
}
