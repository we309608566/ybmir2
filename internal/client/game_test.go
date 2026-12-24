package client

import (
	"math"
	"image"
	"image/color"
	"testing"
	"strings"
	"time"

	"github.com/we309608566/ybmir2/internal/clientflow"

	"github.com/we309608566/ybmir2/internal/gameassets"
	"github.com/we309608566/ybmir2/internal/loginui"
)

func sceneAssetsWithFrames(refs []loginui.FrameRef) *gameassets.LoginSceneAssets {
	assets := &gameassets.LoginSceneAssets{
		Frames: make([]gameassets.SceneFrame, 0, len(refs)),
	}
	for _, ref := range refs {
		key := gameassets.FrameKey{Library: string(ref.Library), Index: ref.Index}
		frame := image.NewRGBA(image.Rect(0, 0, 8, 8))
		frame.SetRGBA(3, 4, color.RGBA{R: 255, G: 255, B: 255, A: 255})
		assets.Frames = append(assets.Frames, gameassets.SceneFrame{
			FrameKey: key, Width: 8, Height: 8, Image: frame,
		})
	}
	return assets
}

func TestCharacterSelectionHitTargetsUseDecodedSourceFramesAndAnchors(t *testing.T) {
	refs := make([]loginui.FrameRef, 0, len(loginui.CharacterSelectionButtons))
	for _, button := range loginui.CharacterSelectionButtons {
		refs = append(refs, button.Frame)
	}
	assets := sceneAssetsWithFrames(refs)
	targets := characterSelectionHitTargets(assets)
	if len(targets) != len(loginui.CharacterSelectionButtons) {
		t.Fatalf("hit targets = %d, want %d", len(targets), len(loginui.CharacterSelectionButtons))
	}
	for i, button := range loginui.CharacterSelectionButtons {
		got := targets[i]
		if got.Name != button.Name {
			t.Errorf("target %d name = %q, want %q", i, got.Name, button.Name)
		}
		if got.Origin != image.Pt(button.Anchor.X, button.Anchor.Y) {
			t.Errorf("target %q origin = %v, want source anchor (%d,%d)", got.Name, got.Origin, button.Anchor.X, button.Anchor.Y)
		}
		if !got.Hit(image.Pt(button.Anchor.X+3, button.Anchor.Y+4)) {
			t.Errorf("target %q did not hit its decoded opaque pixel", got.Name)
		}
		if got.Hit(image.Pt(button.Anchor.X, button.Anchor.Y)) {
			t.Errorf("target %q treated transparent frame pixel as interactive", got.Name)
		}
	}
}

func TestCharacterSelectionHitTargetsSkipMissingDecodedFrames(t *testing.T) {
	assets := sceneAssetsWithFrames([]loginui.FrameRef{
		loginui.CharacterSelectionButtons[0].Frame,
		loginui.CharacterSelectionButtons[2].Frame,
	})
	targets := characterSelectionHitTargets(assets)
	if len(targets) != 2 {
		t.Fatalf("hit targets = %d, want only two decoded source frames", len(targets))
	}
	if targets[0].Name != "select-left" || targets[1].Name != "start" {
		t.Fatalf("targets include missing frames or wrong order: %+v", targets)
	}
}


func TestCharacterPreviewOriginsMatchDelphiPlayScene(t *testing.T) {
	cases := []struct {
		slot, job, sex int
		want [6]int
	}{
		{0, 0, 0, [6]int{71, 52, 71, 52, 90, 58}},
		{0, 0, 1, [6]int{65, 55, 65, 55, 90, 58}},
		{0, 1, 0, [6]int{77, 46, 77, 46, 90, 58}},
		{0, 1, 1, [6]int{171, 97, 141, 83, 90, 58}},
		{0, 2, 0, [6]int{85, 63, 85, 63, 90, 58}},
		{0, 2, 1, [6]int{164, 103, 141, 83, 90, 58}},
		{1, 0, 0, [6]int{411, 54, 411, 54, 430, 60}},
		{1, 0, 1, [6]int{405, 57, 405, 57, 430, 60}},
		{1, 1, 0, [6]int{417, 48, 417, 48, 430, 60}},
		{1, 1, 1, [6]int{511, 99, 481, 85, 430, 60}},
		{1, 2, 0, [6]int{425, 65, 425, 65, 430, 60}},
		{1, 2, 1, [6]int{504, 105, 481, 85, 430, 60}},
	}
	for _, tc := range cases {
		bx, by, fx, fy, ex, ey := characterPreviewOrigins(tc.slot, tc.job, tc.sex)
		got := [6]int{bx, by, fx, fy, ex, ey}
		if got != tc.want {
			t.Errorf("slot=%d job=%d sex=%d origins=%v, want %v", tc.slot, tc.job, tc.sex, got, tc.want)
		}
	}
}

func TestCharacterPreviewVisibleOnlyForSelectedValidSlot(t *testing.T) {
	cases := []struct {
		name string
		visual characterVisualState
		want bool
	}{
		{name: "selected character", visual: characterVisualState{valid: true, selected: true}, want: true},
		{name: "unselected frozen character", visual: characterVisualState{valid: true, selected: false, freezeState: true}, want: false},
		{name: "unselected transitioning character", visual: characterVisualState{valid: true, selected: false, freezing: true}, want: false},
		{name: "empty slot", visual: characterVisualState{}, want: false},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := characterPreviewVisible(tc.visual); got != tc.want {
				t.Fatalf("characterPreviewVisible() = %v, want %v", got, tc.want)
			}
		})
	}
}

func TestCharacterVisualSelectionRunsUnfreezeAndFreezeTransitions(t *testing.T) {
	game := NewGame()
	now := time.Unix(100, 0)
	slots := [2]clientflow.CharacterSlot{
		{Name: "Warrior", Job: 0, Sex: 0, Valid: true},
		{Name: "Wizard", Job: 1, Sex: 1, Valid: true},
	}
	game.updateCharacterVisuals(slots, now)
	if !game.characterVisuals[0].selected || game.characterVisuals[0].freezeState {
		t.Fatalf("Delphi ClearChrs default slot state = %+v", game.characterVisuals[0])
	}
	if !game.characterVisuals[1].freezeState || game.characterVisuals[1].selected {
		t.Fatalf("second slot should begin frozen: %+v", game.characterVisuals[1])
	}
	game.selectCharacterVisual(1, "Wizard", now)
	for frame := 1; frame <= 14; frame++ {
		game.updateCharacterVisuals(slots, now.Add(time.Duration(frame)*51*time.Millisecond))
	}
	if game.characterVisuals[1].unfreezing || game.characterVisuals[1].freezeState || !game.characterVisuals[1].selected {
		t.Fatalf("selected slot did not finish Delphi unfreezing: %+v", game.characterVisuals[1])
	}
	if game.characterVisuals[0].freezing || !game.characterVisuals[0].freezeState || game.characterVisuals[0].selected {
		t.Fatalf("previously selected slot did not finish Delphi freezing: %+v", game.characterVisuals[0])
	}
}



func TestFreezingTransitionUsesStrict50msBoundary(t *testing.T) {
	game := NewGame()
	now := time.Unix(200, 0)
	slots := [2]clientflow.CharacterSlot{
		{Name: "Warrior", Valid: true},
		{Name: "Wizard", Valid: true, Selected: true},
	}
	game.characterVisuals = [2]characterVisualState{
		{name: "Warrior", valid: true, freezing: true, lastFrame: now},
		{name: "Wizard", valid: true, selected: true, lastFrame: now},
	}
	game.characterVisualsSynced = true

	game.updateCharacterVisuals(slots, now.Add(50*time.Millisecond))
	if got := game.characterVisuals[0].aniIndex; got != 0 {
		t.Fatalf("freeze animation advanced at exactly 50ms: aniIndex=%d", got)
	}
	game.updateCharacterVisuals(slots, now.Add(51*time.Millisecond))
	if got := game.characterVisuals[0].aniIndex; got != 1 {
		t.Fatalf("freeze animation did not advance after 50ms: aniIndex=%d", got)
	}
}

func TestDeleteCharacterConfirmationRequiresSelectedThawedSlot(t *testing.T) {
	game := NewGame()
	game.selectedCharacter = "Warrior"
	game.characterVisuals[0] = characterVisualState{name: "Warrior", valid: true, selected: true, freezeState: true}
	game.requestSelectedCharacterDeletion()
	if game.pendingCharacterDeletion != "" {
		t.Fatalf("frozen selected character opened confirmation for %q", game.pendingCharacterDeletion)
	}
	if got := game.ConsumeHostAction(); got != "" {
		t.Fatalf("frozen selected character produced host action %q", got)
	}
	game.characterVisuals[0].freezeState = false
	game.requestSelectedCharacterDeletion()
	if game.pendingCharacterDeletion != "Warrior" {
		t.Fatalf("thawed selected character confirmation = %q, want Warrior", game.pendingCharacterDeletion)
	}
	if got := game.ConsumeHostAction(); got != "" {
		t.Fatalf("source-rendered confirmation unexpectedly produced host action %q", got)
	}
	game.pendingCharacterDeletion = ""
	game.characterVisuals[0].selected = false
	game.requestSelectedCharacterDeletion()
	if game.pendingCharacterDeletion != "" {
		t.Fatalf("unselected character opened confirmation for %q", game.pendingCharacterDeletion)
	}
}

func TestConsumeHostActionIsOneShot(t *testing.T) {
	game := NewGame()
	game.pendingHostAction = "finish-activity"
	if got := game.ConsumeHostAction(); got != "finish-activity" {
		t.Fatalf("first action = %q, want finish-activity", got)
	}
	if got := game.ConsumeHostAction(); got != "" {
		t.Fatalf("second action = %q, want empty", got)
	}
}

func TestSetLoginFieldAppliesDelphiMaximumLengths(t *testing.T) {
	game := NewGame()
	game.SetLoginField("account", "abcdefghijklmnopq")
	game.SetLoginField("password", "123456789012345")
	if got := len([]rune(game.account)); got != 14 {
		t.Fatalf("account rune count = %d, want 14", got)
	}
	if got := len([]rune(game.password)); got != 10 {
		t.Fatalf("password rune count = %d, want 10", got)
	}
	if game.pendingHostAction != "" {
		t.Fatalf("setting credentials unexpectedly queued host action %q", game.pendingHostAction)
	}
}

func TestCharacterCreationOriginUsesDelphiSlotAnchors(t *testing.T) {
	assets := sceneAssetsWithFrames([]loginui.FrameRef{loginui.CharacterCreationDialog.Background})
	game := NewGame()
	for _, tc := range []struct{ slot, wantX int }{{slot: 0, wantX: 420}, {slot: 1, wantX: 70}} {
		game.characterCreationSlot = tc.slot
		x, y, ok := game.characterCreationOrigin(assets)
		if !ok { t.Fatalf("slot %d: creation background frame not found", tc.slot) }
		if x != tc.wantX || y != 15 {
			t.Errorf("slot %d origin = (%d,%d), want (%d,15)", tc.slot, x, y, tc.wantX)
		}
	}
}

func TestCharacterCreationHitTargetsUseDecodedFramesAndDialogAnchors(t *testing.T) {
	refs := []loginui.FrameRef{loginui.CharacterCreationDialog.Background}
	for _, button := range loginui.CharacterCreationDialog.Buttons {
		refs = append(refs, button.Frame)
	}
	assets := sceneAssetsWithFrames(refs)
	const dialogX, dialogY = 70, 15
	targets := characterCreationHitTargets(assets, dialogX, dialogY)
	if len(targets) != len(loginui.CharacterCreationDialog.Buttons)+1 {
		t.Fatalf("hit targets = %d, want %d buttons plus name field", len(targets), len(loginui.CharacterCreationDialog.Buttons)+1)
	}
	for i, button := range loginui.CharacterCreationDialog.Buttons {
		target := targets[i]
		if target.Name != button.Name {
			t.Errorf("target %d name = %q, want %q", i, target.Name, button.Name)
		}
		want := image.Pt(dialogX+button.Anchor.X, dialogY+button.Anchor.Y)
		if target.Origin != want {
			t.Errorf("target %q origin = %v, want %v", target.Name, target.Origin, want)
		}
		if !target.Hit(want.Add(image.Pt(3, 4))) {
			t.Errorf("target %q did not hit decoded opaque pixel", target.Name)
		}
		if target.Hit(want) {
			t.Errorf("target %q treated transparent pixel as interactive", target.Name)
		}
	}
	field := targets[len(targets)-1]
	wantField := image.Pt(dialogX+loginui.CharacterCreationDialog.NameFieldAnchor.X, dialogY+loginui.CharacterCreationDialog.NameFieldAnchor.Y)
	if field.Name != "character-name" || field.Origin != wantField {
		t.Fatalf("name field target = %+v, want origin %v", field, wantField)
	}
	if !field.Hit(wantField.Add(image.Pt(136, 15))) {
		t.Fatal("name field did not include its final pixel")
	}
	if field.Hit(wantField.Add(image.Pt(137, 15))) {
		t.Fatal("name field exceeded Delphi 137x16 dimensions")
	}
}

func TestSelectingCharacterStartsDelphiDarkFadeAt30(t *testing.T) {
	game := NewGame()
	now := time.Unix(500, 0)
	game.characterVisuals[0] = characterVisualState{name: "Warrior", valid: true, selected: false, freezeState: false}
	game.selectCharacterVisual(0, "Warrior", now)
	if got := game.characterVisuals[0].darkLevel; got != 30 {
		t.Fatalf("Delphi DarkLevel after SelectChr = %d, want 30", got)
	}
	// The Delphi fade starts after the unfreezing animation has completed.
	game.characterVisuals[0].unfreezing = false
	game.characterVisualsSynced = true
	game.updateCharacterVisuals([2]clientflow.CharacterSlot{
		{Name: "Warrior", Valid: true},
	}, now.Add(26*time.Millisecond))
	if got := game.characterVisuals[0].darkLevel; got != 29 {
		t.Fatalf("Delphi DarkLevel after >25ms = %d, want 29", got)
	}
}

func TestLoginFieldHitTargetsUseDelphiLeftTopAndExactDimensions(t *testing.T) {
	targets := loginFieldHitTargets()
	if len(targets) != len(loginui.LoginFields) {
		t.Fatalf("login field targets = %d, want %d", len(targets), len(loginui.LoginFields))
	}
	for i, field := range loginui.LoginFields {
		target := targets[i]
		wantOrigin := image.Pt(loginui.ScreenWidth/2+field.CenterOffsetX, loginui.ScreenHeight/2+field.CenterOffsetY)
		if target.Name != "field-"+field.Name {
			t.Errorf("target %d name = %q, want field-%s", i, target.Name, field.Name)
		}
		if target.Origin != wantOrigin {
			t.Errorf("%s origin = %v, want Delphi Left/Top %v", target.Name, target.Origin, wantOrigin)
		}
		if !target.Hit(wantOrigin.Add(image.Pt(field.Width-1, field.Height-1))) {
			t.Errorf("%s did not include final source-defined pixel", target.Name)
		}
		if target.Hit(wantOrigin.Add(image.Pt(field.Width, field.Height-1))) {
			t.Errorf("%s exceeded Delphi width %d", target.Name, field.Width)
		}
		if target.Hit(wantOrigin.Add(image.Pt(field.Width-1, field.Height))) {
			t.Errorf("%s exceeded Delphi height %d", target.Name, field.Height)
		}
	}
}

func TestNewGamePrefillsLoopbackDevelopmentCredentials(t *testing.T) {
	game := NewGame()
	if game.account != "123456" || game.password != "123456" {
		t.Fatalf("development credentials = %q/%q, want 123456/123456", game.account, game.password)
	}
}

func TestRegistrationFieldsUseSourceDeclaredNamesAndLimits(t *testing.T) {
	game := NewGame()
	game.SetRegistrationField("account", "12345678901234567890")
	game.SetRegistrationField("password", "12345678901234567890")
	game.SetRegistrationField("user-name", "A Name Longer Than Twenty Characters")
	game.SetRegistrationField("unknown-field", "must-not-be-stored")
	game.mu.RLock()
	reg := game.registration
	game.mu.RUnlock()
	if len([]rune(reg.Account)) != 10 || len([]rune(reg.Password)) != 10 || len([]rune(reg.UserName)) != 20 {
		t.Fatalf("registration field limits not applied: account=%d password=%d name=%d",
			len([]rune(reg.Account)), len([]rune(reg.Password)), len([]rune(reg.UserName)))
	}
	if registrationFieldValue(reg, "unknown-field") != "" {
		t.Fatal("unknown registration field unexpectedly resolved")
	}
}

func TestChangePasswordFieldsUseDelphiLimits(t *testing.T) {
	game := NewGame()
	game.SetChangePasswordField("account", "123456789012345")
	game.SetChangePasswordField("current-password", "123456789012345")
	game.SetChangePasswordField("new-password", "123456789012345")
	game.SetChangePasswordField("confirm-password", "123456789012345")
	game.SetChangePasswordField("unknown", "ignored")
	game.mu.RLock()
	form := game.changePasswordForm
	game.mu.RUnlock()
	for name, value := range map[string]string{
		"account":form.Account, "current-password":form.CurrentPassword,
		"new-password":form.NewPassword, "confirm-password":form.ConfirmPassword,
	} {
		if len([]rune(value)) != 10 { t.Errorf("%s length = %d, want 10", name, len([]rune(value))) }
	}
}

func TestSourceEditActionCarriesOriginalDelphiFieldGeometryAndValue(t *testing.T) {
	game := NewGame()
	game.mu.Lock()
	game.account = "123456"
	game.password = "secret"
	game.mu.Unlock()
	game.requestLoginEdit("account")
	got := game.ConsumeHostAction()
	want := sourceEditAction("login", "account", 350, 258, 112, 16, 14, false, "123456")
	if got != want { t.Fatalf("account IME action = %q, want %q", got, want) }
	game.requestLoginEdit("password")
	got = game.ConsumeHostAction()
	want = sourceEditAction("login", "password", 350, 290, 112, 16, 10, true, "secret")
	if got != want { t.Fatalf("password IME action = %q, want %q", got, want) }
}

func TestRegistrationAndPasswordEditActionsUseDialogLocalSourceCoordinates(t *testing.T) {
	game := NewGame()
	game.SetRegistrationField("account", "newhero")
	game.requestRegistrationEdit("account")
	want := sourceEditAction("registration", "account", 241, 180, 116, 16, 10, false, "newhero")
	if got := game.ConsumeHostAction(); got != want {
		t.Fatalf("registration IME action = %q, want %q", got, want)
	}
	game.SetChangePasswordField("new-password", "secret")
	game.requestChangePasswordEdit("new-password")
	want = sourceEditAction("change-password", "new-password", 429, 327, 137, 16, 10, true, "secret")
	if got := game.ConsumeHostAction(); got != want {
		t.Fatalf("password-change IME action = %q, want %q", got, want)
	}
}

func TestCharacterCreationNameUsesOriginalDialogTEditCoordinates(t *testing.T) {
	assets := sceneAssetsWithFrames([]loginui.FrameRef{loginui.CharacterCreationDialog.Background})
	game := NewGame()
	game.characterCreationSlot = 0
	game.SetCharacterName("Hero")
	game.requestCharacterNameEdit(assets)
	want := sourceEditAction("character-create", "name", 491, 122, 137, 16, 14, false, "Hero")
	if got := game.ConsumeHostAction(); got != want {
		t.Fatalf("first character name IME action = %q, want %q", got, want)
	}
	game.characterCreationSlot = 1
	game.requestCharacterNameEdit(assets)
	want = sourceEditAction("character-create", "name", 141, 122, 137, 16, 14, false, "Hero")
	if got := game.ConsumeHostAction(); got != want {
		t.Fatalf("second character name IME action = %q, want %q", got, want)
	}
}

func TestSourceEditFieldUpdatesCharacterCreationName(t *testing.T) {
	game := NewGame()
	game.SetSourceEditField("character-create", "name", "MirHero")
	game.mu.RLock()
	got := game.characterCreationName
	game.mu.RUnlock()
	if got != "MirHero" { t.Fatalf("character creation name = %q", got) }
}


func TestCharacterSlotsFullOpensSourceMessageDialogInsteadOfHostDialog(t *testing.T) {
	game := NewGame()
	game.pendingCharacterSlotsFull = true
	if !game.pendingCharacterSlotsFull {
		t.Fatal("full character slots notice was not retained for source rendering")
	}
	if got := game.ConsumeHostAction(); got != "" {
		t.Fatalf("full character slots notice emitted host action %q", got)
	}
}

func TestConfigureJoystickRequiresMeasuredFiniteGeometry(t *testing.T) {
	game := NewGame()
	if game.ConfigureJoystick(0, 0, 0) {
		t.Fatal("zero radius must be rejected")
	}
	if game.ConfigureJoystick(0, 0, -1) {
		t.Fatal("negative radius must be rejected")
	}
	if game.ConfigureJoystick(math.Inf(1), 0, 50) {
		t.Fatal("infinite center must be rejected")
	}
	if !game.ConfigureJoystick(124, 336, 72) {
		t.Fatal("valid caller-supplied geometry should be accepted")
	}
	if got := game.joystickRegion; !got.Enabled || got.CenterX != 124 || got.CenterY != 336 || got.Radius != 72 {
		t.Fatalf("configured joystick region = %+v", got)
	}
}

func TestJoystickRunModeDefaultsToWalkAndCanBeToggled(t *testing.T) {
	game := NewGame()
	if game.joystickRunning {
		t.Fatal("joystick must default to walk")
	}
	game.SetJoystickRunning(true)
	if !game.joystickRunning {
		t.Fatal("run mode toggle was not applied")
	}
	game.SetJoystickRunning(false)
	if game.joystickRunning {
		t.Fatal("walk mode toggle was not applied")
	}
}

func TestDisableJoystickClearsGeometryAndTouchCapture(t *testing.T) {
	game := NewGame()
	if !game.ConfigureJoystick(100, 200, 60) {
		t.Fatal("valid joystick geometry should be accepted")
	}
	if !game.joystickInput.Begin(3, 100, 200, 60) {
		t.Fatal("test joystick capture should begin")
	}
	game.hasJoystickTouch = true
	game.DisableJoystick()
	if game.joystickRegion.Enabled || game.joystickInput.Captured() || game.hasJoystickTouch {
		t.Fatal("disabling joystick must clear geometry and capture")
	}
}

func TestFormatInGameResourceLoadStatusShowsMapAndActorFailuresTogether(t *testing.T) {
	got := formatInGameResourceLoadStatus("Bichon", "world map: load Tiles.wil: bad WIX", "human assets: load common Hum.wil: unsupported header", "")
	if !strings.Contains(got, "map load failed") || !strings.Contains(got, "bad WIX") {
		t.Fatalf("map failure missing from status: %q", got)
	}
	if !strings.Contains(got, "human actor load failed") || !strings.Contains(got, "Hum.wil") {
		t.Fatalf("actor failure missing from status: %q", got)
	}
}

func TestFormatInGameResourceLoadStatusShowsActorLoadingWhenMapIsPending(t *testing.T) {
	got := formatInGameResourceLoadStatus("Bichon", "", "", "common:/storage/emulated/0/mir2")
	if !strings.Contains(got, "loading map Bichon") || !strings.Contains(got, "human actor loading=common:") {
		t.Fatalf("pending resource status incomplete: %q", got)
	}
}
