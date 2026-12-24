package client

import "github.com/we309608566/ybmir2/internal/clientnet"

// MovementPath is the source-compatible one-tile walk and two-tile run
// candidate from the same server-confirmed origin. A run candidate is valid
// only when both its intermediate and destination tiles are passable.
type MovementPath struct {
	WalkX, WalkY int
	RunX, RunY   int
	WalkOK       bool
	RunOK        bool
}

// EvaluateMovementPath applies the Delphi PlayScene.CanWalk/CanRun checks.
// canMove must include map bounds, terrain collision, and closed doors.
// actorBlocked must report visible holding non-dead actors (and any
// source-verified CanWalkEx restrictions). Nil predicates fail closed.
func EvaluateMovementPath(
	x, y int,
	direction uint16,
	canMove func(x, y int) bool,
	actorBlocked func(x, y int) bool,
) MovementPath {
	var path MovementPath
	if canMove == nil || actorBlocked == nil {
		return path
	}
	walkX, walkY, walkErr := clientnet.NextPosition(x, y, direction, 1)
	if walkErr != nil {
		return path
	}
	path.WalkX, path.WalkY = walkX, walkY

	passable := func(px, py int) bool {
		return canMove(px, py) && !actorBlocked(px, py)
	}
	path.WalkOK = passable(walkX, walkY)

	runX, runY, runErr := clientnet.NextPosition(x, y, direction, 2)
	if runErr != nil {
		return path
	}
	path.RunX, path.RunY = runX, runY
	// Delphi CanRun checks the adjacent tile as well as the final tile.
	path.RunOK = path.WalkOK && passable(runX, runY)
	return path
}
