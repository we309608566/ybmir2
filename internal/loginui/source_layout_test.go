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


func TestCharacterCreationDialogMatchesPinnedDelphiAnchors(t *testing.T) {
	dialog := CharacterCreationDialog
	if dialog.Background.Library != MainImages || dialog.Background.Index != 73 {
		t.Fatalf("background = %+v, want WMainImages[73]", dialog.Background)
	}
	want := []struct{name string; frame, x, y int}{
		{"job-warrior",74,48,157}, {"job-wizard",75,93,157}, {"job-taoist",76,138,157},
		{"sex-male",77,93,231}, {"sex-female",78,138,231},
		{"hair-previous",79,76,308}, {"hair-next",80,170,308},
		{"confirm",62,101,359}, {"close",64,247,30},
	}
	if len(dialog.Buttons) != len(want) { t.Fatalf("buttons = %d, want %d", len(dialog.Buttons), len(want)) }
	for i, expected := range want {
		got := dialog.Buttons[i]
		if got.Name != expected.name || got.Frame.Index != expected.frame ||
			got.Anchor.Space != DialogLocal || got.Anchor.X != expected.x || got.Anchor.Y != expected.y {
			t.Errorf("button[%d] = %+v, want %s frame %d at (%d,%d)", i, got, expected.name, expected.frame, expected.x, expected.y)
		}
	}
	if dialog.NameFieldAnchor.X != 71 || dialog.NameFieldAnchor.Y != 107 ||
		dialog.NameFieldWidth != 137 || dialog.NameFieldHeight != 16 || dialog.NameFieldMaxLength != 14 {
		t.Fatalf("name field = anchor %+v size %dx%d, want (71,107) 137x16 max 14",
			dialog.NameFieldAnchor, dialog.NameFieldWidth, dialog.NameFieldHeight)
	}
}

func TestAccountAndPasswordEditFieldsMatchDelphiRuntimeControls(t *testing.T) {
	wantAccount := []DialogEditField{
		{Name:"account",X:161,Y:117,Width:116,Height:16,MaxLength:10},
		{Name:"password",X:161,Y:138,Width:116,Height:16,MaxLength:10,PasswordMask:'*'},
		{Name:"confirm-password",X:162,Y:159,Width:116,Height:16,MaxLength:10,PasswordMask:'*'},
		{Name:"user-name",X:161,Y:188,Width:116,Height:16,MaxLength:20},
		{Name:"ss-no",X:161,Y:207,Width:116,Height:16,MaxLength:18},
		{Name:"birthday",X:161,Y:227,Width:116,Height:16,MaxLength:10},
		{Name:"quiz-1",X:161,Y:257,Width:162,Height:16,MaxLength:20},
		{Name:"answer-1",X:161,Y:277,Width:162,Height:16,MaxLength:12},
		{Name:"quiz-2",X:161,Y:297,Width:162,Height:16,MaxLength:20},
		{Name:"answer-2",X:161,Y:317,Width:162,Height:16,MaxLength:12},
		{Name:"phone",X:161,Y:348,Width:116,Height:16,MaxLength:14},
		{Name:"mobile-phone",X:161,Y:368,Width:116,Height:16,MaxLength:13},
		{Name:"email",X:161,Y:387,Width:162,Height:16,MaxLength:40},
	}
	if len(NewAccountFields) != len(wantAccount) { t.Fatalf("account fields = %d", len(NewAccountFields)) }
	for i, want := range wantAccount {
		if NewAccountFields[i] != want { t.Errorf("account field[%d] = %+v, want %+v", i, NewAccountFields[i], want) }
	}
	wantPassword := []DialogEditField{
		{Name:"account",X:239,Y:118,Width:137,Height:16,MaxLength:10},
		{Name:"current-password",X:239,Y:150,Width:137,Height:16,MaxLength:10,PasswordMask:'*'},
		{Name:"new-password",X:239,Y:177,Width:137,Height:16,MaxLength:10,PasswordMask:'*'},
		{Name:"confirm-password",X:239,Y:208,Width:137,Height:16,MaxLength:10,PasswordMask:'*'},
	}
	if len(ChangePasswordFields) != len(wantPassword) { t.Fatalf("password fields = %d", len(ChangePasswordFields)) }
	for i, want := range wantPassword {
		if ChangePasswordFields[i] != want { t.Errorf("password field[%d] = %+v, want %+v", i, ChangePasswordFields[i], want) }
	}
}


func TestDeleteConfirmationDialogMatchesPinnedDelphiFramesAndAnchors(t *testing.T) {
	if MessageDialog.DefaultBackground != (FrameRef{Library: MainImages, Index: 360}) ||
		MessageDialog.SmallBackground != (FrameRef{Library: MainImages, Index: 381}) ||
		MessageDialog.VerticalBackground != (FrameRef{Library: MainImages, Index: 380}) {
		t.Fatalf("message dialog frames = %+v", MessageDialog)
	}
	if MessageDialog.TextAnchor != (Anchor{Space: DialogLocal, X: 39, Y: 38}) || MessageDialog.TextLineHeight != 14 {
		t.Fatalf("message text layout = %+v", MessageDialog)
	}
	want := []struct{name string; frame, x, y int}{
		{"cancel",365,324,126}, {"no",367,214,126}, {"yes",363,104,126},
	}
	for i, expected := range want {
		got := DeleteCharacterDialogButtons[i]
		if got.Name != expected.name || got.Frame != (FrameRef{Library: MainImages, Index: expected.frame}) ||
			got.Anchor != (Anchor{Space: DialogLocal, X: expected.x, Y: expected.y}) {
			t.Errorf("delete dialog button[%d] = %+v, want %+v", i, got, expected)
		}
	}
}


func TestSingleOKMessageDialogUsesDelphiOKFrameAndAnchor(t *testing.T) {
	want := Button{Name: "ok", Frame: FrameRef{Library: MainImages, Index: 361}, Anchor: Anchor{Space: DialogLocal, X: 324, Y: 126}}
	if MessageDialogOKButton != want {
		t.Fatalf("OK message dialog button = %+v, want %+v", MessageDialogOKButton, want)
	}
}
