package clientnet

import (
	"fmt"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

// SendHit queues a Delphi CM_* melee attack from the server-confirmed
// current tile. ClMain.pas AttackTarget sends (currentX,currentY,direction);
// ObjBase.pas ClientHitXY consumes nParam1, nParam2 and wParam respectively.
// The wire layout matches SendMove: packed MakeLong(X,Y) in Recog and
// direction in Tag. The server remains authoritative for range, skill,
// durability, action locks and attack interval.
func (c *Client) SendHit(ident uint16, x, y int, direction uint16) error {
	switch ident {
	case wire.CMHit, wire.CMHeavyHit, wire.CMBigHit, wire.CMPowerHit,
		wire.CMLongHit, wire.CMWideHit, wire.CMFireHit, wire.CMCrsHit, wire.CMTwinHit:
	default:
		return fmt.Errorf("clientnet: unsupported melee attack message %d", ident)
	}
	if x < 0 || x > 0xffff || y < 0 || y > 0xffff {
		return fmt.Errorf("clientnet: attack coordinates out of Delphi word range: (%d,%d)", x, y)
	}
	if direction > 7 {
		return fmt.Errorf("clientnet: invalid attack direction %d", direction)
	}
	packedXY := uint32(uint16(x)) | uint32(uint16(y))<<16
	msg := wire.MakeDefaultMsg(ident, int32(packedXY), 0, direction, 0)
	return c.SendEncoded(msg, "")
}


// SendSkillSpell mirrors Delphi TfrmMain.SendSpellMsg for a self-directed
// skill activation: MakeLong(direction, 0), target=0, dir=skillID.
func (c *Client) SendSkillSpell(skillID uint16, direction uint16) error {
	if skillID == 0 { return fmt.Errorf("clientnet: invalid skill id 0") }
	if direction > 7 { return fmt.Errorf("clientnet: invalid spell direction %d", direction) }
	msg := wire.MakeDefaultMsg(wire.CMSpell, int32(direction), 0, skillID, 0)
	return c.SendEncoded(msg, "")
}
