package client

import "testing"

func TestEvaluateMovementPathChecksWalkAndBothRunTiles(t *testing.T) {
	blocked := map[[2]int]bool{}
	canMove := func(x, y int) bool { return x >= 0 && x < 20 && y >= 0 && y < 20 && !blocked[[2]int{x, y}] }
	noActors := func(int, int) bool { return false }

	path := EvaluateMovementPath(5, 5, 2, canMove, noActors, noActors)
	if !path.WalkOK || !path.RunOK || path.WalkX != 6 || path.WalkY != 5 || path.RunX != 7 || path.RunY != 5 {
		t.Fatalf("clear east path = %+v", path)
	}

	blocked[[2]int{6, 5}] = true
	path = EvaluateMovementPath(5, 5, 2, canMove, noActors, noActors)
	if path.WalkOK || path.RunOK {
		t.Fatalf("blocked intermediate tile must reject walk and run: %+v", path)
	}

	delete(blocked, [2]int{6, 5})
	blocked[[2]int{7, 5}] = true
	path = EvaluateMovementPath(5, 5, 2, canMove, noActors, noActors)
	if !path.WalkOK || path.RunOK {
		t.Fatalf("blocked run destination must preserve walk fallback: %+v", path)
	}
}

func TestEvaluateMovementPathUsesDistinctDelphiWalkAndRunActorRules(t *testing.T) {
	occupied := map[[2]int]bool{}
	canMove := func(int, int) bool { return true }
	walkBlocked := func(x, y int) bool { return occupied[[2]int{x, y}] }
	runBlocked := func(x, y int) bool { return occupied[[2]int{x, y}] }

	occupied[[2]int{4, 6}] = true
	path := EvaluateMovementPath(4, 5, 4, canMove, walkBlocked, runBlocked)
	if path.WalkOK || path.RunOK {
		t.Fatalf("occupied adjacent tile must reject both with default run rules: %+v", path)
	}

	// Source Delphi CanWalkEx may allow selected races to be passed when
	// g_boCanRun* is enabled; CanWalk/CrashMan still blocks the same actor.
	path = EvaluateMovementPath(4, 5, 4, canMove, walkBlocked, func(int, int) bool { return false })
	if path.WalkOK || !path.RunOK {
		t.Fatalf("run-specific pass-through should not change walk collision: %+v", path)
	}
}

func TestEvaluateMovementPathRejectsInvalidDirectionAndNilChecks(t *testing.T) {
	mapPassable := func(int, int) bool { return true }
	noActors := func(int, int) bool { return false }
	if path := EvaluateMovementPath(5, 5, 8, mapPassable, noActors, noActors); path.WalkOK || path.RunOK {
		t.Fatalf("invalid direction should fail closed: %+v", path)
	}
	if path := EvaluateMovementPath(5, 5, 2, nil, noActors, noActors); path.WalkOK || path.RunOK {
		t.Fatalf("missing map check should fail closed: %+v", path)
	}
	if path := EvaluateMovementPath(5, 5, 2, mapPassable, nil, noActors); path.WalkOK || path.RunOK {
		t.Fatalf("missing walk actor check should fail closed: %+v", path)
	}
	if path := EvaluateMovementPath(5, 5, 2, mapPassable, noActors, nil); path.WalkOK || path.RunOK {
		t.Fatalf("missing run actor check should fail closed: %+v", path)
	}
}

func TestEvaluateMovementPathDoesNotWrapNegativeCoordinates(t *testing.T) {
	mapPassable := func(int, int) bool { return true }
	noActors := func(int, int) bool { return false }
	path := EvaluateMovementPath(0, 0, 0, mapPassable, noActors, noActors)
	if path.WalkOK || path.RunOK {
		t.Fatalf("negative northward coordinates must be rejected: %+v", path)
	}
}

func TestEvaluateMovementPathKeepsWalkWhenRunCoordinateOverflows(t *testing.T) {
	mapPassable := func(int, int) bool { return true }
	noActors := func(int, int) bool { return false }
	path := EvaluateMovementPath(65534, 5, 2, mapPassable, noActors, noActors)
	if !path.WalkOK || path.WalkX != 65535 || path.RunOK {
		t.Fatalf("valid last-tile walk should remain available when run overflows: %+v", path)
	}
}
