package loginui

import "testing"

func TestLoginSceneUsesVerifiedSourceCoordinates(t *testing.T) {
	if LoginBackground.Width != 800 || LoginBackground.Height != 600 {
		t.Fatalf("login scene size = %dx%d", LoginBackground.Width, LoginBackground.Height)
	}
	if LoginBackground.DefaultFrame != (FrameRef{Library: ChrSelImages, Index: 22}) {
		t.Fatalf("default login background = %+v", LoginBackground.DefaultFrame)
	}
	if LoginBackground.CustomFrame != (FrameRef{Library: MainImages, Index: 83}) {
		t.Fatalf("custom login background = %+v", LoginBackground.CustomFrame)
	}
	if ScreenWidth != 800 || ScreenHeight != 600 || CustomLibFile != 0 {
		t.Fatalf("pinned Delphi display config = %dx%d CUSTOMLIBFILE=%d", ScreenWidth, ScreenHeight, CustomLibFile)
	}
	if ActiveLibraryFiles[0].RelativePath != "Data/Prguse.wil" ||
		ActiveLibraryFiles[1].RelativePath != "Data/Prguse2.wil" ||
		ActiveLibraryFiles[2].RelativePath != "Data/ChrSel.wil" {
		t.Fatalf("active Delphi resource paths = %+v", ActiveLibraryFiles)
	}
	if LoginOpeningFirstFrame != 84 || LoginOpeningFrameCount != 10 {
		t.Fatalf("opening animation = first %d count %d", LoginOpeningFirstFrame, LoginOpeningFrameCount)
	}
}

func TestLoginEditFieldsPreserveDelphiRuntimeCenterOffsets(t *testing.T) {
	if len(LoginFields) != 2 {
		t.Fatalf("login fields = %d", len(LoginFields))
	}
	account, password := LoginFields[0], LoginFields[1]
	if account.Name != "account" || account.CenterOffsetX != -50 || account.CenterOffsetY != -42 ||
		account.Width != 112 || account.Height != 16 || account.MaxLength != 14 {
		t.Fatalf("account field differs from source: %+v", account)
	}
	if password.Name != "password" || password.CenterOffsetX != -50 || password.CenterOffsetY != -10 ||
		password.Width != 112 || password.Height != 16 || password.MaxLength != 10 || password.PasswordMask != '*' {
		t.Fatalf("password field differs from source: %+v", password)
	}
}

func TestLoginButtonsKeepFrameDerivedDimensionsUnspecified(t *testing.T) {
	want := []struct {
		name string
		frame int
		x, y int
	}{
		{"new-account", 61, 25, 207},
		{"submit", 62, 169, 163},
		{"change-password", 53, 130, 207},
		{"close", 64, 252, 28},
	}
	if len(LoginButtons) != len(want) {
		t.Fatalf("login buttons = %d", len(LoginButtons))
	}
	for i, expected := range want {
		got := LoginButtons[i]
		if got.Name != expected.name || got.Frame.Library != MainImages || got.Frame.Index != expected.frame ||
			got.Anchor.Space != DialogLocal || got.Anchor.X != expected.x || got.Anchor.Y != expected.y {
			t.Errorf("button %d = %+v; want %+v", i, got, expected)
		}
	}
	if NewAccountDialog.Background.Index != 63 || ChangePasswordDialog.Background.Index != 50 {
		t.Fatal("registration/password-change dialog frame bindings differ from Delphi source")
	}
}

func TestEnglishServerButtonFrameLibrariesAndAnchors(t *testing.T) {
	if len(EnglishServerButtons) != 6 {
		t.Fatalf("server buttons = %d", len(EnglishServerButtons))
	}
	if EnglishServerButtons[0].Frame != (FrameRef{Library: Main2Images, Index: 2}) {
		t.Fatalf("first server button = %+v", EnglishServerButtons[0])
	}
	for i := 1; i < len(EnglishServerButtons); i++ {
		got := EnglishServerButtons[i]
		if got.Frame != (FrameRef{Library: MainImages, Index: 79}) ||
			got.Anchor.X != 65 || got.Anchor.Y != 145+(i-1)*45 {
			t.Errorf("server button %d = %+v", i+1, got)
		}
	}
}

func TestCharacterSelectionButtonsMatchPinnedDelphiAnchors(t *testing.T) {
	want := []struct {
		name string
		frame int
		x, y int
	}{
		{"select-left", 66, 133, 453},
		{"select-right", 67, 685, 454},
		{"start", 68, 385, 456},
		{"new-character", 69, 348, 486},
		{"delete-character", 70, 347, 506},
		{"exit", 72, 379, 547},
	}
	if CharacterSelectionBackground != (FrameRef{Library: MainImages, Index: 65}) {
		t.Fatalf("character selection background = %+v", CharacterSelectionBackground)
	}
	if len(CharacterSelectionButtons) != len(want) {
		t.Fatalf("character selection buttons = %d, want %d", len(CharacterSelectionButtons), len(want))
	}
	for i, expected := range want {
		got := CharacterSelectionButtons[i]
		if got.Name != expected.name || got.Frame != (FrameRef{Library: MainImages, Index: expected.frame}) ||
			got.Anchor.Space != SceneLocal || got.Anchor.X != expected.x || got.Anchor.Y != expected.y {
			t.Errorf("button %d = %+v; want %+v", i, got, expected)
		}
	}
}

func TestEnglishServerSelectionDialogUsesPinnedDelphiFrames(t *testing.T) {
	if ServerSelectionBackground != (FrameRef{Library: MainImages, Index: 256}) {
		t.Fatalf("server selection background = %+v", ServerSelectionBackground)
	}
	if EnglishServerCloseButton.Frame != (FrameRef{Library: MainImages, Index: 64}) ||
		EnglishServerCloseButton.Anchor.Space != DialogLocal ||
		EnglishServerCloseButton.Anchor.X != 245 || EnglishServerCloseButton.Anchor.Y != 31 {
		t.Fatalf("server close button = %+v", EnglishServerCloseButton)
	}
	if EnglishServerButtons[0].Frame != (FrameRef{Library: Main2Images, Index: 2}) {
		t.Fatalf("first server button = %+v", EnglishServerButtons[0])
	}
	for i := 1; i < len(EnglishServerButtons); i++ {
		got := EnglishServerButtons[i]
		if got.Frame != (FrameRef{Library: MainImages, Index: 79}) ||
			got.Anchor.Space != DialogLocal || got.Anchor.X != 65 || got.Anchor.Y != 100+i*45 {
			t.Errorf("server button %d = %+v", i+1, got)
		}
	}
}

func TestEnglishServerButtonYMatchesDelphiCountRules(t *testing.T) {
	want := [][]int{
		nil,
		{204},
		{190, 235},
		{100, 145, 190},
		{100, 145, 190, 235},
		{100, 145, 190, 235, 280},
		{100, 145, 190, 235, 280, 325},
	}
	for count := 1; count <= 6; count++ {
		for index, expected := range want[count] {
			got, ok := EnglishServerButtonY(index, count)
			if !ok || got != expected {
				t.Errorf("count=%d index=%d => (%d,%v), want (%d,true)", count, index, got, ok, expected)
			}
		}
		if _, ok := EnglishServerButtonY(count, count); ok {
			t.Errorf("count=%d accepted out-of-range index", count)
		}
	}
	if _, ok := EnglishServerButtonY(0, 0); ok {
		t.Fatal("zero server count unexpectedly visible")
	}
}
