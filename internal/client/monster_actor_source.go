package client

// DelphiMonsterStandFrame ports the verified race-10 monster idle frame
// lookup from Actor.pas: GetRaceByPM -> MA10, GetOffset, and
// TActor.GetDefaultFrame. This first pass supports appearances 0..9, which
// resolve to Data/Mon1.wil through aGetMonImg.
func DelphiMonsterStandFrame(race uint8, appearance uint16, direction, defaultFrame int) (int, bool) {
	if race != 10 || appearance > 9 || direction < 0 || direction > 7 {
		return 0, false
	}
	const frameCount = 4
	const frameSkip = 4
	if defaultFrame < 0 || defaultFrame >= frameCount {
		defaultFrame = 0
	}
	offset := int(appearance) * 280 // GetOffset: race group 0, eight-frame layout.
	return offset + direction*(frameCount+frameSkip) + defaultFrame, true
}
