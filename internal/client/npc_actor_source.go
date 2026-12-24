package client

// DelphiNpcActorStandFrame ports the supported race-50 merchant idle frame
// lookup from Actor.pas: GetNpcOffset, GetRaceByPM, and TNpcActor.GetDefaultFrame.
// The initial port intentionally covers appearances 23..32, whose stand
// frames have no separate effect layer.
func DelphiNpcActorStandFrame(race uint8, appearance uint16, direction, defaultFrame int) (int, bool) {
	if race != 50 || direction < 0 {
		return 0, false
	}
	type standSpec struct {
		offset int
		start int
	}
	var spec standSpec
	switch appearance {
	case 23:
		spec = standSpec{offset: 1380, start: 0} // MA36
	case 24:
		spec = standSpec{offset: 1470, start: 30} // MA37
	case 25:
		spec = standSpec{offset: 1530, start: 30} // MA37
	case 26:
		spec = standSpec{offset: 1620, start: 0} // MA35
	case 27:
		spec = standSpec{offset: 1650, start: 30} // MA37
	case 28:
		spec = standSpec{offset: 1740, start: 0} // MA35
	case 29:
		spec = standSpec{offset: 1800, start: 0} // MA35
	case 30:
		spec = standSpec{offset: 1860, start: 0} // MA35
	case 31:
		spec = standSpec{offset: 1920, start: 0} // MA35
	case 32:
		spec = standSpec{offset: 1950, start: 30} // MA37
	default:
		return 0, false
	}
	const frameCount = 4
	const frameSkip = 6
	if defaultFrame < 0 || defaultFrame >= frameCount {
		defaultFrame = 0
	}
	direction %= 3 // TNpcActor.DrawChr/GetDefaultFrame use three directions.
	return spec.offset + spec.start + direction*(frameCount+frameSkip) + defaultFrame, true
}
