// Package clientprotocol exposes the Delphi-compatible wire codec used by
// the embedded MarfaGo server to the ybmir2 Android client.
package clientprotocol

import upstream "github.com/guozi9999/marfago/internal/protocol"

type DefaultMessage = upstream.DefaultMessage
type FrameScanner = upstream.FrameScanner
type UserEntry = upstream.UserEntry
type UserEntryAdd = upstream.UserEntryAdd

const (
	DefBlockSize = upstream.DefBlockSize

	CMQueryChr     = upstream.CMQueryChr
	CMNewChr       = upstream.CMNewChr
	CMDelChr       = upstream.CMDelChr
	CMSelChr       = upstream.CMSelChr
	CMSelectServer = upstream.CMSelectServer
	CMProtocol     = upstream.CMProtocol
	CMIDPassword   = upstream.CMIDPassword
	CMAddNewUser   = upstream.CMAddNewUser
	CMChangePassword = upstream.CMChangePassword
	// CMLoginNoticeOK is verified against Delphi Grobal2.pas (1018).
	CMLoginNoticeOK uint16 = 1018
	CMUpdateUser   = upstream.CMUpdateUser

	// Movement identifiers verified against the pinned Delphi Grobal2.pas.
	CMTurn = upstream.CMTurn
	CMWalk = upstream.CMWalk
	CMRun  = upstream.CMRun
	CMSpell = upstream.CMSpell
	CMHit = upstream.CMHit
	CMHeavyHit = upstream.CMHeavyHit
	CMBigHit = upstream.CMBigHit
	CMPowerHit = upstream.CMPowerHit
	CMLongHit = upstream.CMLongHit
	CMWideHit = upstream.CMWideHit
	CMFireHit = upstream.CMFireHit
	CMCrsHit = upstream.CMCrsHit
	CMTwinHit = upstream.CMTwinHit

	SMCertificationSuccess = upstream.SMCertificationSuccess
	SMCertificationFail    = upstream.SMCertificationFail
	SMIDNotFound           = upstream.SMIDNotFound
	SMPasswdFail           = upstream.SMPasswdFail
	SMNewIDSuccess         = upstream.SMNewIDSuccess
	SMNewIDFail            = upstream.SMNewIDFail
	SMChgPasswdSuccess     = upstream.SMChgPasswdSuccess
	SMChgPasswdFail        = upstream.SMChgPasswdFail
	SMQueryChr             = upstream.SMQueryChr
	SMLogon                = upstream.SMLogon
	SMNewMap               = upstream.SMNewMap
	SMAbility              = upstream.SMAbility
	SMWeightChanged        = upstream.SMWeightChanged
	SMSendNotice           = upstream.SMSendNotice
	SMPassOKSelectServer   = upstream.SMPassOKSelectServer
	SMSelectServerOK       = upstream.SMSelectServerOK
	SMNewChrSuccess        = upstream.SMNewChrSuccess
	SMNewChrFail           = upstream.SMNewChrFail
	SMDelChrSuccess        = upstream.SMDelChrSuccess
	SMDelChrFail           = upstream.SMDelChrFail
	SMStartPlay            = upstream.SMStartPlay
	SMStartFail            = upstream.SMStartFail
	SMQueryChrFail         = upstream.SMQueryChrFail
	SMOutOfConnection      = upstream.SMOutOfConnection
	SMNeedUpdateAccount    = upstream.SMNeedUpdateAccount

	SMThrow        = upstream.SMThrow
	SMRush         = upstream.SMRush
	SMRushKung     = upstream.SMRushKung
	SMFireHit      = upstream.SMFireHit
	SMBackStep     = upstream.SMBackStep
	SMTurn         = upstream.SMTurn
	SMWalk         = upstream.SMWalk
	SMSitdown      = upstream.SMSitdown
	SMRun          = upstream.SMRun
	SMHit          = upstream.SMHit
	SMHeavyHit     = upstream.SMHeavyHit
	SMBigHit       = upstream.SMBigHit
	SMSpell        = upstream.SMSpell
	SMPowerHit     = upstream.SMPowerHit
	SMLongHit      = upstream.SMLongHit
	SMDigUp        = upstream.SMDigUp
	SMWideHit      = upstream.SMWideHit
	SMCrsHit       = upstream.SMCrsHit
	SMTwinHit      = upstream.SMTwinHit
	SMAlive        = upstream.SMAlive
	SMMoveFail     = upstream.SMMoveFail
	SMStruck       = upstream.SMStruck
	SMDeath        = upstream.SMDeath
	SMSkeleton     = upstream.SMSkeleton
	SMNowDeath     = upstream.SMNowDeath
	SMHorseRun     = upstream.SMHorseRun
	SMFeatureChanged = upstream.SMFeatureChanged
	SMCharStatusChanged = upstream.SMCharStatusChanged
	SMChangeFace = upstream.SMChangeFace
	SMPlayerActionSpeed = upstream.SMPlayerActionSpeed
)

func MakeDefaultMsg(ident uint16, recog int32, param, tag, series uint16) DefaultMessage {
	return upstream.MakeDefaultMsg(ident, recog, param, tag, series)
}
func EncodeMessage(msg DefaultMessage) string { return upstream.EncodeMessage(msg) }
func DecodeMessage(str string) DefaultMessage { return upstream.DecodeMessage(str) }
func EncodeString(str string) string           { return upstream.EncodeString(str) }
func DecodeString(str string) string           { return upstream.DecodeString(str) }
func EncodeBuffer(buf []byte) string             { return upstream.EncodeBuffer(buf) }
func FormatClientFrame(payload string, code *byte) string {
	return upstream.FormatClientFrame(payload, code)
}

func FormatServerFrame(payload string) string {
	return upstream.FormatServerFrame(payload)
}
