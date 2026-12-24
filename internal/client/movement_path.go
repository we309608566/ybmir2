package client

import "github.com/we309608566/ybmir2/internal/clientnet"

// MovementPath is the source-compatible one-tile walk and two-tile run
// candidate from the same server-confirmed origin.
type MovementPath struct {
	WalkX, WalkY int
	RunX, RunY   int
	WalkOK       bool
	RunOK        bool
}

// EvaluateMovementPath mirrors the pinned Delphi PlayScene rules:
// CanWalk = Map.CanMove + !CrashMan; CanRun = Map.CanMove for both
// cells + CanWalkEx for both cells. The two actor predicates are separate
// because Delphi CanWalkEx can ignore selected actor races when the matching
// g_boCanRun* option is enabled, while CrashMan cannot.
// canMove must include map bounds, terrain collision, and closed doors.
// Nil predicates fail closed.
func EvaluateMovementPath(
	x, y int,
	direction uint16,
	canMove func(x, y int) bool,
	walkActorBlocked func(x, y int) bool,
	runActorBlocked func(x, y int) bool,
) MovementPath {
	var path MovementPath
	if canMove == nil || walkActorBlocked == nil || runActorBlocked == nil {
		return path
	}
	walkX, walkY, walkErr := clientnet.NextPosition(x, y, direction, 1)
	if walkErr != nil {
		return path
	}
	path.WalkX, path.WalkY = walkX, walkY
	path.WalkOK = canMove(walkX, walkY) && !walkActorBlocked(walkX, walkY)

	runX, runY, runErr := clientnet.NextPosition(x, y, direction, 2)
	if runErr != nil {
		return path
	}
	path.RunX, path.RunY = runX, runY
	// Delphi CanRun first checks Map.CanMove for both cells, then
	// overwrites that result with CanWalkEx for both cells.
	path.RunOK = canMove(walkX, walkY) && canMove(runX, runY) &&
		!runActorBlocked(walkX, walkY) && !runActorBlocked(runX, runY)
	return path
}
