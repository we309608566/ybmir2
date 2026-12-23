// Package loginui records source-verified Delphi login-scene resource
// references and authored anchors. Sprite dimensions and pixel hit masks are
// intentionally not duplicated here: they must come from the matching WIL.
package loginui

type Library string

const (
	MainImages  Library = "WMainImages"
	Main2Images Library = "WMain2Images"
	ChrSelImages Library = "WChrSelImages"
)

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
// TLoginScene.PlayScene. The alternate non-custom-library branch is retained
// explicitly rather than silently mapping its different library/index.
var LoginBackground = struct {
	Primary FrameRef
	Alternate FrameRef
	Width int
	Height int
}{
	Primary: FrameRef{Library: MainImages, Index: 83},
	Alternate: FrameRef{Library: ChrSelImages, Index: 22}, // source expression: 102 - 80
	Width: 800,
	Height: 600,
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
var EnglishServerButtons = [...]Button{
	{Name: "server-1", Frame: FrameRef{Library: Main2Images, Index: 2}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 100}},
	{Name: "server-2", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 145}},
	{Name: "server-3", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 190}},
	{Name: "server-4", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 235}},
	{Name: "server-5", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 280}},
	{Name: "server-6", Frame: FrameRef{Library: MainImages, Index: 79}, Anchor: Anchor{Space: DialogLocal, X: 65, Y: 325}},
}
