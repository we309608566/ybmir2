package client

import "testing"

func TestEvaluateMovementPathChecksWalkAndBothRunTiles(t *testing.T) {
	blocked := map[[2]int]bool{}
	canMove := func(x, y int) bool { return x >= 0 && x < 20 && y >= 0 && y < 20 && !blocked[[2]int{x, y}] }
	actorBlocked := func(x, y int) bool { return false }

	path := EvaluateMovementPath(5, 5, 2, canMove, actorBlocked)
	if !path.WalkOK || !path.RunOK || path.WalkX != 6 || path.WalkY != 5 || path.RunX != 7 || path.RunY != 5 {
		t.Fatalf("clear east path = %+v", path)
	}

	blocked[[2]int{6, 5}] = true
	path = EvaluateMovementPath(5, 5, 2, canMove, actorBlocked)
	if path.WalkOK || path.RunOK {
		t.Fatalf("blocked intermediate tile must reject walk and run: %+v", path)
	}

	delete(blocked, [2]int{6, 5})
	blocked[[2]int{7, 5}] = true
	path = EvaluateMovementPath(5, 5, 2, canMove, actorBlocked)
	if !path.WalkOK || path.RunOK {
		t.Fatalf("blocked run destination must preserve walk fallback: %+v", path)
	}
}

func TestEvaluateMovementPathChecksActorOccupancyOnBothRunTiles(t *testing.T) {
	occupied := map[[2]int]bool{}
	canMove := func(x, y int) bool { return true }
	actorBlocked := func(x, y int) bool { return occupied[[2]int{x, y}] }

	occupied[[2]int{4, 6}] = true
	path := EvaluateMovementPath(4, 5, 4, canMove, actorBlocked)
	if path.WalkOK || path.RunOK {
		t.Fatalf("occupied adjacent tile must reject both: %+v", path)
	}

	delete(occupied, [2]int{4, 6})
	occupied[[2]int{4, 7}] = true
	path = EvaluateMovementPath(4, 5, 4, canMove, actorBlocked)
	if !path.WalkOK || path.RunOK {
		t.Fatalf("occupied run destination should permit one-tile fallback: %+v", path)
	}
}

func TestEvaluateMovementPathRejectsInvalidDirectionAndNilChecks(t *testing.T) {
	mapPassable := func(int, int) bool { return true }
	actorBlocked := func(int, int) bool { return false }
	if path := EvaluateMovementPath(5, 5, 8, mapPassable, actorBlocked); path.WalkOK || path.RunOK {
		t.Fatalf("invalid direction should fail closed: %+v", path)
	}
	if path := EvaluateMovementPath(5, 5, 2, nil, actorBlocked); path.WalkOK || path.RunOK {
		t.Fatalf("missing map check should fail closed: %+v", path)
	}
	if path := EvaluateMovementPath(5, 5, 2, mapPassable, nil); path.WalkOK || path.RunOK {
		t.Fatalf("missing actor check should fail closed: %+v", path)
	}
}

func TestEvaluateMovementPathDoesNotWrapNegativeCoordinates(t *testing.T) {
	mapPassable := func(int, int) bool { return true }
	actorBlocked := func(int, int) bool { return false }
	path := EvaluateMovementPath(0, 0, 0, mapPassable, actorBlocked)
	if path.WalkOK || path.RunOK {
		t.Fatalf("negative northward coordinates must be rejected: %+v", path)
	}
}

func TestEvaluateMovementPathKeepsWalkWhenRunCoordinateOverflows(t *testing.T) {
	mapPassable := func(int, int) bool { return true }
	actorBlocked := func(int, int) bool { return false }
	path := EvaluateMovementPath(65534, 5, 2, mapPassable, actorBlocked)
	if !path.WalkOK || path.WalkX != 65535 || path.RunOK {
		t.Fatalf("valid last-tile walk should remain available when run overflows: %+v", path)
	}
}
