package client

import "fmt"

// HumanFramePlan is a source-derived lookup plan for one THumActor frame.
// Base-library names are logical identifiers; their concrete WIL filenames
// are established by the Delphi form resources and are intentionally not guessed.
type HumanFramePlan struct {
	BodyLibrary string
	BodyIndex int
	BodyDynamicPath string
	WeaponLibrary string
	WeaponIndex int
	WeaponDynamicPath string
	HairLibrary string
	HairIndex int
	HasHair bool
}

// ResolveHumanFrame mirrors TfrmMain.GetWHumImg/GetWWeaponImg and
// THumActor.CalcActorFrame/LoadSurface from the pinned Delphi source.
// frame is the already-selected action frame (0..HUMANFRAME-1).
func ResolveHumanFrame(sex, dress, weapon, hair uint8, frame, hairLibraryImageCount int) (HumanFramePlan, error) {
	if frame < 0 || frame >= humanFrameCount {
		return HumanFramePlan{}, fmt.Errorf("human frame: frame %d outside 0..%d", frame, humanFrameCount-1)
	}
	plan := HumanFramePlan{
		BodyLibrary: "WHumImg",
		WeaponLibrary: "WWeapon",
		HairLibrary: "WHairImg",
	}
	bodyFileIndex := (int(dress)-int(sex))/2
	if bodyFileIndex < 50 {
		plan.BodyIndex = humanFrameCount*int(dress)+frame
	} else {
		plan.BodyLibrary = ""
		plan.BodyDynamicPath = fmt.Sprintf("Graphics/Human/%d.wil", bodyFileIndex)
		plan.BodyIndex = humanFrameCount*int(sex)+frame
	}
	weaponFileIndex := (int(weapon)-int(sex))/2
	if weaponFileIndex < 100 {
		plan.WeaponIndex = humanFrameCount*int(weapon)+frame
	} else {
		plan.WeaponLibrary = ""
		plan.WeaponDynamicPath = fmt.Sprintf("Graphics/Weapon/%d.wil", weaponFileIndex)
		plan.WeaponIndex = humanFrameCount*int(sex)+frame
	}
	// Delphi derives haircount from the actual base hair WIL image count:
	// ImageCount div HUMANFRAME div 2. Hair zero/one has no overlay.
	hairCount := hairLibraryImageCount / humanFrameCount / 2
	if hairCount > 0 {
		selectedHair := int(hair)
		if selectedHair > hairCount-1 {
			selectedHair = hairCount-1
		}
		selectedHair *= 2
		if selectedHair > 1 {
			plan.HasHair = true
			plan.HairIndex = humanFrameCount*(selectedHair+int(sex))+frame
		}
	}
	return plan, nil
}

const humanFrameCount = 600

// HumanActionFrame applies the Delphi directional action-table formula.
// Action metadata is supplied by the verified actor-action table; this
// function does not invent stand-frame counts, skips, or animation timing.
func HumanActionFrame(start, frames, skip, direction, currentFrame int) (int, error) {
	if frames <= 0 || skip < 0 {
		return 0, fmt.Errorf("human action: invalid frame metadata frames=%d skip=%d", frames, skip)
	}
	if direction < 0 || direction > 7 {
		return 0, fmt.Errorf("human action: direction %d outside 0..7", direction)
	}
	if currentFrame < 0 || currentFrame >= frames {
		return 0, fmt.Errorf("human action: current frame %d outside 0..%d", currentFrame, frames-1)
	}
	return start + direction*(frames+skip) + currentFrame, nil
}
