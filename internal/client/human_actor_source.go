package client

import "math"

// This file isolates the human-actor frame and library selection rules
// verified against lzxsz/MIR2 GameOfMir/MirClient/Actor.pas and ClMain.pas
// at 98711dad31567d9a7e272956f6c5a2487000848.
//
// It deliberately returns library indices rather than filesystem paths:
// the Delphi source obtains the directories from runtime configuration.
const DelphiHumanFrameCount = 600

// DelphiHumanStandAction is HA.ActStand from Actor.pas at the pinned source
// revision: start=0, frame=4, skip=4, ftime=200ms.
var DelphiHumanStandAction = DelphiHumanActionStand

// DelphiHumanWeaponVisible mirrors the m_btWeapon >= 2 draw guard in Actor.pas.
func DelphiHumanWeaponVisible(weaponFeature int, hideWeapon bool) bool {
	return weaponFeature >= 2 && !hideWeapon
}

// DelphiHumanActionForMessage returns the THumanAction descriptor from
// Actor.pas HA for the server action identifiers whose mapping is explicit
// in CalcActorFrame. Unsupported action IDs are deliberately not guessed.
func DelphiHumanActionForMessage(ident uint16) (DelphiActionFrames, int, bool) {
	switch ident {
	case 10: // SM_TURN -> HA.ActStand
		return DelphiHumanActionStand, 200, true
	case 11, 9: // SM_WALK/SM_BACKSTEP -> HA.ActWalk
		return DelphiHumanActionWalk, 90, true
	case 13, 5010, 7: // SM_RUN/SM_HORSERUN/SM_RUSHKUNG -> HA.ActRun
		return DelphiHumanActionRun, 120, true
	case 5, 8, 14, 18, 19, 24, 25, 26: // THROW and hit variants -> HA.ActHit
		return DelphiHumanActionHit, 85, true
	case 15: // SM_HEAVYHIT -> HA.ActHeavyHit
		return DelphiHumanActionHeavyHit, 90, true
	case 16: // SM_BIGHIT -> HA.ActBigHit
		return DelphiHumanActionBigHit, 70, true
	case 17: // SM_SPELL -> HA.ActSpell
		return DelphiHumanActionSpell, 60, true
	case 12: // SM_SITDOWN -> HA.ActSitdown
		return DelphiHumanActionSitdown, 300, true
	case 31: // SM_STRUCK -> HA.ActStruck
		return DelphiHumanActionStruck, 70, true
	case 32, 34: // SM_DEATH/SM_NOWDEATH -> HA.ActDie
		return DelphiHumanActionDie, 120, true
	case 6: // SM_RUSH uses a per-actor alternating left/right descriptor.
		return DelphiHumanActionRushLeft, 120, true
	default:
		return DelphiActionFrames{}, 0, false
	}
}

var (
	DelphiHumanActionStand = DelphiActionFrames{Start: 0, Frame: 4, Skip: 4}
	DelphiHumanActionWalk = DelphiActionFrames{Start: 64, Frame: 6, Skip: 2}
	DelphiHumanActionRun = DelphiActionFrames{Start: 128, Frame: 6, Skip: 2}
	DelphiHumanActionRushLeft = DelphiActionFrames{Start: 128, Frame: 3, Skip: 5}
	DelphiHumanActionRushRight = DelphiActionFrames{Start: 131, Frame: 3, Skip: 5}
	DelphiHumanActionHit = DelphiActionFrames{Start: 200, Frame: 6, Skip: 2}
	DelphiHumanActionHeavyHit = DelphiActionFrames{Start: 264, Frame: 6, Skip: 2}
	DelphiHumanActionBigHit = DelphiActionFrames{Start: 328, Frame: 8, Skip: 0}
	DelphiHumanActionSpell = DelphiActionFrames{Start: 392, Frame: 6, Skip: 2}
	DelphiHumanActionSitdown = DelphiActionFrames{Start: 456, Frame: 2, Skip: 0}
	DelphiHumanActionStruck = DelphiActionFrames{Start: 472, Frame: 3, Skip: 5}
	DelphiHumanActionDie = DelphiActionFrames{Start: 536, Frame: 4, Skip: 4}
)

// DelphiHumanActionLoops reports whether an action descriptor repeats
// before the actor returns to CurrentAction=0. The pinned THumActor.Run
// advances SM_TURN to its final frame and then clears the action; the idle
// standing loop is driven by the default-frame path, not SM_TURN.
func DelphiHumanActionLoops(ident uint16) bool {
	return false
}

// DelphiHumanRushAction selects the alternating rush descriptor used by
// THumActor.SetMotion when m_nCurrentAction is SM_RUSH.
func DelphiHumanRushAction(right bool) DelphiActionFrames {
	if right {
		return DelphiHumanActionRushRight
	}
	return DelphiHumanActionRushLeft
}

// DelphiHumanActionForActorState applies the per-actor SM_RUSH toggle.
// RushRight stores m_nRushDir after CalcActorFrame has toggled it, so the
// current action is the opposite side: first message left, second right.
func DelphiHumanActionForActorState(ident uint16, rushToggle bool) (DelphiActionFrames, int, bool) {
	if ident == 6 {
		return DelphiHumanRushAction(!rushToggle), 120, true
	}
	return DelphiHumanActionForMessage(ident)
}

// DelphiHumanActionFrameForActorState resolves the actual action frame,
// including the alternating SM_RUSH descriptor.
func DelphiHumanActionFrameForActorState(ident uint16, rushToggle bool, direction, currentFrame int) (int, int, bool) {
	if ident == 0 { ident = 10 }
	action, intervalMS, ok := DelphiHumanActionForActorState(ident, rushToggle)
	if !ok {
		action, intervalMS = DelphiHumanActionStand, 200
		ident = 10
	}
	dead := ident == 32 || ident == 34
	if ident == 9 { // SM_BACKSTEP decrements m_nCurrentFrame from end to start.
		currentFrame = action.Frame - 1 - currentFrame
	}
	frame, valid := DelphiHumanActionFrame(action, direction, currentFrame, false, dead)
	return frame, intervalMS, valid
}

// DelphiHumanActionFrameForState resolves the selected server action into the
// frame index used by the human WIL libraries. Unknown messages fall back to
// the verified standing action rather than guessing an animation.
func DelphiHumanActionFrameForState(ident uint16, direction, currentFrame int) (int, int, bool) {
	if ident == 0 { // SM_ALIVE / initial logged-on state
		ident = 10 // SM_TURN
	}
	action, intervalMS, ok := DelphiHumanActionForMessage(ident)
	if !ok {
		action, intervalMS = DelphiHumanActionStand, 200
		ident = 10
	}
	dead := ident == 32 || ident == 34 // SM_DEATH and SM_NOWDEATH use ActDie
	if ident == 9 { // SM_BACKSTEP runs the walk descriptor in reverse frame order.
		currentFrame = action.Frame - 1 - currentFrame
	}
	frame, valid := DelphiHumanActionFrame(action, direction, currentFrame, false, dead)
	return frame, intervalMS, valid
}

// DelphiHumanMovementOffset is the interpolated actor origin returned by
// TActor.Shift: tile coordinates plus the per-actor pixel shift.
type DelphiHumanMovementOffset struct {
	TileX, TileY int
	ShiftX, ShiftY int
}

// DelphiHumanMovementStep mirrors THumActor.CalcActorFrame movement steps.
func DelphiHumanMovementStep(ident uint16) (step int, reverse bool, ok bool) {
	switch ident {
	case 11, 7, 6:
		return 1, false, true
	case 9:
		return 1, true, true
	case 13:
		return 2, false, true
	case 5010:
		return 3, false, true
	default:
		return 0, false, false
	}
}

// DelphiHumanMovementFrameCount returns the exact frame span passed to
// TActor.Shift by THumActor.CalcActorFrame for the action.
func DelphiHumanMovementFrameCount(ident uint16) (int, bool) {
	switch ident {
	case 11, 9, 13, 5010, 7:
		return DelphiHumanActionRun.Frame, true
	case 6:
		return DelphiHumanActionRushLeft.Frame, true
	default:
		return 0, false
	}
}

// DelphiHumanMovementShift ports TActor.Shift from the pinned Actor.pas.
// currentFrame is zero-based: frame zero uses the initial cur=0; later frames
// use currentFrame+1 as Run does after advancing the action frame.
func DelphiHumanMovementShift(targetX, targetY, direction, step, currentFrame, maxFrames int) (DelphiHumanMovementOffset, bool) {
	if direction < 0 || direction > 7 || step < 0 || currentFrame < 0 || maxFrames <= 0 {
		return DelphiHumanMovementOffset{}, false
	}
	// CalcActorFrame initializes Shift with cur=0. After movement begins,
	// Move advances the frame and passes curstep=currentFrame-startFrame+1.
	cur := 0
	if currentFrame > 0 { cur = currentFrame + 1 }
	if cur > maxFrames { cur = maxFrames }
	unx, uny := 48*step, 32*step
	round := func(v float64) int { return int(math.RoundToEven(v)) }
	ss, v := 0, 0
	out := DelphiHumanMovementOffset{TileX: targetX, TileY: targetY}
	switch direction {
	case 0:
		ss = round(float64(maxFrames-cur)/float64(maxFrames))*step
		out.TileY = targetY+ss
		if ss == step { out.ShiftY = -round(float64(uny)/float64(maxFrames)*float64(cur)) } else { out.ShiftY = round(float64(uny)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 1:
		if maxFrames >= 6 { v = 2 }
		ss = round(float64(maxFrames-cur+v)/float64(maxFrames))*step
		out.TileX, out.TileY = targetX-ss, targetY+ss
		if ss == step { out.ShiftX = round(float64(unx)/float64(maxFrames)*float64(cur)); out.ShiftY = -round(float64(uny)/float64(maxFrames)*float64(cur)) } else { out.ShiftX = -round(float64(unx)/float64(maxFrames)*float64(maxFrames-cur)); out.ShiftY = round(float64(uny)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 2:
		ss = round(float64(maxFrames-cur)/float64(maxFrames))*step
		out.TileX = targetX-ss
		if ss == step { out.ShiftX = round(float64(unx)/float64(maxFrames)*float64(cur)) } else { out.ShiftX = -round(float64(unx)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 3:
		if maxFrames >= 6 { v = 2 }
		ss = round(float64(maxFrames-cur-v)/float64(maxFrames))*step
		out.TileX, out.TileY = targetX-ss, targetY-ss
		if ss == step { out.ShiftX = round(float64(unx)/float64(maxFrames)*float64(cur)); out.ShiftY = round(float64(uny)/float64(maxFrames)*float64(cur)) } else { out.ShiftX = -round(float64(unx)/float64(maxFrames)*float64(maxFrames-cur)); out.ShiftY = -round(float64(uny)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 4:
		if maxFrames >= 6 { v = 1 }
		ss = round(float64(maxFrames-cur-v)/float64(maxFrames))*step
		out.TileY = targetY-ss
		if ss == step { out.ShiftY = round(float64(uny)/float64(maxFrames)*float64(cur)) } else { out.ShiftY = -round(float64(uny)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 5:
		if maxFrames >= 6 { v = 2 }
		ss = round(float64(maxFrames-cur-v)/float64(maxFrames))*step
		out.TileX, out.TileY = targetX+ss, targetY-ss
		if ss == step { out.ShiftX = -round(float64(unx)/float64(maxFrames)*float64(cur)); out.ShiftY = round(float64(uny)/float64(maxFrames)*float64(cur)) } else { out.ShiftX = round(float64(unx)/float64(maxFrames)*float64(maxFrames-cur)); out.ShiftY = -round(float64(uny)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 6:
		ss = round(float64(maxFrames-cur)/float64(maxFrames))*step
		out.TileX = targetX+ss
		if ss == step { out.ShiftX = -round(float64(unx)/float64(maxFrames)*float64(cur)) } else { out.ShiftX = round(float64(unx)/float64(maxFrames)*float64(maxFrames-cur)) }
	case 7:
		if maxFrames >= 6 { v = 2 }
		ss = round(float64(maxFrames-cur+v)/float64(maxFrames))*step
		out.TileX, out.TileY = targetX+ss, targetY+ss
		if ss == step { out.ShiftX = -round(float64(unx)/float64(maxFrames)*float64(cur)); out.ShiftY = -round(float64(uny)/float64(maxFrames)*float64(cur)) } else { out.ShiftX = round(float64(unx)/float64(maxFrames)*float64(maxFrames-cur)); out.ShiftY = round(float64(uny)/float64(maxFrames)*float64(maxFrames-cur)) }
	}
	return out, true
}

// DelphiHumanStandFrame resolves the source standing action for one direction.
func DelphiHumanStandFrame(direction, currentFrame int) (int, bool) {
	return DelphiHumanActionFrame(DelphiHumanStandAction, direction, currentFrame, false, false)
}

// DelphiActionFrames describes one direction-grouped action in the HA table.
// Frame and Skip are the exact values from the source action descriptor.
type DelphiActionFrames struct {
	Start int
	Frame int
	Skip  int
}

// DelphiHumanActionFrame reproduces THumActor.GetDefaultFrame.
// currentFrame selects a frame within the direction group; war mode uses the
// first frame, and death uses the final frame in that group.
func DelphiHumanActionFrame(action DelphiActionFrames, direction int, currentFrame int, warMode, dead bool) (int, bool) {
	if direction < 0 || direction > 7 || action.Frame <= 0 {
		return 0, false
	}
	base := action.Start + direction*(action.Frame+action.Skip)
	switch {
	case dead:
		return base + action.Frame - 1, true
	case warMode:
		return base, true
	default:
		if currentFrame < 0 || currentFrame >= action.Frame {
			currentFrame = 0
		}
		return base + currentFrame, true
	}
}

// DelphiHumanAssetFrame identifies a frame in either the common WIL library
// or a dynamically selected appearance library (the latter is <index>.wil).
type DelphiHumanAssetFrame struct {
	DynamicLibrary bool
	LibraryIndex   int
	FrameIndex     int
}

// DelphiBodyAssetFrame mirrors TfrmMain.GetWHumImg.
// For dynamic libraries LibraryIndex is (dress-sex)/2 and frame indexing
// restarts at the sex-specific 600-frame block.
func DelphiBodyAssetFrame(dress, sex, frame int) DelphiHumanAssetFrame {
	library := (dress - sex) / 2
	if library < 50 {
		return DelphiHumanAssetFrame{LibraryIndex: 0, FrameIndex: DelphiHumanFrameCount*dress + frame}
	}
	return DelphiHumanAssetFrame{DynamicLibrary: true, LibraryIndex: library, FrameIndex: DelphiHumanFrameCount*sex + frame}
}

// DelphiWeaponAssetFrame mirrors TfrmMain.GetWWeaponImg.
func DelphiWeaponAssetFrame(weapon, sex, frame int) DelphiHumanAssetFrame {
	library := (weapon - sex) / 2
	if library < 100 {
		return DelphiHumanAssetFrame{LibraryIndex: 0, FrameIndex: DelphiHumanFrameCount*weapon + frame}
	}
	return DelphiHumanAssetFrame{DynamicLibrary: true, LibraryIndex: library, FrameIndex: DelphiHumanFrameCount*sex + frame}
}

// DelphiHairAssetFrame mirrors TActor.FeatureChanged / THumActor.LoadSurface.
// hairImageCount is the frame count of the common hair WIL library. Feature
// 0 resolves to no hair; feature 1 becomes hair set 2 after the source's *2 conversion.
func DelphiHairAssetFrame(hair, sex, frame, hairImageCount int) (DelphiHumanAssetFrame, bool) {
	hairCount := hairImageCount / DelphiHumanFrameCount / 2
	if hairCount <= 0 {
		return DelphiHumanAssetFrame{}, false
	}
	if hair > hairCount-1 {
		hair = hairCount - 1
	}
	hair *= 2
	if hair <= 1 {
		return DelphiHumanAssetFrame{}, false
	}
	return DelphiHumanAssetFrame{
		LibraryIndex: 0,
		FrameIndex:   DelphiHumanFrameCount*(hair+sex) + frame,
	}, true
}


// DelphiHumanDrawPart is one layer in THumActor.DrawChr.
type DelphiHumanDrawPart uint8

const (
	DelphiHumanWeaponBehind DelphiHumanDrawPart = iota
	DelphiHumanBody
	DelphiHumanHair
	DelphiHumanWeaponFront
)

// DelphiHumanDrawOrder mirrors the weapon/body/hair order in Actor.pas.
// weaponOrder is the current-frame WORDER[sex][frame] entry.
func DelphiHumanDrawOrder(weaponOrder int, hasWeapon, hasBody, hasHair, hideWeapon bool) []DelphiHumanDrawPart {
	parts := make([]DelphiHumanDrawPart, 0, 4)
	if hasWeapon && !hideWeapon && weaponOrder == 0 {
		parts = append(parts, DelphiHumanWeaponBehind)
	}
	if hasBody {
		parts = append(parts, DelphiHumanBody)
	}
	if hasHair {
		parts = append(parts, DelphiHumanHair)
	}
	if hasWeapon && !hideWeapon && weaponOrder == 1 {
		parts = append(parts, DelphiHumanWeaponFront)
	}
	return parts
}

// DelphiHumanPartOrigin applies the independent WIL anchor and actor shift
// used by DrawChr: dx/dy + part offset + m_nShiftX/m_nShiftY.
func DelphiHumanPartOrigin(actorX, actorY, hotX, hotY, shiftX, shiftY int) (int, int) {
	return actorX + hotX + shiftX, actorY + hotY + shiftY
}

// DelphiHumanDefaultStandFrame mirrors THumActor.GetDefaultFrame(false):
// the idle pose uses HA.ActStand and m_nCurrentDefFrame, which advances every
// 500ms in TActor.Run after the action has completed.
func DelphiHumanDefaultStandFrame(direction, defaultFrame int) (int, bool) {
	return DelphiHumanActionFrame(DelphiHumanActionStand, direction, defaultFrame, false, false)
}

// DelphiHumanActionIsIdle mirrors the action-frame portion of TActor.IsIdle.
// A one-shot action is idle only on its final frame; the message-queue-empty
// portion is tracked separately by the controller's GOOD/FAIL lifecycle.
func DelphiHumanActionIsIdle(ident uint16, rushToggle bool, currentFrame int) (idle, supported bool) {
	if ident == 0 {
		ident = 10 // SM_ALIVE / initial state resolves to SM_TURN
	}
	action, _, ok := DelphiHumanActionForActorState(ident, rushToggle)
	if !ok {
		return false, false
	}
	return currentFrame >= action.Frame-1, true
}

// DelphiActorAppearance is the appearance tuple extracted from the packed
// feature integers by Grobal2.pas and TPlayScene.NewActor.
type DelphiActorAppearance struct {
	Race uint8
	Weapon uint8
	Hair uint8
	Dress uint8
	Sex uint8
	Appearance uint16
	Horse uint8
	Effect uint8
}

// DelphiDecodeActorAppearance mirrors RACEfeature, WEAPONfeature,
// HAIRfeature, DRESSfeature, APPRfeature, Horsefeature and Effectfeature
// in Grobal2.pas at the pinned Delphi source revision.
func DelphiDecodeActorAppearance(feature, featureEx uint32) DelphiActorAppearance {
	race := uint8(feature)
	dress := uint8(feature >> 24)
	sex := uint8(0)
	if race == 0 {
		sex = dress % 2
	}
	return DelphiActorAppearance{
		Race: race,
		Weapon: uint8(feature >> 8),
		Hair: uint8(feature >> 16),
		Dress: dress,
		Sex: sex,
		Appearance: uint16(feature >> 16),
		Horse: uint8(featureEx),
		Effect: uint8(featureEx >> 8),
	}
}


// DelphiHitEffectFrame resolves the hit-effect WIL frame selected by
// THumActor.DrawBody. HitEffectNumber is one-based; the pinned Delphi
// magiceff.pas HitEffectBase table and Actor.pas draw offset are authoritative.
// The hit effect uses Magic.wil for effect numbers 1..5, ten frames per
// direction, and the current ActHit frame as its animation offset.
func DelphiHitEffectFrame(effectNumber, direction, actionFrame int) (int, bool) {
	bases := [...]int{800, 1410, 1700, 3480, 3390}
	if effectNumber < 1 || effectNumber > len(bases) || direction < 0 || direction > 7 || actionFrame < 0 || actionFrame >= DelphiHumanActionHit.Frame {
		return 0, false
	}
	return bases[effectNumber-1] + direction*10 + actionFrame, true
}
