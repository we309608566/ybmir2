package clientnet

import (
	"fmt"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

// SendMove queues one Delphi-compatible turn, walk, or run command.
//
// ClMain.pas SendActMsg constructs MakeDefaultMsg(ident, MakeLong(x, y),
// 0, dir, 0). MakeLong stores X in the low word and Y in the high word;
// direction is the Tag field. Socket writes remain on writeLoop.
func (c *Client) SendMove(ident uint16, x, y int, dir uint16) error {
	switch ident {
	case wire.CMTurn, wire.CMWalk, wire.CMRun:
	default:
		return fmt.Errorf("clientnet: unsupported movement message %d", ident)
	}
	if x < 0 || x > 0xffff || y < 0 || y > 0xffff {
		return fmt.Errorf("clientnet: movement coordinates out of Delphi word range: (%d,%d)", x, y)
	}
	if dir > 7 {
		return fmt.Errorf("clientnet: invalid movement direction %d", dir)
	}

	// Delphi MakeLong(x, y): low 16 bits are X, high 16 bits are Y.
	packedXY := uint32(uint16(x)) | uint32(uint16(y))<<16
	msg := wire.MakeDefaultMsg(ident, int32(packedXY), 0, dir, 0)
	return c.SendEncoded(msg, "")
}


// NextPosition applies the source-verified Delphi tile displacement for a
// direction. steps=1 is GetNextPosXY (walk), steps=2 is GetNextRunXY (run),
// and steps=3 is GetNextHorseRunXY (horse run), from ClFunc.pas.
func NextPosition(x, y int, dir uint16, steps int) (int, int, error) {
	if dir > 7 {
		return 0, 0, fmt.Errorf("clientnet: invalid movement direction %d", dir)
	}
	if steps < 1 || steps > 3 {
		return 0, 0, fmt.Errorf("clientnet: unsupported movement step %d", steps)
	}
	dx := [8]int{0, 1, 1, 1, 0, -1, -1, -1}
	dy := [8]int{-1, -1, 0, 1, 1, 1, 0, -1}
	nx, ny := x+dx[dir]*steps, y+dy[dir]*steps
	if nx < 0 || nx > 0xffff || ny < 0 || ny > 0xffff {
		return 0, 0, fmt.Errorf("clientnet: next tile outside Delphi word range: (%d,%d)", nx, ny)
	}
	return nx, ny, nil
}
