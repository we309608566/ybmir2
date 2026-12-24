package client

import wire "github.com/guozi9999/marfago/clientprotocol"

// DelphiNpcActorActionFrame ports the verified race-50 merchant action
// descriptors for appearances 23..34. It returns the absolute Npc.wil frame,
// action frame count, and source frame interval in milliseconds.
func DelphiNpcActorActionFrame(race uint8, appearance uint16, actionIdent uint16, direction, currentFrame int) (int, int, int, bool) {
	if race != 50 || direction < 0 {
		return 0, 0, 0, false
	}
	type actionSpec struct {
		offset int
		standStart int
		attackCount int
		attackSkip int
	}
	var spec actionSpec
	switch appearance {
	case 23:
		spec = actionSpec{offset: 1380, standStart: 0, attackCount: 20, attackSkip: 0} // MA36
	case 24:
		spec = actionSpec{offset: 1470, standStart: 30, attackCount: 4, attackSkip: 6} // MA37
	case 25:
		spec = actionSpec{offset: 1530, standStart: 30, attackCount: 4, attackSkip: 6} // MA37
	case 26:
		spec = actionSpec{offset: 1620, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 27:
		spec = actionSpec{offset: 1650, standStart: 30, attackCount: 4, attackSkip: 6} // MA37
	case 28:
		spec = actionSpec{offset: 1740, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 29:
		spec = actionSpec{offset: 1800, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 30:
		spec = actionSpec{offset: 1860, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 31:
		spec = actionSpec{offset: 1920, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 32:
		spec = actionSpec{offset: 1950, standStart: 30, attackCount: 4, attackSkip: 6} // MA37
	case 33:
		spec = actionSpec{offset: 2040, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 34:
		spec = actionSpec{offset: 2100, standStart: 0, attackCount: 10, attackSkip: 0} // MA35
	case 35:
		spec = actionSpec{offset: 2160, standStart: 0} // MA41
	case 36:
		spec = actionSpec{offset: 2220, standStart: 0} // MA41
	case 37:
		spec = actionSpec{offset: 2280, standStart: 0} // MA41
	case 38:
		spec = actionSpec{offset: 2340, standStart: 0} // MA46
	case 39:
		spec = actionSpec{offset: 2400, standStart: 0} // MA46
	case 40:
		spec = actionSpec{offset: 2460, standStart: 0} // MA41
	case 41:
		spec = actionSpec{offset: 2520, standStart: 0} // MA41
	default:
		return 0, 0, 0, false
	}
	start, frameCount, skip, intervalMS := 0, 0, 0, 0
	switch actionIdent {
	case wire.SMTurn, wire.SMAlive:
		if appearance == 38 || appearance == 39 {
			start, frameCount, skip, intervalMS = spec.standStart, 20, 0, 100
		} else {
			start, frameCount, skip, intervalMS = spec.standStart, 4, 6, 200
		}
	case wire.SMHit:
		if appearance == 33 || appearance == 34 {
			// TNpcActor.CalcActorFrame keeps these NPCs on ActStand for SM_HIT.
			start, frameCount, skip, intervalMS = spec.standStart, 4, 6, 200
		} else {
			if spec.attackCount == 0 {
				return 0, 0, 0, false
			}
			start, frameCount, skip, intervalMS = 30, spec.attackCount, spec.attackSkip, 150
		}
	case wire.SMStruck:
		if appearance == 33 || appearance == 34 || spec.attackCount == 0 {
			return 0, 0, 0, false
		}
		start, frameCount, skip, intervalMS = 0, 1, 9, 0
	default:
		return 0, 0, 0, false
	}
	if currentFrame < 0 || currentFrame >= frameCount {
		currentFrame = 0
	}
	direction %= 3 // TNpcActor.DrawChr/GetDefaultFrame use three directions.
	return spec.offset + start + direction*(frameCount+skip) + currentFrame, frameCount, intervalMS, true
}

// DelphiNpcActorStandFrame is the idle-only convenience wrapper.
func DelphiNpcActorStandFrame(race uint8, appearance uint16, direction, defaultFrame int) (int, bool) {
	frame, _, _, ok := DelphiNpcActorActionFrame(race, appearance, wire.SMTurn, direction, defaultFrame)
	return frame, ok
}
