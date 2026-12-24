package client

import (
	"errors"
	"testing"

	"github.com/we309608566/ybmir2/internal/clientflow"
)

type movementDispatchMap struct { blocked map[[2]int]bool }
func (m movementDispatchMap) CanMove(x, y int) bool { return x >= 0 && y >= 0 && !m.blocked[[2]int{x,y}] }

type movementDispatchController struct {
	player clientflow.PlayerEntry
	occupied map[[2]int]bool
	calls []bool
}
func (c *movementDispatchController) PlayerEntry() clientflow.PlayerEntry { return c.player }
func (c *movementDispatchController) ActorBlockedAt(x, y int, running bool, policy clientflow.RunThroughPolicy) bool {
	return c.occupied[[2]int{x,y}]
}
func (c *movementDispatchController) Move(_ uint16, running bool) error {
	c.calls = append(c.calls, running)
	return nil
}

func TestDispatchMovementPrefersValidRun(t *testing.T) {
	controller := &movementDispatchController{player:clientflow.PlayerEntry{RecogID:1,X:5,Y:5}}
	if err := DispatchMovement(controller, movementDispatchMap{blocked:map[[2]int]bool{}}, 2, true, clientflow.RunThroughPolicy{}); err != nil {
		t.Fatal(err)
	}
	if len(controller.calls)!=1 || !controller.calls[0] {
		t.Fatalf("movement calls = %v, want one run", controller.calls)
	}
}

func TestDispatchMovementFallsBackToWalkWhenRunDestinationBlocked(t *testing.T) {
	controller := &movementDispatchController{player:clientflow.PlayerEntry{RecogID:1,X:5,Y:5}}
	world := movementDispatchMap{blocked:map[[2]int]bool{{7,5}:true}}
	if err := DispatchMovement(controller, world, 2, true, clientflow.RunThroughPolicy{}); err != nil {
		t.Fatal(err)
	}
	if len(controller.calls)!=1 || controller.calls[0] {
		t.Fatalf("movement calls = %v, want one walk fallback", controller.calls)
	}
}

func TestDispatchMovementRejectsBlockedIntermediateTile(t *testing.T) {
	controller := &movementDispatchController{player:clientflow.PlayerEntry{RecogID:1,X:5,Y:5}}
	world := movementDispatchMap{blocked:map[[2]int]bool{{6,5}:true}}
	if err := DispatchMovement(controller, world, 2, true, clientflow.RunThroughPolicy{}); !errors.Is(err, ErrMovementPathBlocked) {
		t.Fatalf("error = %v, want blocked path", err)
	}
	if len(controller.calls)!=0 { t.Fatalf("unexpected movement calls: %v", controller.calls) }
}

func TestDispatchMovementChecksActorOccupancyBeforeQueueing(t *testing.T) {
	controller := &movementDispatchController{
		player:clientflow.PlayerEntry{RecogID:1,X:5,Y:5},
		occupied:map[[2]int]bool{{6,5}:true},
	}
	if err := DispatchMovement(controller, movementDispatchMap{blocked:map[[2]int]bool{}}, 2, false, clientflow.RunThroughPolicy{}); !errors.Is(err, ErrMovementPathBlocked) {
		t.Fatalf("error = %v, want actor-blocked path", err)
	}
	if len(controller.calls)!=0 { t.Fatalf("unexpected movement calls: %v", controller.calls) }
}

func TestDispatchMovementFailsClosedWithoutWorldOrPlayer(t *testing.T) {
	controller := &movementDispatchController{}
	if err := DispatchMovement(controller, nil, 2, false, clientflow.RunThroughPolicy{}); !errors.Is(err, ErrMovementWorldUnavailable) {
		t.Fatalf("missing world error = %v", err)
	}
	if err := DispatchMovement(controller, movementDispatchMap{blocked:map[[2]int]bool{}}, 2, false, clientflow.RunThroughPolicy{}); !errors.Is(err, ErrMovementPlayerUnavailable) {
		t.Fatalf("missing player error = %v", err)
	}
}

func TestWorldMatchesMapEntryRejectsStaleTerrain(t *testing.T) {
	if !worldMatchesMapEntry("D011", clientflow.WorldEntry{MapName:"d011.map"}) {
		t.Fatal("case-insensitive matching map should be accepted")
	}
	if worldMatchesMapEntry("D011", clientflow.WorldEntry{MapName:"D012"}) {
		t.Fatal("previous map terrain must not be used after map transition")
	}
	if worldMatchesMapEntry("D011", clientflow.WorldEntry{}) {
		t.Fatal("movement must wait until SM_NEWMAP supplies a map id")
	}
}
