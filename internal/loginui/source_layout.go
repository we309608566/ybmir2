// Package loginui records source-verified Delphi login-scene resource
// references and authored anchors. Sprite dimensions and pixel hit masks are
// intentionally not duplicated here: they must come from the matching WIL.
package loginui

type Library string

const (
	MainImages   Library = "WMainImages"
	Main2Images  Library = "WMain2Images"
	ChrSelImages Library = "WChrSelImages"

	// These are the active constants in the pinned Delphi Share.pas:
	// SWH=SWH800, SCREENWIDTH=800, SCREENHEIGHT=600, CUSTOMLIBFILE=0.
	ScreenWidth  = 800
	ScreenHeight = 600
	CustomLibFile = 0
)

type LibraryFile struct {
	Library Library
	RelativePath string
}

// ActiveLibraryFiles records the resource paths selected by CUSTOMLIBFILE=0.
// Paths are relative to the original client working directory; the Android
// resolver must map the Data\ paths into the user's Data/ category without
// searching other resource categories.
var ActiveLibraryFiles = [...]LibraryFile{
	{Library: MainImages, RelativePath: "Data/Prguse.wil"},
	{Library: Main2Images, RelativePath: "Data/Prguse2.wil"},
	{Library: ChrSelImages, RelativePath: "Data/ChrSel.wil"},
}

// CustomLibraryFiles records the alternate CUSTOMLIBFILE=1 branch only.
// It is not active in the pinned source configuration.
var CustomLibraryFiles = [...]LibraryFile{
	{Library: MainImages, RelativePath: "Graphics/FrmMain/Main.wil"},
	{Library: Main2Images, RelativePath: "Graphics/FrmMain/Main2.wil"},
	{Library: ChrSelImages, RelativePath: "Data/ChrSel.wil"},
}

type FrameRef struct {
	Library Library
	Index   int
}

type AnchorSpace uint8

const (
	CenteredOnScene AnchorSpace = iota
	DialogLocal
	SceneLocal
)

type Anchor struct {
	Space AnchorSpace
	X     int
	Y     int
}

type Button struct {
	Name         string
	Frame        FrameRef
	Anchor       Anchor
	PressedState bool
}

// LoginBackground is the 800×600 scene background frame drawn centered in
// TLoginScene.PlayScene. The pinned source selects the default branch because
// CUSTOMLIBFILE=0; keep the alternate custom-library frame explicit.
var LoginBackground = struct {
	DefaultFrame FrameRef
	CustomFrame FrameRef
	Width int
	Height int
}{
	DefaultFrame: FrameRef{Library: ChrSelImages, Index: 22}, // source expression: 102 - 80
	CustomFrame: FrameRef{Library: MainImages, Index: 83},
	Width: ScreenWidth,
	Height: ScreenHeight,
}

// LoginOpeningAnimation uses frames 84 through 93 in WMainImages for the
// custom-library branch. The source advances a counter from 0 to 9.
const (
	LoginOpeningFirstFrame = 84
	LoginOpeningFrameCount = 10
)

type EditField struct {
	Name          string
	CenterOffsetX int
	CenterOffsetY int
	Width         int
	Height        int
	MaxLength     int
	PasswordMask  rune
}

// LoginFields are positioned relative to SCREENWIDTH/2 and SCREENHEIGHT/2,
// not relative to the 800×445 gameplay surface.
var LoginFields = [...]EditField{
	{Name: "account", CenterOffsetX: -50, CenterOffsetY: -42, Width: 112, Height: 16, MaxLength: 14},
	{Name: "password", CenterOffsetX: -50, CenterOffsetY: -10, Width: 112, Height: 16, MaxLength: 10, PasswordMask: '*'},
}

// LoginButtons use dialog-local source anchors. Their frames supply their
// actual runtime width, height, and transparent-pixel hit areas.
var LoginButtons = [...]Button{
	{Name: "new-account", Frame: FrameRef{Library: MainImages, Index: 61}, Anchor: Anchor{Space: DialogLocal, X: 25, Y: 207}, PressedState: true},
	{Name: "submit", Frame: FrameRef{Library: MainImages, Index: 62}, Anchor: Anchor{Space: DialogLocal, X: 169, Y: 163}, PressedState: true},
	{Name: "change-password", Frame: FrameRef{Library: MainImages, Index: 53}, Anchor: Anchor{Space: DialogLocal, X: 130, Y: 207}, PressedState: true},
	{Name: "close", Frame: FrameRef{Library: MainImages, Index: 64}, Anchor: Anchor{Space: DialogLocal, X: 252, Y: 28}},
}

// CharacterSelectionBackground is drawn centered using its actual WIL size.
var CharacterSelectionBackground = FrameRef{Library: MainImages, Index: 65}

// CharacterSelectionButtons use scene-local top-left anchors from FState.pas.
// Frame 71 is intentionally absent: the source credits button is commented out.
var CharacterSelectionButtons = [...]Button{
	{Name: "select-left", Frame: FrameRef{Library: MainImages, Index: 66}, Anchor: Anchor{Space: SceneLocal, X: 133, Y: 453}, PressedState: true},
	{Name: "select-right", Frame: FrameRef{Library: MainImages, Index: 67}, Anchor: Anchor{Space: SceneLocal, X: 685, Y: 454}, PressedState: true},
	{Name: "start", Frame: FrameRef{Library: MainImages, Index: 68}, Anchor: Anchor{Space: SceneLocal, X: 385, Y: 456}, PressedState: true},
	{Name: "new-character", Frame: FrameRef{Library: MainImages, Index: 69}, Anchor: Anchor{Space: SceneLocal, X: 348, Y: 486}, PressedState: true},
	{Name: "delete-character", Frame: FrameRef{Library: MainImages, Index: 70}, Anchor: Anchor{Space: SceneLocal, X: 347, Y: 506}, PressedState: true},
	{Name: "exit", Frame: FrameRef{Library: MainImages, Index: 72}, Anchor: Anchor{Space: SceneLocal, X: 379, Y: 547}},
}

// CharacterCreationDialog mirrors IntroScn.MakeNewChar and FState.pas.
// The background is centered; child anchors are relative to its top-left.
// Frame dimensions and pixel hit masks always come from the matching WIL.
var CharacterCreationDialog = struct {
	Background FrameRef
	Buttons [9]Button
	NameFieldAnchor Anchor
	NameFieldWidth int
 	NameFieldHeight int
	NameFieldMaxLength int
}{
	Background: FrameRef{Library: MainImages, Index: 73},
	Buttons: [9]Button{
		{Name: "job-warrior", Frame: FrameRef{Library: MainImages, Index: 74}, Anchor: Anchor{Space: DialogLocal, X: 48, Y: 157}, PressedState: true},
		{Name: "job-wizard", Frame: FrameRef{Library: MainImages, Index: 75}, Anchor: Anchor{Space: DialogLocal, X: 93, Y: 157}, PressedState: true},
		{Name: "job-taoist", Frame: FrameRef{Library: MainImages, Index: 76}, Anchor: Anchor{Space: DialogLocal, X: 138, Y: 157}, PressedState: true},
		{Name: "sex-male", Frame: FrameRef{Library: MainImages, Index: 77}, Anchor: Anchor{Space: DialogLocal, X: 93, Y: 231}, PressedState: true},
		{Name: "sex-female", Frame: FrameRef{Library: MainImages, Index: 78}, Anchor: Anchor{Space: DialogLocal, X: 138, Y: 231}, PressedState: true},
		{Name: "hair-previous", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 76, Y: 308}, PressedState: true},
		{Name: "hair-next", Frame: FrameRef{Library: MainImages, Index: 80}, Anchor: Anchor{Space: DialogLocal, X: 170, Y: 308}, PressedState: true},
		{Name: "confirm", Frame: FrameRef{Library: MainImages, Index: 62}, Anchor: Anchor{Space: DialogLocal, X: 101, Y: 359}, PressedState: true},
		{Name: "close", Frame: FrameRef{Library: MainImages, Index: 64}, Anchor: Anchor{Space: DialogLocal, X: 247, Y: 30}},
	},
	NameFieldAnchor: Anchor{Space: DialogLocal, X: 71, Y: 107},
	NameFieldWidth: 137, NameFieldHeight: 16, NameFieldMaxLength: 14,
}

// DialogEditField mirrors the runtime-created Delphi TEdit controls in
// IntroScn.TLoginScene.Create. Offsets are relative to the dialog origin;
// dimensions and MaxLength are copied from the source assignments.
type DialogEditField struct {
	Name string
	X, Y int
	Width, Height int
	MaxLength int
	PasswordMask rune
}

var NewAccountFields = [...]DialogEditField{
	{Name: "account", X: 161, Y: 117, Width: 116, Height: 16, MaxLength: 10},
	{Name: "password", X: 161, Y: 138, Width: 116, Height: 16, MaxLength: 10, PasswordMask: '*'},
	{Name: "confirm-password", X: 162, Y: 159, Width: 116, Height: 16, MaxLength: 10, PasswordMask: '*'},
	{Name: "user-name", X: 161, Y: 188, Width: 116, Height: 16, MaxLength: 20},
	{Name: "ss-no", X: 161, Y: 207, Width: 116, Height: 16, MaxLength: 18},
	{Name: "birthday", X: 161, Y: 227, Width: 116, Height: 16, MaxLength: 10},
	{Name: "quiz-1", X: 161, Y: 257, Width: 162, Height: 16, MaxLength: 20},
	{Name: "answer-1", X: 161, Y: 277, Width: 162, Height: 16, MaxLength: 12},
	{Name: "quiz-2", X: 161, Y: 297, Width: 162, Height: 16, MaxLength: 20},
	{Name: "answer-2", X: 161, Y: 317, Width: 162, Height: 16, MaxLength: 12},
	{Name: "phone", X: 161, Y: 348, Width: 116, Height: 16, MaxLength: 14},
	{Name: "mobile-phone", X: 161, Y: 368, Width: 116, Height: 16, MaxLength: 13},
	{Name: "email", X: 161, Y: 387, Width: 162, Height: 16, MaxLength: 40},
}

var ChangePasswordFields = [...]DialogEditField{
	{Name: "account", X: 239, Y: 118, Width: 137, Height: 16, MaxLength: 10},
	{Name: "current-password", X: 239, Y: 150, Width: 137, Height: 16, MaxLength: 10, PasswordMask: '*'},
	{Name: "new-password", X: 239, Y: 177, Width: 137, Height: 16, MaxLength: 10, PasswordMask: '*'},
	{Name: "confirm-password", X: 239, Y: 208, Width: 137, Height: 16, MaxLength: 10, PasswordMask: '*'},
}

var NewAccountDialog = struct {
	Background FrameRef
	Buttons    [3]Button
}{
	Background: FrameRef{Library: MainImages, Index: 63},
	Buttons: [3]Button{
		{Name: "submit", Frame: FrameRef{Library: MainImages, Index: 62}, Anchor: Anchor{Space: DialogLocal, X: 158, Y: 416}, PressedState: true},
		{Name: "cancel", Frame: FrameRef{Library: MainImages, Index: 52}, Anchor: Anchor{Space: DialogLocal, X: 446, Y: 419}, PressedState: true},
		{Name: "close", Frame: FrameRef{Library: MainImages, Index: 64}, Anchor: Anchor{Space: DialogLocal, X: 587, Y: 33}},
	},
}

var ChangePasswordDialog = struct {
	Background FrameRef
	Buttons    [2]Button
}{
	Background: FrameRef{Library: MainImages, Index: 50},
	Buttons: [2]Button{
		{Name: "confirm", Frame: FrameRef{Library: MainImages, Index: 81}, Anchor: Anchor{Space: DialogLocal, X: 181, Y: 253}, PressedState: true},
		{Name: "cancel", Frame: FrameRef{Library: MainImages, Index: 52}, Anchor: Anchor{Space: DialogLocal, X: 276, Y: 252}, PressedState: true},
	},
}

// EnglishServerButtons captures the source's English/localized server window
// branch. The first server button comes from WMain2Images; the remaining
// five use WMainImages frame 79. Visibility and per-count vertical positions
// are managed by the original ShowSelectServerDlg logic.
// ServerSelectionBackground is the active English/localized server dialog frame.
var ServerSelectionBackground = FrameRef{Library: MainImages, Index: 256}

var EnglishServerCloseButton = Button{
	Name: "close", Frame: FrameRef{Library: MainImages, Index: 64},
	Anchor: Anchor{Space: DialogLocal, X: 245, Y: 31},
}

// EnglishServerButtonY mirrors TFrmDlg.ShowSelectServerDlg exactly.
// The one- and two-server cases vertically recenter their visible controls;
// counts of three through six retain the initialized 100+45*n positions.
func EnglishServerButtonY(index, count int) (int, bool) {
	if index < 0 || count < 1 || index >= count || index >= len(EnglishServerButtons) {
		return 0, false
	}
	switch count {
	case 1:
		return 204, true
	case 2:
		if index == 0 {
			return 190, true
		}
		return 235, true
	default:
		return EnglishServerButtons[index].Anchor.Y, true
	}
}

var EnglishServerButtons = [...]Button{
	{Name: "server-1", Frame: FrameRef{Library: Main2Images, Index: 2}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 100}},
	{Name: "server-2", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 145}},
	{Name: "server-3", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 190}},
	{Name: "server-4", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 235}},
	{Name: "server-5", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 280}},
	{Name: "server-6", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 325}},
}


// MessageDialog records the pinned Delphi TFrmDlg.DMessageDlg layout.
// The background dimensions are read from WIL at runtime.
var MessageDialog = struct {
	DefaultBackground FrameRef
	SmallBackground FrameRef
	VerticalBackground FrameRef
	TextAnchor Anchor
	TextLineHeight int
}{
	DefaultBackground: FrameRef{Library: MainImages, Index: 360},
	SmallBackground: FrameRef{Library: MainImages, Index: 381},
	VerticalBackground: FrameRef{Library: MainImages, Index: 380},
	TextAnchor: Anchor{Space: DialogLocal, X: 39, Y: 38},
	TextLineHeight: 14,
}

// DMessageDlg places buttons in Cancel, No, Yes order for [mbYes, mbNo, mbCancel].
// XBase is 324, each subsequent button moves left by 110 pixels.
var MessageDialogOKButton = Button{Name: "ok", Frame: FrameRef{Library: MainImages, Index: 361}, Anchor: Anchor{Space: DialogLocal, X: 324, Y: 126}}

var DeleteCharacterDialogButtons = [...]Button{
	{Name: "cancel", Frame: FrameRef{Library: MainImages, Index: 365}, Anchor: Anchor{Space: DialogLocal, X: 324, Y: 126}},
	{Name: "no", Frame: FrameRef{Library: MainImages, Index: 367}, Anchor: Anchor{Space: DialogLocal, X: 214, Y: 126}},
	{Name: "yes", Frame: FrameRef{Library: MainImages, Index: 363}, Anchor: Anchor{Space: DialogLocal, X: 104, Y: 126}},
}
