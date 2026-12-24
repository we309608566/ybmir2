// Package client contains the platform-independent Ebitengine game client.
package client

import (
	"encoding/base64"
	"fmt"
	"image"
	"image/color"
	"math/rand"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/ebitenutil"
	"github.com/hajimehoshi/ebiten/v2/inpututil"
	"github.com/hajimehoshi/ebiten/v2/vector"
	wire "github.com/guozi9999/marfago/clientprotocol"
	"github.com/we309608566/ybmir2/internal/clientflow"
	"github.com/we309608566/ybmir2/internal/clientnet"
	"github.com/we309608566/ybmir2/internal/gameassets"
	"github.com/we309608566/ybmir2/internal/loginui"
)

// Gameplay uses the original 800×445 object surface. The Delphi login,
// server-selection, and character-selection scenes use an 800×600 centered
// scene area (IntroScn.pas, TLoginScene.PlayScene).
const (
	LogicalWidth     = 800
	LogicalHeight    = 445
	LoginSceneWidth  = 800
	LoginSceneHeight = 600
)

// Game is the platform-independent Ebitengine host. Verified protocol state is
// surfaced here while original WIL/WIX scenes are still being ported.
type characterVisualState struct {
	name string
	valid bool
	selected bool
	freezeState bool
	unfreezing bool
	freezing bool
	aniIndex int
	effIndex int
	darkLevel int
	lastFrame time.Time
	lastEffect time.Time
	lastDark time.Time
}

type remoteMonsterActorVisual struct {
	entry clientflow.ActorEntry
	prepared *PreparedHumanActor
	desiredKey string
	loadedKey string
	loadingKey string
	failedKey string
	actionRevision uint64
	actionFrame int
	actionComplete bool
	actionElapsedSeconds float64
	actionLastUpdate time.Time
	defaultFrame int
	elapsedSeconds float64
	lastUpdate time.Time
}

type remoteNpcActorVisual struct {
	entry clientflow.ActorEntry
	prepared *PreparedHumanActor
	desiredKey string
	loadedKey string
	loadingKey string
	failedKey string
	actionRevision uint64
	actionFrame int
	actionFrameShown bool
	actionComplete bool
	actionElapsedSeconds float64
	actionLastUpdate time.Time
	defaultFrame int
	elapsedSeconds float64
	lastUpdate time.Time
}

type remoteHumanActorVisual struct {
	entry clientflow.ActorEntry
	prepared *PreparedHumanActor
	desiredKey string
	loadedKey string
	loadingKey string
	failedKey string
	actionRevision uint64
	actionIdent uint16
	frame int
	elapsedSeconds float64
	lastUpdate time.Time
	defaultFrame int
	defaultElapsedSeconds float64
	defaultLastUpdate time.Time
}

type Game struct {
	mu          sync.RWMutex
	controller  *clientflow.Controller
	loginAssets *gameassets.LoginSceneAssets
	sceneText   *sceneTextRenderer
	textures    map[gameassets.FrameKey]*ebiten.Image
	darkTextures map[darkTextureKey]*ebiten.Image
	indexedScene *gameassets.IndexedSurface
	indexedSceneChecked bool
	indexedOverlay indexedOverlayBuffer
	worldMapRenderer *WorldMapRenderer
	worldResourceRoot string
	worldMap *PreparedWorldMap
	worldEntry clientflow.WorldEntry
	worldLoadingKey string
	worldLoadedKey string
	worldMapError string
	worldAnimationCount int
	worldAnimationLast time.Time
	humanActorResourceRoot string
	humanActorAssets *gameassets.HumanActorAssets
	humanActorRenderer *HumanActorRenderer
	preparedHumanActor *PreparedHumanActor
	humanActorLoadingKey string
	humanActorDesiredKey string
	humanActorLoadedKey string
	humanActorFailedKey string
	humanActorError string
	humanActorInitAttemptedRoot string
	humanActorCommonRetryAfter time.Time
	humanActorRetryAfter time.Time
	humanActionIdent uint16
	humanActionRevision uint64
	humanActionGateRevision uint64
	humanActionRushRight bool
	humanActionFrame int
	humanActionLastUpdate time.Time
	humanActionElapsedSeconds float64
	humanDefaultFrame int
	humanDefaultLastUpdate time.Time
	humanDefaultElapsedSeconds float64
	preparedHumanActionIdent uint16
	preparedHumanActionFrame int
	preparedHumanPlayerX int
	preparedHumanPlayerY int
	preparedHumanDirection uint8
	monsterActorAssets *gameassets.MonsterActorAssets
	monsterActorResourceRoot string
	monsterActorLoadingKey string
	monsterActorInitAttemptedRoot string
	monsterActorError string
	remoteMonsterActors map[int32]*remoteMonsterActorVisual
	remoteMonsterPresent map[int32]struct{}
	remoteMonsterPrepareJobs []remoteMonsterPrepareJob
	remoteMonsterActorSnapshot []remoteMonsterActorVisual
	npcActorAssets *gameassets.NpcActorAssets
	npcActorResourceRoot string
	npcActorLoadingKey string
	npcActorInitAttemptedRoot string
	npcActorError string
	remoteNpcActors map[int32]*remoteNpcActorVisual
	remoteNpcPresent map[int32]struct{}
	remoteNpcPrepareJobs []remoteNpcPrepareJob
	remoteNpcActorSnapshot []remoteNpcActorVisual
	remoteHumanActors map[int32]*remoteHumanActorVisual
	remoteHumanActorEntries []clientflow.ActorEntry
	remoteHumanPresent map[int32]struct{}
	remoteHumanPrepareJobs []remoteHumanPrepareJob
	remoteHumanActorSnapshot []remoteHumanActorVisual
	worldActorDraws []WorldActorDraw

	pointerCapture loginui.PointerCapture
	activeTouch    ebiten.TouchID
	hasActiveTouch bool
	joystickInput JoystickInput
	joystickRegion JoystickRegion
	joystickRunning bool
	activeJoystickTouch ebiten.TouchID
	hasJoystickTouch bool
	selectedCharacter string
	characterVisuals [2]characterVisualState
	characterVisualsSynced bool
	characterCreationPending bool
	characterCreationSlot int
	characterCreationName string
	characterCreationJob int
	characterCreationSex int
	pendingCharacterDeletion string
	pendingCharacterSlotsFull bool
	account            string
	password           string
	loginPanel         string
	registration       clientnet.AccountRegistration
	registrationPending bool
	changePasswordForm struct { Account, CurrentPassword, NewPassword, ConfirmPassword string }
	passwordChangePending bool
	pendingHostAction  string
	pressedTouches []ebiten.TouchID
	releasedTouches []ebiten.TouchID
}

func NewGame() *Game {
	return &Game{
		textures: make(map[gameassets.FrameKey]*ebiten.Image),
		darkTextures: make(map[darkTextureKey]*ebiten.Image),
		sceneText: newSceneTextRenderer(),
		worldMapRenderer: NewWorldMapRenderer(),
		humanActorRenderer: NewHumanActorRenderer(),
		pressedTouches: make([]ebiten.TouchID, 0, 4),
		releasedTouches: make([]ebiten.TouchID, 0, 4),
		// Loopback MarfaGo always seeds this dedicated development account.
		// This keeps client-flow testing independent of account registration.
		account: "123456",
		password: "123456",
		loginPanel: "login",
	}
}

// AttachController binds the asynchronous login flow to the Ebitengine update
// loop. It is safe to call before or after the Android view starts.
func (g *Game) AttachController(controller *clientflow.Controller) {
	g.mu.Lock()
	g.controller = controller
	g.mu.Unlock()
}

// JoystickRegion describes measured joystick geometry in Ebitengine logical
// screen coordinates. No default position or radius is assumed.
type JoystickRegion struct {
	CenterX float64
	CenterY float64
	Radius float64
	Enabled bool
}

// ConfigureJoystick enables the in-game touch stick using geometry extracted
// from the selected Delphi mobile UI assets. It deliberately has no defaults.
func (g *Game) ConfigureJoystick(centerX, centerY, radius float64) bool {
	if g == nil {
		return false
	}
	var probe JoystickInput
	if !probe.Begin(-1, centerX, centerY, radius) {
		return false
	}
	probe.Cancel()
	g.mu.Lock()
	g.joystickRegion = JoystickRegion{CenterX:centerX, CenterY:centerY, Radius:radius, Enabled:true}
	g.mu.Unlock()
	return true
}

// DisableJoystick clears geometry and any active touch capture.
func (g *Game) DisableJoystick() {
	if g == nil {
		return
	}
	g.mu.Lock()
	g.joystickRegion = JoystickRegion{}
	g.joystickInput.Cancel()
	g.hasJoystickTouch = false
	g.mu.Unlock()
}

// SetJoystickRunning selects walk or run for subsequent joystick requests.
// The default is walk until the source-backed mobile toggle is activated.
func (g *Game) SetJoystickRunning(running bool) {
	if g == nil {
		return
	}
	g.mu.Lock()
	g.joystickRunning = running
	g.mu.Unlock()
}

// AttachWorldMapResourceRoot sets the selected resource root for asynchronous map loading.
func (g *Game) AttachWorldMapResourceRoot(root string) {
	g.mu.Lock()
	var oldWorld *gameassets.WorldMapAssets
	if g.worldResourceRoot != root {
		if g.worldMap != nil {
			oldWorld = g.worldMap.World
		}
		g.worldMap = nil
		g.worldEntry = clientflow.WorldEntry{}
		g.worldLoadingKey = ""
		g.worldLoadedKey = ""
		g.worldMapError = ""
	}
	g.worldResourceRoot = root
	var oldHumanAssets *gameassets.HumanActorAssets
	if g.humanActorResourceRoot != root {
		g.humanActorResourceRoot = root
		g.humanActorInitAttemptedRoot = ""
		g.humanActorCommonRetryAfter = time.Time{}
		g.humanActorRetryAfter = time.Time{}
		g.humanActorLoadingKey = ""
		g.humanActorDesiredKey = ""
		oldHumanAssets = g.humanActorAssets
		g.humanActorAssets = nil
		g.preparedHumanActor = nil
		g.preparedHumanActionIdent = 0
		g.preparedHumanActionFrame = 0
		g.preparedHumanPlayerX = 0
		g.preparedHumanPlayerY = 0
		g.preparedHumanDirection = 0
		g.humanActorLoadedKey = ""
		g.humanActorFailedKey = ""
		g.humanActorError = ""
		g.remoteHumanActors = nil
		g.remoteHumanActorEntries = nil
		g.remoteHumanPresent = nil
		g.remoteHumanPrepareJobs = nil
		g.remoteHumanActorSnapshot = nil
	}
	var oldNpcAssets *gameassets.NpcActorAssets
	if g.npcActorResourceRoot != root {
		g.npcActorResourceRoot = root
		g.npcActorLoadingKey = ""
		g.npcActorInitAttemptedRoot = ""
		oldNpcAssets = g.npcActorAssets
		g.npcActorAssets = nil
		g.npcActorError = ""
		g.remoteNpcActors = nil
		g.remoteNpcPresent = nil
		g.remoteNpcPrepareJobs = nil
		g.remoteNpcActorSnapshot = nil
	}
	var oldMonsterAssets *gameassets.MonsterActorAssets
	if g.monsterActorResourceRoot != root {
		g.monsterActorResourceRoot = root
		g.monsterActorLoadingKey = ""
		g.monsterActorInitAttemptedRoot = ""
		oldMonsterAssets = g.monsterActorAssets
		g.monsterActorAssets = nil
		g.monsterActorError = ""
		g.remoteMonsterActors = nil
		g.remoteMonsterPresent = nil
		g.remoteMonsterPrepareJobs = nil
		g.remoteMonsterActorSnapshot = nil
	}
	g.mu.Unlock()
	if oldWorld != nil {
		oldWorld.Close()
	}
	if oldHumanAssets != nil {
		oldHumanAssets.Close()
	}
	if oldNpcAssets != nil {
		oldNpcAssets.Close()
	}
	if oldMonsterAssets != nil {
		oldMonsterAssets.Close()
	}
}

// AttachLoginSceneAssets stores decoded Delphi UI frames for the scene renderer.
func (g *Game) AttachLoginSceneAssets(assets *gameassets.LoginSceneAssets) {
	g.mu.Lock()
	g.loginAssets = assets
	g.textures = make(map[gameassets.FrameKey]*ebiten.Image)
	g.darkTextures = make(map[darkTextureKey]*ebiten.Image)
	g.indexedScene = nil
	g.indexedSceneChecked = false
	g.mu.Unlock()
}

func (g *Game) Update() error {
	g.mu.RLock()
	controller := g.controller
	assets := g.loginAssets
	g.mu.RUnlock()
	if controller == nil {
		g.pointerCapture.Cancel()
		g.hasActiveTouch = false
		g.cancelGameJoystick()
		return nil
	}
	controller.Poll()
	g.mu.Lock()
	if g.registrationPending && controller.State() == clientflow.StateConnected {
		g.registrationPending = false
		if controller.LastError() == nil {
			g.account = g.registration.Account
			g.password = g.registration.Password
			g.loginPanel = "login"
		}
	}
	if g.passwordChangePending && controller.State() == clientflow.StateConnected {
		g.passwordChangePending = false
		if controller.LastError() == nil {
			g.account = strings.ToLower(strings.TrimSpace(g.changePasswordForm.Account))
			g.password = g.changePasswordForm.NewPassword
			g.loginPanel = "login"
		}
	}
	g.mu.Unlock()
	if controller.State() == clientflow.StateCharacterSelection {
		g.updateCharacterVisuals(controller.Characters(), time.Now())
	} else {
		g.characterVisualsSynced = false
	}
	// These scenes share one pointer-capture object. Dispatch exactly one
	// scene handler per tick: calling the inactive handler afterwards would
	// cancel the capture just created by the active server/character scene.
	if controller.State() != clientflow.StateInGame {
		g.cancelGameJoystick()
	}
	switch controller.State() {
	case clientflow.StateConnected, clientflow.StateFailed, clientflow.StateAuthenticating:
		g.updateLoginTouch(controller, assets)
	case clientflow.StateServerSelection:
		g.updateServerSelectionTouch(controller, assets)
	case clientflow.StateCharacterSelection:
		if g.pendingCharacterDeletion != "" || g.pendingCharacterSlotsFull {
			g.updateCharacterSourceDialogTouch(controller, assets)
		} else if g.characterCreationPending {
			g.updateCharacterCreationTouch(controller, assets)
		} else {
			g.updateCharacterSelectionTouch(controller, assets)
		}
	case clientflow.StateInGame:
		if _, pending := controller.LoginNotice(); pending {
			g.updateLoginNoticeTouch(controller)
		} else {
			g.pointerCapture.Cancel()
			g.hasActiveTouch = false
		}
	default:
		g.pointerCapture.Cancel()
		g.hasActiveTouch = false
		g.cancelGameJoystick()
	}
	if controller.State() == clientflow.StateInGame {
		if _, pending := controller.LoginNotice(); pending { return nil }
		now:=time.Now()
		g.mu.Lock()
		g.worldAnimationCount,g.worldAnimationLast=advanceWorldAnimationClock(g.worldAnimationCount,g.worldAnimationLast,now)
		g.mu.Unlock()
		g.updateWorldMap(controller)
		g.updateHumanActor(controller)
		g.updateRemoteHumanActors(controller)
		g.updateRemoteNpcActors(controller)
		g.updateRemoteMonsterActors(controller)
		g.updateMovementAnimationGate(controller)
		g.updateMobileHUDInput(controller)
		g.updateGameJoystick(controller)
	} else {
		g.mu.Lock()
		g.worldAnimationLast=time.Time{}
		g.worldAnimationCount=0
		g.mu.Unlock()
	}
	return nil
}

// updateMovementAnimationGate mirrors Delphi CanNextAction's IsIdle and
// dizzy-delay requirements using the action frame currently advanced by the
// renderer. If actor assets are unavailable no local animation is running;
// server acknowledgement remains the active movement gate.
func (g *Game) updateMovementAnimationGate(controller *clientflow.Controller) {
	if g == nil || controller == nil {
		return
	}
	player := controller.PlayerEntry()
	if player.RecogID == 0 {
		controller.SetMovementAnimationState(true, 0)
		return
	}
	g.mu.Lock()
	if g.humanActorAssets == nil {
		// Delphi TActor.IsIdle is independent of whether the client can decode
		// the actor's WIL files. Until the source-derived action frame is known
		// to be complete, fail closed instead of treating missing assets as idle.
		ident := player.ActionIdent
		if ident == 0 { ident = 10 }
		idle, supported := DelphiHumanActionIsIdle(ident, player.RushRight, g.humanActionFrame)
		if !supported { idle = false }
		g.mu.Unlock()
		controller.SetMovementAnimationState(idle, 0)
		return
	}
	ident := player.ActionIdent
	if ident == 0 {
		ident = 10
	}
	idle, supported := DelphiHumanActionIsIdle(ident, player.RushRight, g.humanActionFrame)
	if !supported {
		g.mu.Unlock()
		controller.SetMovementAnimationState(false, 0)
		return
	}
	var dizzyDelay time.Duration
	if idle && ident != 10 && g.humanActionGateRevision != player.ActionRevision {
		switch ident {
		case 6: // SM_RUSH sets the Delphi 300ms dizzy delay.
			dizzyDelay = 300 * time.Millisecond
		case 9: // SM_BACKSTEP applies a one-second recovery delay.
			dizzyDelay = time.Second
		}
		g.humanActionGateRevision = player.ActionRevision
	}
	g.mu.Unlock()
	controller.SetMovementAnimationState(idle, dizzyDelay)
}

// updateHumanActor asynchronously loads the exact Delphi common WIL files
// and prepares the current standing frame. No WIL IO or decode runs in Update.
func (g *Game) updateHumanActor(controller *clientflow.Controller) {
	if controller == nil {
		return
	}
	player := controller.PlayerEntry()
	if player.RecogID == 0 {
		g.mu.Lock()
		g.preparedHumanActor = nil
		g.preparedHumanActionIdent = 0
		g.preparedHumanActionFrame = 0
		g.preparedHumanPlayerX = 0
		g.preparedHumanPlayerY = 0
		g.preparedHumanDirection = 0
		g.humanActorDesiredKey = ""
		g.humanActorLoadedKey = ""
		g.humanActorFailedKey = ""
		g.humanActionIdent = 0
		g.humanActionRevision = 0
		g.humanActionGateRevision = 0
		g.humanActionFrame = 0
		g.humanActionElapsedSeconds = 0
		g.humanActionLastUpdate = time.Time{}
		g.humanDefaultFrame = 0
		g.humanDefaultLastUpdate = time.Time{}
		g.humanDefaultElapsedSeconds = 0
		g.preparedHumanActionIdent = 0
		g.preparedHumanActionFrame = 0
		g.mu.Unlock()
		return
	}
	now := time.Now()
	g.mu.Lock()
	root := g.humanActorResourceRoot
	if root == "" {
		g.mu.Unlock()
		return
	}
	if g.humanActorAssets == nil {
		if g.humanActorInitAttemptedRoot == root && g.humanActorError != "" && now.Before(g.humanActorCommonRetryAfter) {
			g.mu.Unlock()
			return
		}
		if g.humanActorLoadingKey != "" {
			g.mu.Unlock()
			return
		}
		g.humanActorLoadingKey = "common:" + root
		g.mu.Unlock()
		go func() {
			assets, err := gameassets.NewHumanActorAssets(root)
			if err == nil {
				err = assets.LoadCommonLibraries()
			}
			if err != nil && assets != nil {
				assets.Close()
			}
			g.mu.Lock()
			if g.humanActorResourceRoot == root && g.humanActorLoadingKey == "common:"+root {
				g.humanActorLoadingKey = ""
				g.humanActorInitAttemptedRoot = root
				if err != nil {
					g.humanActorError = err.Error()
					g.humanActorCommonRetryAfter = time.Now().Add(2 * time.Second)
				} else {
					g.humanActorAssets = assets
					g.humanActorError = ""
					g.humanActorCommonRetryAfter = time.Time{}
				}
				g.mu.Unlock()
				return
			}
			g.mu.Unlock()
			if assets != nil {
				assets.Close()
			}
		}()
		return
	}
	actionIdent := player.ActionIdent
	if actionIdent == 0 {
		actionIdent = 10 // initial state / SM_ALIVE resolves to SM_TURN
	}
	action, intervalMS, supported := DelphiHumanActionForActorState(actionIdent, player.RushRight)
	if !supported {
		actionIdent = 10
		action, intervalMS = DelphiHumanActionStand, 200
	}
	if g.humanActionRevision != player.ActionRevision || g.humanActionIdent != actionIdent || (actionIdent == 6 && g.humanActionRushRight != player.RushRight) {
		g.humanActionRevision = player.ActionRevision
		g.humanActionIdent = actionIdent
		g.humanActionRushRight = player.RushRight
		g.humanActionFrame = 0
		g.humanActionElapsedSeconds = 0
		g.humanActionLastUpdate = now
		g.humanDefaultFrame = 0
		g.humanDefaultElapsedSeconds = 0
		g.humanDefaultLastUpdate = now
	} else if g.humanActionLastUpdate.IsZero() {
		g.humanActionLastUpdate = now
	} else {
		dtSeconds := now.Sub(g.humanActionLastUpdate).Seconds()
		g.humanActionLastUpdate = now
		if dtSeconds > 0 {
			g.humanActionElapsedSeconds += dtSeconds
			intervalSeconds := float64(intervalMS) / 1000
			steps := int(g.humanActionElapsedSeconds / intervalSeconds)
			if steps > 0 {
				if DelphiHumanActionLoops(actionIdent) {
					g.humanActionFrame = (g.humanActionFrame + steps) % action.Frame
				} else {
					g.humanActionFrame += steps
					if g.humanActionFrame >= action.Frame {
						g.humanActionFrame = action.Frame - 1
					}
				}
				g.humanActionElapsedSeconds -= float64(steps) * intervalSeconds
			}
		}
	}
	currentFrame := g.humanActionFrame
	assets := g.humanActorAssets
	idle, idleSupported := DelphiHumanActionIsIdle(actionIdent, player.RushRight, currentFrame)
	defaultFrame := 0
	if idle && idleSupported && actionIdent != 32 && actionIdent != 34 {
		if g.humanDefaultLastUpdate.IsZero() {
			g.humanDefaultLastUpdate = now
		} else {
			g.humanDefaultElapsedSeconds += now.Sub(g.humanDefaultLastUpdate).Seconds()
			g.humanDefaultLastUpdate = now
			steps := int(g.humanDefaultElapsedSeconds / 0.5)
			if steps > 0 {
				g.humanDefaultFrame = (g.humanDefaultFrame + steps) % DelphiHumanActionStand.Frame
				g.humanDefaultElapsedSeconds -= float64(steps) * 0.5
			}
		}
		defaultFrame = g.humanDefaultFrame
	} else {
		g.humanDefaultFrame = 0
		g.humanDefaultElapsedSeconds = 0
		g.humanDefaultLastUpdate = now
	}
	g.mu.Unlock()

	var frame int
	var ok bool
	if idle && idleSupported && actionIdent != 32 && actionIdent != 34 {
		frame, ok = DelphiHumanDefaultStandFrame(int(player.Direction), defaultFrame)
	} else if actionIdent == 6 {
		frame, ok = DelphiHumanActionFrame(action, int(player.Direction), currentFrame, false, false)
	} else {
		frame, _, ok = DelphiHumanActionFrameForState(actionIdent, int(player.Direction), currentFrame)
	}
	if !ok {
		return
	}
	appearance := HumanActorAppearance{
		Dress: int(player.Dress), Sex: int(player.Sex), Hair: int(player.Hair),
		Weapon: int(player.Weapon), Frame: frame,
	}
	if actionIdent == wire.SMLongHit && player.HitEffectEnabled && player.HitEffectNumber > 0 {
		if effectFrame, valid := DelphiHitEffectFrame(int(player.HitEffectNumber), int(player.Direction), currentFrame); valid {
			appearance.HitEffectNumber = int(player.HitEffectNumber)
			appearance.HitEffectFrame = effectFrame
		}
	}
	key := fmt.Sprintf("%d/%d/%d/%d/%d/%d/%d/%d", player.RecogID, actionIdent, appearance.Dress, appearance.Sex, appearance.Hair, appearance.Weapon, frame, appearance.HitEffectFrame)
	g.mu.Lock()
	g.humanActorDesiredKey = key
	if g.humanActorLoadedKey == key || (g.humanActorFailedKey == key && now.Before(g.humanActorRetryAfter)) || g.humanActorLoadingKey != "" {
		g.mu.Unlock()
		return
	}
	g.humanActorLoadingKey = key
	g.mu.Unlock()
	go func() {
		prepared, err := PrepareHumanActorFromAssets(assets, appearance)
		g.mu.Lock()
		if g.humanActorLoadingKey == key {
			g.humanActorLoadingKey = ""
			if g.humanActorDesiredKey == key {
				if err != nil {
					g.humanActorFailedKey = key
					g.humanActorError = err.Error()
					g.humanActorRetryAfter = time.Now().Add(2 * time.Second)
				} else {
					g.humanActorRetryAfter = time.Time{}
					g.preparedHumanActor = prepared
					g.preparedHumanActionIdent = actionIdent
					g.preparedHumanActionFrame = currentFrame
					g.preparedHumanPlayerX = player.X
					g.preparedHumanPlayerY = player.Y
					g.preparedHumanDirection = player.Direction
					g.humanActorLoadedKey = key
					g.humanActorFailedKey = ""
					g.humanActorError = ""
				}
			}
		}
		g.mu.Unlock()
	}()
}


type remoteHumanPrepareJob struct {
	recogID int32
	state *remoteHumanActorVisual
	key string
	assets *gameassets.HumanActorAssets
	appearance HumanActorAppearance
}

func (g *Game) updateRemoteHumanActors(controller *clientflow.Controller) {
	if controller == nil {
		return
	}
	playerID := controller.PlayerEntry().RecogID
	now := time.Now()
	g.mu.Lock()
	entries := controller.ActorEntriesInto(g.remoteHumanActorEntries[:0])
	g.remoteHumanActorEntries = entries
	g.remoteHumanPrepareJobs = g.remoteHumanPrepareJobs[:0]
	assets := g.humanActorAssets
	if assets == nil {
		g.mu.Unlock()
		return
	}
	if g.remoteHumanActors == nil {
		g.remoteHumanActors = make(map[int32]*remoteHumanActorVisual, len(entries))
	}
	if g.remoteHumanPresent == nil {
		g.remoteHumanPresent = make(map[int32]struct{}, len(entries))
	}
	present := g.remoteHumanPresent
	clear(present)
	for _, entry := range entries {
		// Human actors use the verified common body/hair/weapon libraries.
		// NPCs and monsters have different Delphi classes and resource rules.
		if entry.RecogID == 0 || entry.RecogID == playerID || entry.Race != 0 || !entry.Visible {
			continue
		}
		present[entry.RecogID] = struct{}{}
		state := g.remoteHumanActors[entry.RecogID]
		if state == nil {
			state = &remoteHumanActorVisual{}
			g.remoteHumanActors[entry.RecogID] = state
		}
		state.entry = entry
		actionIdent := entry.ActionIdent
		if actionIdent == 0 || actionIdent == wire.SMAlive {
			actionIdent = wire.SMTurn
		}
		action, intervalMS, supported := DelphiHumanActionForActorState(actionIdent, entry.RushRight)
		if !supported {
			state.desiredKey = ""
			continue
		}
		if state.actionRevision != entry.ActionRevision || state.actionIdent != actionIdent {
			state.actionRevision = entry.ActionRevision
			state.actionIdent = actionIdent
			state.frame = 0
			state.elapsedSeconds = 0
			state.lastUpdate = now
			state.defaultFrame = 0
			state.defaultElapsedSeconds = 0
			state.defaultLastUpdate = now
		} else if state.lastUpdate.IsZero() {
			state.lastUpdate = now
		} else {
			dtSeconds := now.Sub(state.lastUpdate).Seconds()
			state.lastUpdate = now
			if dtSeconds > 0 {
				state.elapsedSeconds += dtSeconds
				intervalSeconds := float64(intervalMS) / 1000
				steps := int(state.elapsedSeconds / intervalSeconds)
				if steps > 0 {
					state.frame += steps
					if state.frame >= action.Frame {
						state.frame = action.Frame - 1
					}
					state.elapsedSeconds -= float64(steps) * intervalSeconds
				}
			}
		}
		idle, idleSupported := DelphiHumanActionIsIdle(actionIdent, entry.RushRight, state.frame)
		var frame int
		var ok bool
		if idle && idleSupported && actionIdent != 32 && actionIdent != 34 {
			if state.defaultLastUpdate.IsZero() {
				state.defaultLastUpdate = now
			} else {
				state.defaultElapsedSeconds += now.Sub(state.defaultLastUpdate).Seconds()
				state.defaultLastUpdate = now
				steps := int(state.defaultElapsedSeconds / 0.5)
				if steps > 0 {
					state.defaultFrame = (state.defaultFrame + steps) % DelphiHumanActionStand.Frame
					state.defaultElapsedSeconds -= float64(steps) * 0.5
				}
			}
			frame, ok = DelphiHumanDefaultStandFrame(int(entry.Direction), state.defaultFrame)
		} else {
			state.defaultFrame = 0
			state.defaultElapsedSeconds = 0
			state.defaultLastUpdate = now
			frame, _, ok = DelphiHumanActionFrameForActorState(actionIdent, entry.RushRight, int(entry.Direction), state.frame)
		}
		if !ok {
			continue
		}
		appearance := HumanActorAppearance{
			Dress: int(entry.Dress), Sex: int(entry.Sex), Hair: int(entry.Hair),
			Weapon: int(entry.Weapon), Frame: frame,
		}
		if actionIdent == wire.SMLongHit && entry.HitEffectEnabled && entry.HitEffectNumber > 0 {
			if effectFrame, valid := DelphiHitEffectFrame(int(entry.HitEffectNumber), int(entry.Direction), state.frame); valid {
				appearance.HitEffectNumber = int(entry.HitEffectNumber)
				appearance.HitEffectFrame = effectFrame
			}
		}
		key := fmt.Sprintf("%d/%d/%d/%d/%d/%d/%d/%d/%d", entry.RecogID, actionIdent, entry.ActionRevision,
			appearance.Dress, appearance.Sex, appearance.Hair, appearance.Weapon, frame, appearance.HitEffectFrame)
		state.desiredKey = key
		if state.loadedKey == key || state.failedKey == key || state.loadingKey == key {
			continue
		}
		state.loadingKey = key
		g.remoteHumanPrepareJobs = append(g.remoteHumanPrepareJobs, remoteHumanPrepareJob{
			recogID: entry.RecogID, state: state, key: key, assets: assets, appearance: appearance,
		})
	}
	for recogID := range g.remoteHumanActors {
		if _, ok := present[recogID]; !ok {
			delete(g.remoteHumanActors, recogID)
		}
	}
	jobs := g.remoteHumanPrepareJobs
	g.mu.Unlock()

	for _, job := range jobs {
		job := job
		go func() {
			prepared, err := PrepareHumanActorFromAssets(job.assets, job.appearance)
			g.mu.Lock()
			state := g.remoteHumanActors[job.recogID]
			if state == job.state && state.loadingKey == job.key {
				state.loadingKey = ""
				if state.desiredKey == job.key {
					if err != nil {
						state.failedKey = job.key
					} else {
						state.prepared = prepared
						state.loadedKey = job.key
						state.failedKey = ""
					}
				}
			}
			g.mu.Unlock()
		}()
	}
}


type remoteNpcPrepareJob struct {
	recogID int32
	state *remoteNpcActorVisual
	key string
	assets *gameassets.NpcActorAssets
	frame int
}

func (g *Game) updateRemoteNpcActors(controller *clientflow.Controller) {
	if controller == nil {
		return
	}
	playerID := controller.PlayerEntry().RecogID
	now := time.Now()
	g.mu.Lock()
	entries := controller.ActorEntriesInto(g.remoteHumanActorEntries[:0])
	g.remoteHumanActorEntries = entries
	hasSupportedNPC := false
	for _, entry := range entries {
		if entry.RecogID == 0 || entry.RecogID == playerID {
			continue
		}
		actionIdent := entry.ActionIdent
		if actionIdent == 0 {
			actionIdent = wire.SMTurn
		}
		if _, _, _, ok := DelphiNpcActorActionFrame(entry.Race, entry.Appearance, actionIdent, int(entry.Direction), 0); ok {
			hasSupportedNPC = true
			break
		}
	}
	if !hasSupportedNPC {
		clear(g.remoteNpcActors)
		g.npcActorError = ""
		g.mu.Unlock()
		return
	}
	root := g.npcActorResourceRoot
	if root == "" {
		g.mu.Unlock()
		return
	}
	if g.npcActorAssets == nil {
		if g.npcActorLoadingKey != "" || (g.npcActorInitAttemptedRoot == root && g.npcActorError != "") {
			g.mu.Unlock()
			return
		}
		g.npcActorLoadingKey = root
		g.mu.Unlock()
		go func() {
			assets, err := gameassets.NewNpcActorAssets(root)
			if err == nil {
				err = assets.Load()
			}
			if err != nil && assets != nil {
				assets.Close()
			}
			g.mu.Lock()
			if g.npcActorResourceRoot == root && g.npcActorLoadingKey == root {
				g.npcActorLoadingKey = ""
				g.npcActorInitAttemptedRoot = root
				if err != nil {
					g.npcActorError = err.Error()
				} else {
					g.npcActorAssets = assets
					g.npcActorError = ""
				}
				g.mu.Unlock()
				return
			}
			g.mu.Unlock()
			if assets != nil {
				assets.Close()
			}
		}()
		return
	}
	if g.remoteNpcActors == nil {
		g.remoteNpcActors = make(map[int32]*remoteNpcActorVisual)
	}
	if g.remoteNpcPresent == nil {
		g.remoteNpcPresent = make(map[int32]struct{}, len(entries))
	}
	present := g.remoteNpcPresent
	clear(present)
	g.remoteNpcPrepareJobs = g.remoteNpcPrepareJobs[:0]
	for _, entry := range entries {
		if entry.RecogID == 0 || entry.RecogID == playerID {
			continue
		}
		actionIdent := entry.ActionIdent
		if actionIdent == 0 {
			actionIdent = wire.SMTurn
		}
		_, actionFrameCount, intervalMS, supported := DelphiNpcActorActionFrame(entry.Race, entry.Appearance, actionIdent, int(entry.Direction), 0)
		if !supported {
			continue
		}
		present[entry.RecogID] = struct{}{}
		state := g.remoteNpcActors[entry.RecogID]
		if state == nil {
			state = &remoteNpcActorVisual{}
			g.remoteNpcActors[entry.RecogID] = state
		}
		state.entry = entry
		if state.actionRevision != entry.ActionRevision {
			state.actionRevision = entry.ActionRevision
			state.actionFrame = 0
			state.actionFrameShown = intervalMS == 0
			state.actionComplete = false
			state.actionElapsedSeconds = 0
			state.actionLastUpdate = now
			state.defaultFrame = 0
			state.elapsedSeconds = 0
			state.lastUpdate = time.Time{}
		} else if intervalMS == 0 {
			if state.actionFrameShown {
				state.actionComplete = true
			} else {
				state.actionFrameShown = true
			}
		} else if !state.actionComplete {
			state.actionElapsedSeconds += now.Sub(state.actionLastUpdate).Seconds()
			state.actionLastUpdate = now
			steps := int(state.actionElapsedSeconds / (float64(intervalMS) / 1000))
			if steps > 0 {
				nextFrame := state.actionFrame + steps
				if nextFrame >= actionFrameCount {
					state.actionFrame = actionFrameCount - 1
					state.actionComplete = true
				} else {
					state.actionFrame = nextFrame
				}
				state.actionElapsedSeconds -= float64(steps) * float64(intervalMS) / 1000
			}
		}
		var frame int
		if state.actionComplete {
			_, standFrameCount, _, standSupported := DelphiNpcActorActionFrame(entry.Race, entry.Appearance, wire.SMTurn, int(entry.Direction), 0)
			if !standSupported || standFrameCount <= 0 {
				continue
			}
			if state.lastUpdate.IsZero() {
				state.lastUpdate = now
			} else {
				state.elapsedSeconds += now.Sub(state.lastUpdate).Seconds()
				state.lastUpdate = now
				steps := int(state.elapsedSeconds / 0.5)
				if steps > 0 {
					state.defaultFrame = (state.defaultFrame + steps) % standFrameCount
					state.elapsedSeconds -= float64(steps) * 0.5
				}
			}
			frame, _, _, supported = DelphiNpcActorActionFrame(entry.Race, entry.Appearance, wire.SMTurn, int(entry.Direction), state.defaultFrame)
		} else {
			frame, _, _, supported = DelphiNpcActorActionFrame(entry.Race, entry.Appearance, actionIdent, int(entry.Direction), state.actionFrame)
		}
		if !supported {
			continue
		}
		key := fmt.Sprintf("%d/%d/%d/%d/%d", entry.RecogID, entry.Appearance, actionIdent, entry.ActionRevision, frame)
		state.desiredKey = key
		if state.loadedKey == key || state.failedKey == key || state.loadingKey == key {
			continue
		}
		state.loadingKey = key
		g.remoteNpcPrepareJobs = append(g.remoteNpcPrepareJobs, remoteNpcPrepareJob{
			recogID: entry.RecogID, state: state, key: key, assets: g.npcActorAssets, frame: frame,
		})
	}
	for recogID := range g.remoteNpcActors {
		if _, ok := present[recogID]; !ok {
			delete(g.remoteNpcActors, recogID)
		}
	}
	jobs := g.remoteNpcPrepareJobs
	g.mu.Unlock()

	for _, job := range jobs {
		job := job
		go func() {
			prepared, err := PrepareNpcActorFromAssets(job.assets, job.frame)
			g.mu.Lock()
			state := g.remoteNpcActors[job.recogID]
			if state == job.state && state.loadingKey == job.key {
				state.loadingKey = ""
				if state.desiredKey == job.key {
					if err != nil {
						state.failedKey = job.key
						g.npcActorError = err.Error()
					} else {
						state.prepared = prepared
						state.loadedKey = job.key
						state.failedKey = ""
						g.npcActorError = ""
					}
				}
			}
			g.mu.Unlock()
		}()
	}
}

type remoteMonsterPrepareJob struct {
	recogID int32
	state *remoteMonsterActorVisual
	key string
	assets *gameassets.MonsterActorAssets
	frame int
}

func (g *Game) updateRemoteMonsterActors(controller *clientflow.Controller) {
	if controller == nil {
		return
	}
	playerID := controller.PlayerEntry().RecogID
	now := time.Now()
	g.mu.Lock()
	entries := controller.ActorEntriesInto(g.remoteHumanActorEntries[:0])
	g.remoteHumanActorEntries = entries
	hasSupportedMonster := false
	for _, entry := range entries {
		if entry.RecogID != 0 && entry.RecogID != playerID &&
			(entry.ActionIdent == 0 || entry.ActionIdent == wire.SMTurn || entry.ActionIdent == wire.SMAlive) {
			if _, ok := DelphiMonsterStandFrame(entry.Race, entry.Appearance, int(entry.Direction), 0); ok {
				hasSupportedMonster = true
				break
			}
		}
	}
	if !hasSupportedMonster {
		clear(g.remoteMonsterActors)
		g.monsterActorError = ""
		g.mu.Unlock()
		return
	}
	root := g.monsterActorResourceRoot
	if root == "" {
		g.mu.Unlock()
		return
	}
	if g.monsterActorAssets == nil {
		if g.monsterActorLoadingKey != "" || (g.monsterActorInitAttemptedRoot == root && g.monsterActorError != "") {
			g.mu.Unlock()
			return
		}
		g.monsterActorLoadingKey = root
		g.mu.Unlock()
		go func() {
			assets, err := gameassets.NewMonsterActorAssets(root)
			if err == nil {
				err = assets.Load()
			}
			if err != nil && assets != nil {
				assets.Close()
			}
			g.mu.Lock()
			if g.monsterActorResourceRoot == root && g.monsterActorLoadingKey == root {
				g.monsterActorLoadingKey = ""
				g.monsterActorInitAttemptedRoot = root
				if err != nil {
					g.monsterActorError = err.Error()
				} else {
					g.monsterActorAssets = assets
					g.monsterActorError = ""
				}
				g.mu.Unlock()
				return
			}
			g.mu.Unlock()
			if assets != nil {
				assets.Close()
			}
		}()
		return
	}
	if g.remoteMonsterActors == nil {
		g.remoteMonsterActors = make(map[int32]*remoteMonsterActorVisual)
	}
	if g.remoteMonsterPresent == nil {
		g.remoteMonsterPresent = make(map[int32]struct{}, len(entries))
	}
	present := g.remoteMonsterPresent
	clear(present)
	g.remoteMonsterPrepareJobs = g.remoteMonsterPrepareJobs[:0]
	for _, entry := range entries {
		if entry.RecogID == 0 || entry.RecogID == playerID {
			continue
		}
		if entry.ActionIdent != 0 && entry.ActionIdent != wire.SMTurn && entry.ActionIdent != wire.SMAlive {
			continue
		}
		frame, supported := DelphiMonsterStandFrame(entry.Race, entry.Appearance, int(entry.Direction), 0)
		if !supported {
			continue
		}
		present[entry.RecogID] = struct{}{}
		state := g.remoteMonsterActors[entry.RecogID]
		if state == nil {
			state = &remoteMonsterActorVisual{}
			g.remoteMonsterActors[entry.RecogID] = state
		}
		state.entry = entry
		if state.actionRevision != entry.ActionRevision {
			state.actionRevision = entry.ActionRevision
			state.actionFrame = 0
			state.actionComplete = false
			state.actionElapsedSeconds = 0
			state.actionLastUpdate = now
			state.defaultFrame = 0
			state.elapsedSeconds = 0
			state.lastUpdate = time.Time{}
		} else if state.actionLastUpdate.IsZero() {
			state.actionLastUpdate = now
		} else {
			state.actionElapsedSeconds += now.Sub(state.actionLastUpdate).Seconds()
			state.actionLastUpdate = now
			steps := int(state.actionElapsedSeconds / 0.2)
			if steps > 0 {
				if !state.actionComplete {
					nextFrame := state.actionFrame + steps
					if nextFrame > 3 {
						state.actionFrame = 3
						state.actionComplete = true
					} else {
						state.actionFrame = nextFrame
					}
				}
				state.actionElapsedSeconds -= float64(steps) * 0.2
			}
		}
		frameIndex := state.actionFrame
		if state.actionComplete {
			if state.lastUpdate.IsZero() {
				state.lastUpdate = now
			} else {
				state.elapsedSeconds += now.Sub(state.lastUpdate).Seconds()
				state.lastUpdate = now
				steps := int(state.elapsedSeconds / 0.5)
				if steps > 0 {
					state.defaultFrame = (state.defaultFrame + steps) % 4
					state.elapsedSeconds -= float64(steps) * 0.5
				}
			}
			frameIndex = state.defaultFrame
		}
		frame, supported = DelphiMonsterStandFrame(entry.Race, entry.Appearance, int(entry.Direction), frameIndex)
		if !supported {
			continue
		}
		key := fmt.Sprintf("%d/%d/%d/%d", entry.RecogID, entry.Appearance, entry.ActionRevision, frame)
		state.desiredKey = key
		if state.loadedKey == key || state.failedKey == key || state.loadingKey == key {
			continue
		}
		state.loadingKey = key
		g.remoteMonsterPrepareJobs = append(g.remoteMonsterPrepareJobs, remoteMonsterPrepareJob{
			recogID: entry.RecogID, state: state, key: key, assets: g.monsterActorAssets, frame: frame,
		})
	}
	for recogID := range g.remoteMonsterActors {
		if _, ok := present[recogID]; !ok {
			delete(g.remoteMonsterActors, recogID)
		}
	}
	jobs := g.remoteMonsterPrepareJobs
	g.mu.Unlock()

	for _, job := range jobs {
		job := job
		go func() {
			prepared, err := PrepareMonsterActorFromAssets(job.assets, job.frame)
			g.mu.Lock()
			state := g.remoteMonsterActors[job.recogID]
			if state == job.state && state.loadingKey == job.key {
				state.loadingKey = ""
				if state.desiredKey == job.key {
					if err != nil {
						state.failedKey = job.key
						g.monsterActorError = err.Error()
					} else {
						state.prepared = prepared
						state.loadedKey = job.key
						state.failedKey = ""
						g.monsterActorError = ""
					}
				}
			}
			g.mu.Unlock()
		}()
	}
}

func (g *Game) updateWorldMap(controller *clientflow.Controller) {
	if controller == nil {
		return
	}
	entry := controller.WorldEntry()
	if entry.MapName == "" {
		return
	}
	player := controller.PlayerEntry()
	if player.RecogID != 0 {
		// The viewport follows the authoritative server position, not only
		// the initial SM_NEWMAP coordinates.
		entry.X, entry.Y = player.X, player.Y
	}
	mapIdentity := strings.TrimSuffix(strings.ToLower(strings.TrimSpace(entry.MapName)), ".map")
	key := fmt.Sprintf("%s/%d/%d", mapIdentity, entry.X, entry.Y)

	g.mu.Lock()
	root := g.worldResourceRoot
	if root == "" || g.worldLoadingKey == key || g.worldLoadedKey == key {
		g.mu.Unlock()
		return
	}
	var world *gameassets.WorldMapAssets
	if g.worldMap != nil && g.worldMap.World != nil && strings.TrimSuffix(strings.ToLower(strings.TrimSpace(g.worldMap.World.Name)), ".map") == mapIdentity {
		world = g.worldMap.World
	}
	g.worldLoadingKey = key
	g.worldMapError = ""
	g.mu.Unlock()

	go func() {
		createdWorld := false
		if world == nil {
			var err error
			world, err = gameassets.LoadWorldMap(root, entry.MapName)
			if err == nil {
				createdWorld = true
			}
			if err != nil {
				g.mu.Lock()
				if g.worldResourceRoot == root && g.worldLoadingKey == key {
					g.worldLoadingKey = ""
					// A failed load must remain retryable for the same map and
					// position; only successful preparation may mark the key loaded.
					g.worldLoadedKey = ""
					g.worldEntry = entry
					g.worldMap = nil
					g.worldMapError = err.Error()
				}
				g.mu.Unlock()
				return
			}
		}
		prepared, err := PrepareWorldMap(world, WorldMapViewForPlayer(entry.X, entry.Y, 0, 0))
		var oldWorld *gameassets.WorldMapAssets
		g.mu.Lock()
		if g.worldResourceRoot == root && g.worldLoadingKey == key {
			if err == nil && g.worldMap != nil && g.worldMap.World != nil && g.worldMap.World != world {
				oldWorld = g.worldMap.World
			}
			g.worldLoadingKey = ""
			g.worldLoadedKey = key
			if err != nil {
				// Do not cache a failed viewport preparation as loaded. The
				// next update may retry after resource files become available.
				g.worldLoadedKey = ""
				if g.worldMap == nil {
					g.worldEntry = entry
				}
				g.worldMapError = err.Error()
			} else {
				g.worldEntry = entry
				g.worldMap = prepared
				g.worldMapError = ""
			}
			g.mu.Unlock()
			if oldWorld != nil {
				oldWorld.Close()
			}
			if err != nil && createdWorld && world != nil {
				world.Close()
			}
			return
		}
		g.mu.Unlock()
		if createdWorld && world != nil {
			world.Close()
		}
	}()
}

// updateServerSelectionTouch consumes Ebitengine's sampled Android touch
// events. Ebitengine reports positions in the game's logical screen coordinate
// space after applying the Layout scaling, so no second viewport transform is
// applied here. Touch releases use the previous tick's final position because
// TouchPosition returns (0,0) after a touch has disappeared.
func (g *Game) updateServerSelectionTouch(controller *clientflow.Controller, assets *gameassets.LoginSceneAssets) {
	if controller == nil || assets == nil || controller.State() != clientflow.StateServerSelection {
		g.pointerCapture.Cancel()
		g.hasActiveTouch = false
		return
	}
	servers := controller.Servers()
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		if g.hasActiveTouch {
			break
		}
		x, y := ebiten.TouchPosition(id)
		targets := serverSelectionHitTargets(assets, servers)
		g.pointerCapture.Begin(targets, image.Pt(x, y))
		g.activeTouch = id
		g.hasActiveTouch = true
	}
	g.releasedTouches = inpututil.AppendJustReleasedTouchIDs(g.releasedTouches[:0])
	for _, id := range g.releasedTouches {
		if !g.hasActiveTouch || id != g.activeTouch {
			continue
		}
		x, y := inpututil.TouchPositionInPreviousTick(id)
		targets := serverSelectionHitTargets(assets, servers)
		activated := g.pointerCapture.End(targets, image.Pt(x, y))
		g.hasActiveTouch = false
		if activated == loginui.EnglishServerCloseButton.Name {
			g.setHostAction("finish-activity")
		}
		if strings.HasPrefix(activated, "server-") {
			index, err := strconv.Atoi(strings.TrimPrefix(activated, "server-"))
			if err == nil && index >= 1 && index <= len(servers) && index <= len(loginui.EnglishServerButtons) {
				// The displayed row is bound to the corresponding server option
				// received from the server, never to a locally invented label.
				_ = controller.SelectServer(servers[index-1].Name)
			}
		}
	}
}

func serverSelectionHitTargets(assets *gameassets.LoginSceneAssets, servers []clientflow.ServerOption) []loginui.HitTarget {
	background, ok := assets.Frame(string(loginui.ServerSelectionBackground.Library), loginui.ServerSelectionBackground.Index)
	if !ok || background.Image == nil {
		return nil
	}
	dialogX := (loginui.ScreenWidth - background.Width) / 2
	dialogY := (loginui.ScreenHeight - background.Height) / 2
	targets := make([]loginui.HitTarget, 0, 1+len(loginui.EnglishServerButtons))
	closeButton := loginui.EnglishServerCloseButton
	if frame, ok := assets.Frame(string(closeButton.Frame.Library), closeButton.Frame.Index); ok && frame.Image != nil {
		targets = append(targets, loginui.HitTarget{
			Name: closeButton.Name, Frame: frame.Image,
			Origin: image.Pt(dialogX+closeButton.Anchor.X, dialogY+closeButton.Anchor.Y),
		})
	}
	count := len(servers)
	if count > len(loginui.EnglishServerButtons) {
		count = len(loginui.EnglishServerButtons)
	}
	for i := 0; i < count; i++ {
		button := loginui.EnglishServerButtons[i]
		y, visible := loginui.EnglishServerButtonY(i, count)
		if !visible {
			continue
		}
		frame, ok := assets.Frame(string(button.Frame.Library), button.Frame.Index)
		if !ok || frame.Image == nil {
			continue
		}
		targets = append(targets, loginui.HitTarget{
			Name: "server-" + strconv.Itoa(i+1), Frame: frame.Image,
			Origin: image.Pt(dialogX+button.Anchor.X, dialogY+y),
		})
	}
	return targets
}

// formatInGameResourceLoadStatus keeps map and local-player asset failures
// visible together. Map loading can fail before the actor renderer is ready;
// hiding the actor error in that state made two independent failures look like
// a single map-only problem on Android.
func formatInGameResourceLoadStatus(mapName, mapErr, actorErr, actorLoadingKey string) string {
	status := "YBMir2 - loading map " + mapName
	if mapErr != "" {
		status = "YBMir2 - map load failed\n" + mapErr
	}
	if actorErr != "" {
		status += "\nhuman actor load failed\n" + actorErr
	} else if actorLoadingKey != "" {
		status += "\nhuman actor loading=" + actorLoadingKey
	}
	return status
}

func (g *Game) Draw(screen *ebiten.Image) {
	screen.Fill(color.RGBA{R: 12, G: 10, B: 8, A: 255})
	g.mu.RLock()
	controller := g.controller
	assets := g.loginAssets
	g.mu.RUnlock()

	state := clientflow.StateConnected
	if controller != nil {
		state = controller.State()
		if state == clientflow.StateInGame {
			if notice, pending := controller.LoginNotice(); pending {
				g.drawLoginNotice(screen, notice)
				return
			}
		}
	}
	if assets != nil {
		switch state {
		case clientflow.StateServerSelection:
			if controller != nil && g.drawServerSelectionScene(screen, assets, controller.Servers()) {
				return
			}
		case clientflow.StateCharacterSelection:
			if g.drawCharacterSelectionScene(screen, assets) {
				if g.characterCreationPending { g.drawCharacterCreationDialog(screen, assets) }
				if g.pendingCharacterDeletion != "" { g.drawCharacterDeleteDialog(screen, assets) }
				if g.pendingCharacterSlotsFull { g.drawCharacterSlotsFullDialog(screen, assets) }
				return
			}
		case clientflow.StateConnected, clientflow.StateAuthenticating, clientflow.StateFailed, clientflow.StateRegisteringAccount, clientflow.StateChangingPassword:
			if g.drawLoginScene(screen, assets) {
				return
			}
		}
		if controller == nil && g.drawLoginScene(screen, assets) {
			return
		}
	}
	if state == clientflow.StateInGame {
		g.mu.RLock()
		prepared,entry,loadErr:=g.worldMap,g.worldEntry,g.worldMapError
		g.mu.RUnlock()
		if prepared!=nil {
			g.mu.RLock()
			actor, actorRenderer, actorErr := g.preparedHumanActor, g.humanActorRenderer, g.humanActorError
			actorLoadingKey, actorDesiredKey, actorFailedKey := g.humanActorLoadingKey, g.humanActorDesiredKey, g.humanActorFailedKey
			npcErr := g.npcActorError
			actionIdent, actionFrame := g.preparedHumanActionIdent, g.preparedHumanActionFrame
			actorPlayerX, actorPlayerY, actorDirection := g.preparedHumanPlayerX, g.preparedHumanPlayerY, g.preparedHumanDirection
			animationCount := g.worldAnimationCount
			g.remoteHumanActorSnapshot = g.remoteHumanActorSnapshot[:0]
			for _, remote := range g.remoteHumanActors {
				if remote != nil && remote.prepared != nil && remote.loadedKey == remote.desiredKey {
					g.remoteHumanActorSnapshot = append(g.remoteHumanActorSnapshot, *remote)
				}
			}
			remoteActors := g.remoteHumanActorSnapshot
			g.remoteNpcActorSnapshot = g.remoteNpcActorSnapshot[:0]
			for _, remote := range g.remoteNpcActors {
				if remote != nil && remote.prepared != nil && remote.loadedKey == remote.desiredKey {
					g.remoteNpcActorSnapshot = append(g.remoteNpcActorSnapshot, *remote)
				}
			}
			remoteNPCs := g.remoteNpcActorSnapshot
			g.remoteMonsterActorSnapshot = g.remoteMonsterActorSnapshot[:0]
			for _, remote := range g.remoteMonsterActors {
				if remote != nil && remote.prepared != nil && remote.loadedKey == remote.desiredKey {
					g.remoteMonsterActorSnapshot = append(g.remoteMonsterActorSnapshot, *remote)
				}
			}
			remoteMonsters := g.remoteMonsterActorSnapshot
			monsterErr := g.monsterActorError
			g.mu.RUnlock()
			actorTileX, actorTileY := actorPlayerX, actorPlayerY
			shiftX, shiftY := 0, 0
			if step, reverse, moving := DelphiHumanMovementStep(actionIdent); moving {
				direction := int(actorDirection)
				if reverse {
					direction = (direction + 4) & 7
				}
				if maxFrames, valid := DelphiHumanMovementFrameCount(actionIdent); valid {
					if offset, ok := DelphiHumanMovementShift(actorPlayerX, actorPlayerY, direction, step, actionFrame, maxFrames); ok {
						actorTileX, actorTileY = offset.TileX, offset.TileY
						shiftX, shiftY = offset.ShiftX, offset.ShiftY
					}
				}
			}
			// Delphi scrolls the map surface by the local actor's movement
			// shift while cancelling that shift in the actor's own draw origin.
			view := WorldMapViewForPlayer(entry.X, entry.Y, shiftX, shiftY)
			var mainPalette *gameassets.SceneFrame
			if assets != nil {
				mainPalette, _ = assets.Frame("Prguse", 50)
			}
			if mainPalette != nil {
				// PlayScn clears m_ObjSurface with palette index 0 before
				// composing the map. Match that destination color on screen.
				zero := mainPalette.Palette[0]
				screen.Fill(color.RGBA{R: zero.R, G: zero.G, B: zero.B, A: 255})
			}
			if err := g.worldMapRenderer.DrawBaseLayers(screen, prepared, view, mainPalette); err != nil {
				ebitenutil.DebugPrint(screen, "YBMir2 - "+err.Error())
				return
			}
			var actorDrawError error
			actorDraws := g.worldActorDraws[:0]
			if cap(actorDraws) < len(remoteActors)+len(remoteNPCs)+len(remoteMonsters)+1 {
				actorDraws = make([]WorldActorDraw, 0, len(remoteActors)+len(remoteNPCs)+1)
			}
			actorOrigin := func() (int, int) {
				return DelphiHumanActorScreenOrigin(actorTileX, actorTileY, view)
			}
			if actor != nil && actorRenderer != nil && controller != nil {
				localDraw := func() {
					actorX, actorY := actorOrigin()
					actorDrawError = actorRenderer.DrawHumanActor(screen, actor, actorX, actorY, shiftX, shiftY)
				}
				localDrawIndexed := func() bool {
					surface := g.worldMapRenderer.IndexedSurface()
					if surface == nil {
						return true
					}
					actorX, actorY := actorOrigin()
					return actorRenderer.DrawHumanActorIndexed(surface, actor, actorX, actorY, shiftX, shiftY)
				}
				actorDraws = append(actorDraws, WorldActorDraw{
					Row: actorTileY, Order: 0, Draw: localDraw,
					DrawIndexed: localDrawIndexed, FocusOverlay: true,
				})
			}
			for _, remote := range remoteActors {
				entry := remote.entry
				remoteTileX, remoteTileY := entry.X, entry.Y
				remoteShiftX, remoteShiftY := 0, 0
				if entry.HasMovementOrigin {
					if step, reverse, moving := DelphiHumanMovementStep(remote.actionIdent); moving {
						direction := int(entry.Direction)
						if reverse {
							direction = (direction + 4) & 7
						}
						if maxFrames, valid := DelphiHumanMovementFrameCount(remote.actionIdent); valid {
							if offset, ok := DelphiHumanMovementShift(entry.X, entry.Y, direction, step, remote.frame, maxFrames); ok {
								remoteTileX, remoteTileY = offset.TileX, offset.TileY
								remoteShiftX, remoteShiftY = offset.ShiftX, offset.ShiftY
							}
						}
					}
				}
				preparedActor := remote.prepared
				drawRemote := func() {
					remoteX, remoteY := DelphiHumanActorScreenOrigin(remoteTileX, remoteTileY, view)
					if err := actorRenderer.DrawHumanActor(screen, preparedActor, remoteX, remoteY, remoteShiftX, remoteShiftY); err != nil {
						actorDrawError = err
					}
				}
				drawRemoteIndexed := func() bool {
					surface := g.worldMapRenderer.IndexedSurface()
					if surface == nil {
						return true
					}
					remoteX, remoteY := DelphiHumanActorScreenOrigin(remoteTileX, remoteTileY, view)
					return actorRenderer.DrawHumanActorIndexed(surface, preparedActor, remoteX, remoteY, remoteShiftX, remoteShiftY)
				}
				actorDraws = append(actorDraws, WorldActorDraw{
					Row: remoteTileY, Order: entry.Sequence,
					Draw: drawRemote, DrawIndexed: drawRemoteIndexed,
				})
			}
			for _, remoteNPC := range remoteNPCs {
				entry := remoteNPC.entry
				preparedNPC := remoteNPC.prepared
				npcX, npcY := DelphiHumanActorScreenOrigin(entry.X, entry.Y, view)
				drawNPC := func() {
					if err := actorRenderer.DrawHumanActor(screen, preparedNPC, npcX, npcY, 0, 0); err != nil {
						actorDrawError = err
					}
				}
				drawNPCIndexed := func() bool {
					surface := g.worldMapRenderer.IndexedSurface()
					if surface == nil {
						return true
					}
					return actorRenderer.DrawHumanActorIndexed(surface, preparedNPC, npcX, npcY, 0, 0)
				}
				actorDraws = append(actorDraws, WorldActorDraw{
					Row: entry.Y, Order: entry.Sequence,
					Draw: drawNPC, DrawIndexed: drawNPCIndexed,
				})
			}
			for _, remoteMonster := range remoteMonsters {
				entry := remoteMonster.entry
				preparedMonster := remoteMonster.prepared
				monsterX, monsterY := DelphiHumanActorScreenOrigin(entry.X, entry.Y, view)
				drawMonster := func() {
					if err := actorRenderer.DrawHumanActor(screen, preparedMonster, monsterX, monsterY, 0, 0); err != nil {
						actorDrawError = err
					}
				}
				drawMonsterIndexed := func() bool {
					surface := g.worldMapRenderer.IndexedSurface()
					if surface == nil {
						return true
					}
					return actorRenderer.DrawHumanActorIndexed(surface, preparedMonster, monsterX, monsterY, 0, 0)
				}
				actorDraws = append(actorDraws, WorldActorDraw{
					Row: entry.Y, Order: entry.Sequence,
					Draw: drawMonster, DrawIndexed: drawMonsterIndexed,
				})
			}
			SortWorldActorDraws(actorDraws)
			g.worldActorDraws = actorDraws
			if err := g.worldMapRenderer.DrawFrontLayersWithActors(screen, prepared, view, actorDraws, animationCount); err != nil {
				ebitenutil.DebugPrint(screen, "YBMir2 - "+err.Error())
				return
			}
			if actorDrawError != nil {
				ebitenutil.DebugPrint(screen, "YBMir2 - "+actorDrawError.Error())
			} else if actorErr != "" {
				ebitenutil.DebugPrint(screen, "YBMir2 - human actor load failed: "+actorErr)
			} else if actor == nil && controller != nil {
				player := controller.PlayerEntry()
				status := fmt.Sprintf("YBMir2 - local actor pending: id=%d tile=(%d,%d) dir=%d sex=%d dress=%d hair=%d weapon=%d race=%d feature=%d action=%d", player.RecogID, player.X, player.Y, player.Direction, player.Sex, player.Dress, player.Hair, player.Weapon, player.Race, player.Feature, player.ActionIdent)
				if actorLoadingKey != "" {
					status += "\nloading=" + actorLoadingKey
				} else if actorFailedKey != "" {
					status += "\nfailed=" + actorFailedKey
				} else if actorDesiredKey != "" {
					status += "\nwaiting=" + actorDesiredKey
				} else {
					status += "\nactor preparation has not started; check player identity and resource root"
				}
				ebitenutil.DebugPrint(screen, status)
			} else if npcErr != "" {
				ebitenutil.DebugPrint(screen, "YBMir2 - NPC actor load failed: "+npcErr)
			} else if monsterErr != "" {
				ebitenutil.DebugPrint(screen, "YBMir2 - monster actor load failed: "+monsterErr)
			}
			g.drawMobileHUD(screen)
			return
		}
		g.worldMapRenderer.Close()
		g.mu.RLock()
		actorErr := g.humanActorError
		actorLoadingKey := g.humanActorLoadingKey
		g.mu.RUnlock()
		ebitenutil.DebugPrint(screen, formatInGameResourceLoadStatus(entry.MapName, loadErr, actorErr, actorLoadingKey))
		g.drawMobileHUD(screen)
		return
	}
	if controller == nil {
		ebitenutil.DebugPrint(screen, "YBMir2 - original login resources not loaded")
		return
	}
	status := fmt.Sprintf("YBMir2 - %s", state)
	if err := controller.LastError(); err != nil {
		status += "\n" + err.Error()
	}
	ebitenutil.DebugPrint(screen, status)
}

// updateLoginNoticeTouch mirrors Delphi's modal DMessageDlg([mbOk]):
// gameplay input remains blocked until the user presses the visible OK control.
func (g *Game) updateLoginNoticeTouch(controller *clientflow.Controller) {
	if g == nil || controller == nil { return }
	bounds := image.Rect(0, 0, LogicalWidth, LogicalHeight)
	okRect := loginNoticeOKRect(bounds)
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		x, y := ebiten.TouchPosition(id)
		if image.Pt(x, y).In(okRect) { _ = controller.AcknowledgeLoginNotice(); return }
	}
	if inpututil.IsMouseButtonJustPressed(ebiten.MouseButtonLeft) {
		x, y := ebiten.CursorPosition()
		if image.Pt(x, y).In(okRect) { _ = controller.AcknowledgeLoginNotice() }
	}
}

func loginNoticeOKRect(bounds image.Rectangle) image.Rectangle {
	cx, cy := bounds.Dx()/2, bounds.Dy()/2
	return image.Rect(cx-58, cy+105, cx+58, cy+143)
}

func (g *Game) drawLoginNotice(screen *ebiten.Image, notice string) {
	if screen == nil { return }
	bounds := screen.Bounds()
	panel := image.Rect(bounds.Min.X+32, bounds.Min.Y+28, bounds.Max.X-32, bounds.Max.Y-28)
	vector.DrawFilledRect(screen, float32(panel.Min.X), float32(panel.Min.Y), float32(panel.Dx()), float32(panel.Dy()), color.RGBA{R: 20, G: 18, B: 16, A: 245}, false)
	vector.StrokeRect(screen, float32(panel.Min.X), float32(panel.Min.Y), float32(panel.Dx()), float32(panel.Dy()), 2, color.RGBA{R: 190, G: 165, B: 112, A: 255}, false)
	lines := wrapLoginNotice(notice, 55)
	for i, line := range lines {
		y := panel.Min.Y + 20 + i*16
		if y+12 >= panel.Max.Y-58 { break }
		if g != nil && g.sceneText != nil && g.sceneText.normalFace != nil {
			g.sceneText.drawOutlinedText(screen, line, float64(panel.Min.X+16), float64(y), g.sceneText.normalFace, color.White, false)
		} else {
			ebitenutil.DebugPrintAt(screen, line, panel.Min.X+16, y)
		}
	}
	ok := loginNoticeOKRect(bounds)
	vector.DrawFilledRect(screen, float32(ok.Min.X), float32(ok.Min.Y), float32(ok.Dx()), float32(ok.Dy()), color.RGBA{R: 92, G: 70, B: 42, A: 255}, false)
	vector.StrokeRect(screen, float32(ok.Min.X), float32(ok.Min.Y), float32(ok.Dx()), float32(ok.Dy()), 1, color.RGBA{R: 220, G: 195, B: 140, A: 255}, false)
	if g != nil { g.drawServerButtonText(screen, "确定", ok.Min.X, ok.Min.Y, ok.Dx(), ok.Dy()) } else { ebitenutil.DebugPrintAt(screen, "OK", ok.Min.X+49, ok.Min.Y+13) }
}

func wrapLoginNotice(value string, limit int) []string {
	if limit < 1 { return []string{value} }
	var lines []string
	for _, paragraph := range strings.Split(value, "\n") {
		runes := []rune(paragraph)
		for len(runes) > limit {
			cut := limit
			for cut > 0 && runes[cut] != ' ' { cut-- }
			if cut == 0 { cut = limit }
			lines = append(lines, string(runes[:cut]))
			runes = runes[cut:]
			for len(runes) > 0 && runes[0] == ' ' { runes = runes[1:] }
		}
		lines = append(lines, string(runes))
	}
	return lines
}

// drawLoginScene follows IntroScn.TLoginScene.PlayScene and TDControl.DirectPaint:
// the 800x600 background is drawn at the scene origin; dialog and child controls
// use top-left coordinates with dimensions taken from their WIL frames.
func (g *Game) drawLoginScene(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) bool {
	background, ok := assets.Frame(string(loginui.LoginBackground.DefaultFrame.Library), loginui.LoginBackground.DefaultFrame.Index)
	if !ok || background.Image == nil {
		return false
	}
	if !g.drawSourceFrame(screen, assets, background.Library, background.Index, 0, 0) {
		return false
	}
	g.mu.RLock()
	panel := g.loginPanel
	g.mu.RUnlock()
	if panel == "register" {
		return g.drawNewAccountDialog(screen, assets)
	}
	if panel == "change-password" {
		return g.drawChangePasswordDialog(screen, assets)
	}
	dialog, ok := assets.Frame(string(loginui.MainImages), 60)
	if !ok || dialog.Image == nil {
		return false
	}
	dialogX := (loginui.ScreenWidth - dialog.Width) / 2
	dialogY := (loginui.ScreenHeight - dialog.Height) / 2
	if !g.drawSourceFrame(screen, assets, string(loginui.MainImages), 60, dialogX, dialogY) {
		return false
	}
	for _, button := range loginui.LoginButtons {
		x := dialogX + button.Anchor.X
		y := dialogY + button.Anchor.Y
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index, x, y) {
			return false
		}
	}
	g.mu.RLock()
	account, password := g.account, g.password
	g.mu.RUnlock()
	for _, field := range loginui.LoginFields {
		value := account
		if field.Name == "password" {
			value = strings.Repeat(string(field.PasswordMask), len([]rune(password)))
		}
		left := loginui.ScreenWidth/2 + field.CenterOffsetX
		top := loginui.ScreenHeight/2 + field.CenterOffsetY
		g.drawDelphiEditField(screen, value, left, top, field.Width, field.Height)
	}
	return true
}


func (g *Game) updateLoginTouch(controller *clientflow.Controller, assets *gameassets.LoginSceneAssets) {
	if controller == nil || assets == nil {
		g.pointerCapture.Cancel()
		g.hasActiveTouch = false
		return
	}
	g.mu.RLock()
	panel := g.loginPanel
	g.mu.RUnlock()
	var targets []loginui.HitTarget
	if panel == "register" {
		targets = newAccountHitTargets(assets)
	} else if panel == "change-password" {
		targets = changePasswordHitTargets(assets)
	} else {
		dialog, ok := assets.Frame(string(loginui.MainImages), 60)
		if !ok || dialog.Image == nil {
			return
		}
		dialogX := (loginui.ScreenWidth - dialog.Width) / 2
		dialogY := (loginui.ScreenHeight - dialog.Height) / 2
		targets = make([]loginui.HitTarget, 0, len(loginui.LoginButtons))
		for _, button := range loginui.LoginButtons {
			frame, exists := assets.Frame(string(button.Frame.Library), button.Frame.Index)
			if !exists || frame.Image == nil { continue }
			targets = append(targets, loginui.HitTarget{
				Name: button.Name, Frame: frame.Image,
				Origin: image.Pt(dialogX+button.Anchor.X, dialogY+button.Anchor.Y),
			})
		}
		targets = append(targets, loginFieldHitTargets()...)
	}
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		if g.hasActiveTouch { break }
		x, y := ebiten.TouchPosition(id)
		g.pointerCapture.Begin(targets, image.Pt(x, y))
		g.activeTouch, g.hasActiveTouch = id, true
	}
	g.releasedTouches = inpututil.AppendJustReleasedTouchIDs(g.releasedTouches[:0])
	for _, id := range g.releasedTouches {
		if !g.hasActiveTouch || id != g.activeTouch { continue }
		x, y := inpututil.TouchPositionInPreviousTick(id)
		activated := g.pointerCapture.End(targets, image.Pt(x, y))
		g.hasActiveTouch = false
		if panel == "change-password" {
			switch activated {
			case "confirm":
				g.mu.RLock()
				form := g.changePasswordForm
				g.mu.RUnlock()
				if err := controller.ChangePassword(form.Account, form.CurrentPassword, form.NewPassword, form.ConfirmPassword); err == nil {
					g.mu.Lock()
					g.passwordChangePending = true
					g.mu.Unlock()
				}
			case "cancel":
				g.mu.Lock()
				g.loginPanel = "login"
				g.mu.Unlock()
			default:
				if strings.HasPrefix(activated, "change-password-field-") {
					g.requestChangePasswordEdit(strings.TrimPrefix(activated, "change-password-field-"))
				}
			}
			continue
		}
		if panel == "register" {
			switch activated {
			case "submit":
				g.mu.RLock()
				registration := g.registration
				g.mu.RUnlock()
				if err := controller.RegisterAccount(registration); err == nil {
					g.mu.Lock()
					g.registrationPending = true
					g.mu.Unlock()
				}
			case "cancel", "close":
				g.mu.Lock()
				g.loginPanel = "login"
				g.mu.Unlock()
			default:
				if strings.HasPrefix(activated, "registration-field-") {
					g.requestRegistrationEdit(strings.TrimPrefix(activated, "registration-field-"))
				}
			}
			continue
		}
		switch activated {
		case "new-account":
			g.mu.Lock()
			g.registration = clientnet.AccountRegistration{}
			g.loginPanel = "register"
			g.mu.Unlock()
		case "change-password":
			g.mu.Lock()
			g.changePasswordForm = struct { Account, CurrentPassword, NewPassword, ConfirmPassword string }{}
			g.loginPanel = "change-password"
			g.mu.Unlock()
		case "field-account":
			g.requestLoginEdit("account")
		case "field-password":
			g.requestLoginEdit("password")
		case "submit":
			g.mu.RLock()
			account, password := g.account, g.password
			g.mu.RUnlock()
			if account != "" && password != "" {
				_ = controller.Login(account, password)
			} else if account == "" {
				g.setHostAction("edit-account")
			} else {
				g.setHostAction("edit-password")
			}
		case "close":
			g.setHostAction("finish-activity")
		}
	}
}

// drawDelphiEditField mirrors the native Delphi TEdit controls: black fill,
// borderless rectangle, white 9pt text, and source-declared geometry.
func (g *Game) drawDelphiEditField(screen *ebiten.Image, value string, x, y, width, height int) {
	vector.DrawFilledRect(screen, float32(x), float32(y), float32(width), float32(height), color.Black, false)
	if value != "" && g.sceneText != nil && g.sceneText.normalFace != nil {
		g.sceneText.drawAt(screen, value, float64(x+2), float64(y+1), g.sceneText.normalFace, color.White)
	}
}

// drawNewAccountDialog renders the original WMainImages[63] panel and
// source-positioned TEdit controls. No replacement artwork is introduced.
func (g *Game) drawNewAccountDialog(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) bool {
	background := loginui.NewAccountDialog.Background
	frame, ok := assets.Frame(string(background.Library), background.Index)
	if !ok || frame.Image == nil { return false }
	originX, originY := loginui.ScreenWidth/2-320, loginui.ScreenHeight/2-237
	if !g.drawSourceFrame(screen, assets, string(background.Library), background.Index, originX, originY) { return false }
	for _, button := range loginui.NewAccountDialog.Buttons {
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index,
			originX+button.Anchor.X, originY+button.Anchor.Y) { return false }
	}
	g.mu.RLock()
	reg := g.registration
	g.mu.RUnlock()
	for _, field := range loginui.NewAccountFields {
		value := registrationFieldValue(reg, field.Name)
		if field.PasswordMask != 0 && value != "" { value = strings.Repeat(string(field.PasswordMask), len([]rune(value))) }
		g.drawDelphiEditField(screen, value, originX+field.X, originY+field.Y, field.Width, field.Height)
	}
	return true
}

func newAccountHitTargets(assets *gameassets.LoginSceneAssets) []loginui.HitTarget {
	originX, originY := loginui.ScreenWidth/2-320, loginui.ScreenHeight/2-237
	targets := make([]loginui.HitTarget, 0, len(loginui.NewAccountDialog.Buttons)+len(loginui.NewAccountFields))
	for _, button := range loginui.NewAccountDialog.Buttons {
		frame, ok := assets.Frame(string(button.Frame.Library), button.Frame.Index)
		if !ok || frame.Image == nil { continue }
		targets = append(targets, loginui.HitTarget{Name:button.Name, Frame:frame.Image,
			Origin:image.Pt(originX+button.Anchor.X, originY+button.Anchor.Y)})
	}
	for _, field := range loginui.NewAccountFields {
		targets = append(targets, loginui.HitTarget{
			Name:"registration-field-"+field.Name,
			Frame:opaqueRect{rect:image.Rect(0,0,field.Width,field.Height)},
			Origin:image.Pt(originX+field.X,originY+field.Y),
		})
	}
	return targets
}

func registrationFieldValue(reg clientnet.AccountRegistration, field string) string {
	switch field {
	case "account": return reg.Account
	case "password": return reg.Password
	case "confirm-password": return reg.ConfirmPassword
	case "user-name": return reg.UserName
	case "ss-no": return reg.SSNo
	case "birthday": return reg.BirthDay
	case "quiz-1": return reg.Quiz
	case "answer-1": return reg.Answer
	case "quiz-2": return reg.Quiz2
	case "answer-2": return reg.Answer2
	case "phone": return reg.Phone
	case "mobile-phone": return reg.MobilePhone
	case "email": return reg.Email
	default: return ""
	}
}

// SetRegistrationField accepts only source-declared Delphi edit controls.
func (g *Game) SetRegistrationField(field, value string) {
	g.mu.Lock()
	defer g.mu.Unlock()
	maxLength := 0
	for _, item := range loginui.NewAccountFields {
		if item.Name == field { maxLength = item.MaxLength; break }
	}
	if maxLength == 0 { return }
	runes := []rune(value)
	if len(runes) > maxLength { value = string(runes[:maxLength]) }
	switch field {
	case "account": g.registration.Account = value
	case "password": g.registration.Password = value
	case "confirm-password": g.registration.ConfirmPassword = value
	case "user-name": g.registration.UserName = value
	case "ss-no": g.registration.SSNo = value
	case "birthday": g.registration.BirthDay = value
	case "quiz-1": g.registration.Quiz = value
	case "answer-1": g.registration.Answer = value
	case "quiz-2": g.registration.Quiz2 = value
	case "answer-2": g.registration.Answer2 = value
	case "phone": g.registration.Phone = value
	case "mobile-phone": g.registration.MobilePhone = value
	case "email": g.registration.Email = value
	}
}

// drawChangePasswordDialog uses the original WMainImages[50] dialog and
// source-created TEdit positions from IntroScn.TLoginScene.Create.
func (g *Game) drawChangePasswordDialog(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) bool {
	background := loginui.ChangePasswordDialog.Background
	frame, ok := assets.Frame(string(background.Library), background.Index)
	if !ok || frame.Image == nil { return false }
	originX, originY := loginui.ScreenWidth/2-210, loginui.ScreenHeight/2-150
	if !g.drawSourceFrame(screen, assets, string(background.Library), background.Index, originX, originY) { return false }
	for _, button := range loginui.ChangePasswordDialog.Buttons {
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index,
			originX+button.Anchor.X, originY+button.Anchor.Y) { return false }
	}
	g.mu.RLock()
	form := g.changePasswordForm
	g.mu.RUnlock()
	for _, field := range loginui.ChangePasswordFields {
		value := changePasswordFieldValue(form, field.Name)
		if field.PasswordMask != 0 && value != "" { value = strings.Repeat(string(field.PasswordMask), len([]rune(value))) }
		g.drawDelphiEditField(screen, value, originX+field.X, originY+field.Y, field.Width, field.Height)
	}
	return true
}

func changePasswordHitTargets(assets *gameassets.LoginSceneAssets) []loginui.HitTarget {
	originX, originY := loginui.ScreenWidth/2-210, loginui.ScreenHeight/2-150
	targets := make([]loginui.HitTarget, 0, len(loginui.ChangePasswordDialog.Buttons)+len(loginui.ChangePasswordFields))
	for _, button := range loginui.ChangePasswordDialog.Buttons {
		frame, ok := assets.Frame(string(button.Frame.Library), button.Frame.Index)
		if !ok || frame.Image == nil { continue }
		targets = append(targets, loginui.HitTarget{Name:button.Name, Frame:frame.Image,
			Origin:image.Pt(originX+button.Anchor.X, originY+button.Anchor.Y)})
	}
	for _, field := range loginui.ChangePasswordFields {
		targets = append(targets, loginui.HitTarget{Name:"change-password-field-"+field.Name,
			Frame:opaqueRect{rect:image.Rect(0,0,field.Width,field.Height)},
			Origin:image.Pt(originX+field.X,originY+field.Y)})
	}
	return targets
}

func changePasswordFieldValue(form struct { Account, CurrentPassword, NewPassword, ConfirmPassword string }, field string) string {
	switch field {
	case "account": return form.Account
	case "current-password": return form.CurrentPassword
	case "new-password": return form.NewPassword
	case "confirm-password": return form.ConfirmPassword
	default: return ""
	}
}

// SetChangePasswordField accepts only the four Delphi source-declared edits.
func (g *Game) SetChangePasswordField(field, value string) {
	g.mu.Lock()
	defer g.mu.Unlock()
	maxLength := 0
	for _, item := range loginui.ChangePasswordFields {
		if item.Name == field { maxLength = item.MaxLength; break }
	}
	if maxLength == 0 { return }
	runes := []rune(value)
	if len(runes) > maxLength { value = string(runes[:maxLength]) }
	switch field {
	case "account": g.changePasswordForm.Account = value
	case "current-password": g.changePasswordForm.CurrentPassword = value
	case "new-password": g.changePasswordForm.NewPassword = value
	case "confirm-password": g.changePasswordForm.ConfirmPassword = value
	}
}

// sourceEditAction carries the exact Delphi TEdit bounds and current value
// to the Android IME bridge. The host input is invisible; the game continues
// drawing the original text field and glyphs without adding replacement UI.
func sourceEditAction(scope, field string, left, top, width, height, maxLength int, password bool, value string) string {
	mask := "0"
	if password { mask = "1" }
	encoded := base64.RawURLEncoding.EncodeToString([]byte(value))
	if encoded == "" { encoded = "-" }
	return fmt.Sprintf("edit-field:%s:%s:%d:%d:%d:%d:%d:%s:%s", scope, field, left, top, width, height, maxLength, mask, encoded)
}

func (g *Game) requestLoginEdit(fieldName string) {
	for _, field := range loginui.LoginFields {
		if field.Name != fieldName { continue }
		g.mu.RLock()
		value := g.account
		if field.Name == "password" { value = g.password }
		g.mu.RUnlock()
		g.setHostAction(sourceEditAction("login", field.Name,
			loginui.ScreenWidth/2+field.CenterOffsetX, loginui.ScreenHeight/2+field.CenterOffsetY,
			field.Width, field.Height, field.MaxLength, field.PasswordMask != 0, value))
		return
	}
}

func (g *Game) requestRegistrationEdit(fieldName string) {
	originX, originY := loginui.ScreenWidth/2-320, loginui.ScreenHeight/2-237
	g.mu.RLock()
	reg := g.registration
	g.mu.RUnlock()
	for _, field := range loginui.NewAccountFields {
		if field.Name != fieldName { continue }
		g.setHostAction(sourceEditAction("registration", field.Name,
			originX+field.X, originY+field.Y, field.Width, field.Height,
			field.MaxLength, field.PasswordMask != 0, registrationFieldValue(reg, field.Name)))
		return
	}
}

func (g *Game) requestChangePasswordEdit(fieldName string) {
	originX, originY := loginui.ScreenWidth/2-210, loginui.ScreenHeight/2-150
	g.mu.RLock()
	form := g.changePasswordForm
	g.mu.RUnlock()
	for _, field := range loginui.ChangePasswordFields {
		if field.Name != fieldName { continue }
		g.setHostAction(sourceEditAction("change-password", field.Name,
			originX+field.X, originY+field.Y, field.Width, field.Height,
			field.MaxLength, field.PasswordMask != 0, changePasswordFieldValue(form, field.Name)))
		return
	}
}

// SetSourceEditField updates only a TEdit declared by the pinned Delphi scene.
func (g *Game) SetSourceEditField(scope, field, value string) {
	switch scope {
	case "login":
		g.SetLoginField(field, value)
	case "registration":
		g.SetRegistrationField(field, value)
	case "change-password":
		g.SetChangePasswordField(field, value)
	case "character-create":
		if field == "name" { g.SetCharacterName(value) }
	}
}

// loginFieldHitTargets maps Delphi TEdit Left/Top directly from the
// source offsets. These are rectangular text controls (not WIL sprites), so
// their source-defined width and height form the hit area; offsets are not
// interpreted as center coordinates.
func loginFieldHitTargets() []loginui.HitTarget {
	targets := make([]loginui.HitTarget, 0, len(loginui.LoginFields))
	for _, field := range loginui.LoginFields {
		left := loginui.ScreenWidth/2 + field.CenterOffsetX
		top := loginui.ScreenHeight/2 + field.CenterOffsetY
		targets = append(targets, loginui.HitTarget{
			Name: "field-" + field.Name,
			Frame: opaqueRect{rect: image.Rect(0, 0, field.Width, field.Height)},
			Origin: image.Pt(left, top),
		})
	}
	return targets
}

type opaqueRect struct { rect image.Rectangle }

func (r opaqueRect) ColorModel() color.Model { return color.AlphaModel }
func (r opaqueRect) Bounds() image.Rectangle { return r.rect }
func (r opaqueRect) At(x, y int) color.Color {
	if image.Pt(x, y).In(r.rect) { return color.Alpha{A: 255} }
	return color.Alpha{}
}

func (g *Game) setHostAction(action string) {
	g.mu.Lock()
	g.pendingHostAction = action
	g.mu.Unlock()
}

// SetLoginField updates one credential value supplied by the Android IME dialog.
func (g *Game) SetLoginField(field, value string) {
	g.mu.Lock()
	defer g.mu.Unlock()
	switch field {
	case "account":
		if len([]rune(value)) > loginui.LoginFields[0].MaxLength {
			value = string([]rune(value)[:loginui.LoginFields[0].MaxLength])
		}
		g.account = value
	case "password":
		if len([]rune(value)) > loginui.LoginFields[1].MaxLength {
			value = string([]rune(value)[:loginui.LoginFields[1].MaxLength])
		}
		g.password = value
	}
}

// updateCharacterSelectionTouch mirrors the original two-slot selection flow.
// Slot taps drive the original freeze/unfreeze animation; Start submits
// SelectCharacter and Delete opens the irreversible confirmation only after
// the selected character has completed its unfreezing transition.
func (g *Game) updateCharacterSelectionTouch(controller *clientflow.Controller, assets *gameassets.LoginSceneAssets) {
	if controller == nil || assets == nil || controller.State() != clientflow.StateCharacterSelection {
		g.pointerCapture.Cancel()
		g.hasActiveTouch = false
		return
	}
	slots := controller.Characters()
	selectedStillValid := false
	for _, slot := range slots {
		if slot.Valid && slot.Name == g.selectedCharacter {
			selectedStillValid = true
			break
		}
	}
	if !selectedStillValid {
		g.selectedCharacter = ""
	}
	if g.selectedCharacter == "" {
		for _, slot := range slots {
			if slot.Valid && slot.Selected {
				g.selectedCharacter = slot.Name
				break
			}
		}
		if g.selectedCharacter == "" {
			for _, slot := range slots {
				if slot.Valid { g.selectedCharacter = slot.Name; break }
			}
		}
	}
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		if g.hasActiveTouch { break }
		x, y := ebiten.TouchPosition(id)
		g.pointerCapture.Begin(characterSelectionHitTargets(assets), image.Pt(x, y))
		g.activeTouch, g.hasActiveTouch = id, true
	}
	g.releasedTouches = inpututil.AppendJustReleasedTouchIDs(g.releasedTouches[:0])
	for _, id := range g.releasedTouches {
		if !g.hasActiveTouch || id != g.activeTouch { continue }
		x, y := inpututil.TouchPositionInPreviousTick(id)
		activated := g.pointerCapture.End(characterSelectionHitTargets(assets), image.Pt(x, y))
		g.hasActiveTouch = false
		switch activated {
		case "exit":
			// The Delphi character-selection exit control returns to the login
			// scene. Recreate only the client session; keep the embedded server
			// alive so the user can sign in again without restarting the APK.
			g.setHostAction("return-login")
		case "select-left":
			if slots[0].Valid { g.selectCharacterVisual(0, slots[0].Name, time.Now()) }
		case "select-right":
			if slots[1].Valid { g.selectCharacterVisual(1, slots[1].Name, time.Now()) }
		case "new-character":
			g.beginCharacterCreation(controller, assets)
		case "delete-character":
			g.requestSelectedCharacterDeletion()
		case "start":
			name := g.selectedCharacter
			if name == "" {
				for _, slot := range slots { if slot.Valid && slot.Selected { name = slot.Name; break } }
			}
			if name != "" { _ = controller.SelectCharacter(name) }
		}
	}
}

func (g *Game) updateCharacterVisuals(slots [2]clientflow.CharacterSlot, now time.Time) {
	for i, slot := range slots {
		visual := &g.characterVisuals[i]
		if !slot.Valid { *visual = characterVisualState{}; continue }
		if !visual.valid || visual.name != slot.Name {
			*visual = characterVisualState{name: slot.Name, valid: true, freezeState: i == 1, lastFrame: now, lastEffect: now, lastDark: now}
		}
	}
	selectedValid := false
	for i, visual := range g.characterVisuals {
		if visual.valid && visual.selected && slots[i].Valid && slots[i].Name == visual.name { selectedValid = true; break }
	}
	if !g.characterVisualsSynced || !selectedValid {
		selected := -1
		for i, slot := range slots { if slot.Valid && slot.Selected { selected = i; break } }
		// Delphi ClearChrs selects the first valid slot when the server has not
		// marked a selection. The other valid slot remains hidden/frozen.
		if selected < 0 {
			for i, slot := range slots { if slot.Valid { selected = i; break } }
		}
		for i := range g.characterVisuals { g.characterVisuals[i].selected = i == selected }
		if selected >= 0 {
			v := &g.characterVisuals[selected]
			if v.freezeState { v.unfreezing = true; v.aniIndex = 0; v.effIndex = 0; v.darkLevel = 30; v.lastFrame, v.lastEffect, v.lastDark = now, now, now } else if v.selected { v.darkLevel = 30; v.lastDark = now }
			g.selectedCharacter = v.name
		} else {
			g.selectedCharacter = ""
		}
		g.characterVisualsSynced = true
	}
	for i := range g.characterVisuals {
		v := &g.characterVisuals[i]
		if !v.valid { continue }
		if v.unfreezing {
			if now.Sub(v.lastFrame) > 50*time.Millisecond { v.lastFrame = now; v.aniIndex++; if v.aniIndex > 12 { v.unfreezing = false; v.freezeState = false; v.aniIndex = 0 } }
			if now.Sub(v.lastEffect) > 50*time.Millisecond { v.lastEffect = now; v.effIndex++ }
		}
		if !v.selected && !v.freezeState && !v.unfreezing && !v.freezing { v.freezing = true; v.aniIndex = 0; v.lastFrame = now }
		if v.freezing && now.Sub(v.lastFrame) > 50*time.Millisecond { v.lastFrame = now; v.aniIndex++; if v.aniIndex > 12 { v.freezing = false; v.freezeState = true; v.aniIndex = 0 } }
		if v.selected && !v.unfreezing && !v.freezing && !v.freezeState {
			if now.Sub(v.lastFrame) > 300*time.Millisecond { v.lastFrame = now; v.aniIndex = (v.aniIndex + 1) % 16 }
			if now.Sub(v.lastDark) > 25*time.Millisecond { v.lastDark = now; if v.darkLevel > 0 { v.darkLevel-- } }
		}
	}
}

func (g *Game) selectCharacterVisual(index int, name string, now time.Time) {
	if index < 0 || index >= len(g.characterVisuals) { return }
	if g.characterVisuals[index].selected { g.selectedCharacter = name; return }
	for i := range g.characterVisuals { g.characterVisuals[i].selected = i == index }
	v := &g.characterVisuals[index]
	v.name, v.valid = name, true
	v.unfreezing, v.freezing = true, false
	v.aniIndex, v.effIndex, v.darkLevel = 0, 0, 30
	v.lastFrame, v.lastEffect, v.lastDark = now, now, now
	g.selectedCharacter = name
}
func (g *Game) requestSelectedCharacterDeletion() {
	for _, visual := range g.characterVisuals {
		if visual.valid && visual.selected && visual.name == g.selectedCharacter &&
			!visual.freezeState && !visual.unfreezing && !visual.freezing {
			g.pendingCharacterDeletion = visual.name
			g.pointerCapture.Cancel()
			g.hasActiveTouch = false
			return
		}
	}
}

func (g *Game) drawCharacterDeleteDialog(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) {
	message := fmt.Sprintf("\"%s\" 删除角色是不可以恢复的.\\一段时间内，你将不可以使用相同的角色名字.\\你真的想删除角色吗?", g.pendingCharacterDeletion)
	g.drawSourceMessageDialog(screen, assets, message, loginui.DeleteCharacterDialogButtons[:])
}

func (g *Game) drawCharacterSlotsFullDialog(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) {
	g.drawSourceMessageDialog(screen, assets, "每个账号只能创建两个角色！！！", []loginui.Button{loginui.MessageDialogOKButton})
}

func (g *Game) drawSourceMessageDialog(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, message string, buttons []loginui.Button) {
	background, ok := assets.Frame(string(loginui.MessageDialog.DefaultBackground.Library), loginui.MessageDialog.DefaultBackground.Index)
	if !ok || background.Image == nil { return }
	x := (loginui.ScreenWidth - background.Width) / 2
	y := (loginui.ScreenHeight - background.Height) / 2
	if !g.drawSourceFrame(screen, assets, string(background.Library), background.Index, x, y) { return }
	for _, button := range buttons {
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index, x+button.Anchor.X, y+button.Anchor.Y) { return }
	}
	if g.sceneText == nil || g.sceneText.normalFace == nil { return }
	for i, line := range strings.Split(message, "\\") {
		g.sceneText.drawOutlinedText(screen, line,
			float64(x+loginui.MessageDialog.TextAnchor.X),
			float64(y+loginui.MessageDialog.TextAnchor.Y+i*loginui.MessageDialog.TextLineHeight),
			g.sceneText.normalFace, color.White, false)
	}
}

func sourceMessageDialogHitTargets(assets *gameassets.LoginSceneAssets, buttons []loginui.Button) []loginui.HitTarget {
	background, ok := assets.Frame(string(loginui.MessageDialog.DefaultBackground.Library), loginui.MessageDialog.DefaultBackground.Index)
	if !ok || background.Image == nil { return nil }
	x := (loginui.ScreenWidth - background.Width) / 2
	y := (loginui.ScreenHeight - background.Height) / 2
	targets := make([]loginui.HitTarget, 0, len(buttons))
	for _, button := range buttons {
		frame, ok := assets.Frame(string(button.Frame.Library), button.Frame.Index)
		if !ok || frame.Image == nil { continue }
		targets = append(targets, loginui.HitTarget{Name: button.Name, Frame: frame.Image, Origin: image.Pt(x+button.Anchor.X, y+button.Anchor.Y)})
	}
	return targets
}

func (g *Game) updateCharacterSourceDialogTouch(controller *clientflow.Controller, assets *gameassets.LoginSceneAssets) {
	if controller == nil || assets == nil || (!g.pendingCharacterSlotsFull && g.pendingCharacterDeletion == "") || controller.State() != clientflow.StateCharacterSelection {
		g.pointerCapture.Cancel()
		g.hasActiveTouch = false
		g.pendingCharacterDeletion = ""
		g.pendingCharacterSlotsFull = false
		return
	}
	buttons := []loginui.Button{loginui.MessageDialogOKButton}
	if g.pendingCharacterDeletion != "" { buttons = loginui.DeleteCharacterDialogButtons[:] }
	targets := sourceMessageDialogHitTargets(assets, buttons)
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		if g.hasActiveTouch { break }
		x, y := ebiten.TouchPosition(id)
		g.pointerCapture.Begin(targets, image.Pt(x, y))
		g.activeTouch, g.hasActiveTouch = id, true
	}
	g.releasedTouches = inpututil.AppendJustReleasedTouchIDs(g.releasedTouches[:0])
	for _, id := range g.releasedTouches {
		if !g.hasActiveTouch || id != g.activeTouch { continue }
		x, y := inpututil.TouchPositionInPreviousTick(id)
		activated := g.pointerCapture.End(targets, image.Pt(x, y))
		g.hasActiveTouch = false
		name := g.pendingCharacterDeletion
		switch activated {
		case "yes":
			g.pendingCharacterDeletion = ""
			if err := controller.DeleteCharacter(name); err != nil {
				g.setHostAction("character-delete-error:" + err.Error())
			}
		case "no", "cancel", "ok":
			g.pendingCharacterDeletion = ""
		}
		if activated != "" { g.pendingCharacterSlotsFull = false }
	}
}

func (g *Game) beginCharacterCreation(controller *clientflow.Controller, assets *gameassets.LoginSceneAssets) {
	if controller == nil || controller.State() != clientflow.StateCharacterSelection { return }
	slots := controller.Characters()
	slot := -1
	for i := range slots {
		if !slots[i].Valid { slot = i; break }
	}
	if slot < 0 {
		g.pendingCharacterSlotsFull = true
		return
	}
	g.characterCreationPending = true
	g.characterCreationSlot = slot
	g.characterCreationName = ""
	g.characterCreationJob = 0 // IntroScn.MakeNewChar clears TUserCharacterInfo.
	g.characterCreationSex = 0
	g.requestCharacterNameEdit(assets)
}

func (g *Game) characterCreationOrigin(assets *gameassets.LoginSceneAssets) (int, int, bool) {
	frame, ok := assets.Frame(string(loginui.CharacterCreationDialog.Background.Library), loginui.CharacterCreationDialog.Background.Index)
	if !ok || frame.Image == nil { return 0, 0, false }
	x := 420
	if g.characterCreationSlot == 1 { x = 70 }
	return x, 15, true
}

func (g *Game) drawCharacterCreationDialog(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) {
	x, y, ok := g.characterCreationOrigin(assets)
	if !ok { return }
	dialog := loginui.CharacterCreationDialog
	if !g.drawSourceFrame(screen, assets, string(dialog.Background.Library), dialog.Background.Index, x, y) { return }
	for _, button := range dialog.Buttons {
		_ = g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index,
			x+button.Anchor.X, y+button.Anchor.Y)
	}
	// DccCloseDirectPaint in the pinned FState.pas paints these WLib frames
	// over the selected profession and sex controls.
	selectionOverlays := []struct { selected bool; frame, button int }{
		{g.characterCreationJob == 0, 55, 0},
		{g.characterCreationJob == 1, 56, 1},
		{g.characterCreationJob == 2, 57, 2},
		{g.characterCreationSex == 0, 58, 3},
		{g.characterCreationSex == 1, 59, 4},
	}
	for _, overlay := range selectionOverlays {
		if !overlay.selected { continue }
		button := dialog.Buttons[overlay.button]
		_ = g.drawSourceFrame(screen, assets, string(loginui.MainImages), overlay.frame,
			x+button.Anchor.X, y+button.Anchor.Y)
	}
	// The original TEdit remains rendered by the game; Android supplies only IME input.
	g.mu.RLock()
	name := g.characterCreationName
	g.mu.RUnlock()
	g.drawDelphiEditField(screen, name, x+dialog.NameFieldAnchor.X, y+dialog.NameFieldAnchor.Y,
		dialog.NameFieldWidth, dialog.NameFieldHeight)
}

func (g *Game) requestCharacterNameEdit(assets *gameassets.LoginSceneAssets) {
	x, y, ok := g.characterCreationOrigin(assets)
	if !ok { return }
	dialog := loginui.CharacterCreationDialog
	g.mu.RLock()
	name := g.characterCreationName
	g.mu.RUnlock()
	g.setHostAction(sourceEditAction("character-create", "name",
		x+dialog.NameFieldAnchor.X, y+dialog.NameFieldAnchor.Y,
		dialog.NameFieldWidth, dialog.NameFieldHeight, dialog.NameFieldMaxLength, false, name))
}

func (g *Game) updateCharacterCreationTouch(controller *clientflow.Controller, assets *gameassets.LoginSceneAssets) {
	if controller == nil || assets == nil || !g.characterCreationPending {
		g.pointerCapture.Cancel(); g.hasActiveTouch = false; return
	}
	x, y, ok := g.characterCreationOrigin(assets)
	if !ok { return }
	targets := characterCreationHitTargets(assets, x, y)
	g.pressedTouches = inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0])
	for _, id := range g.pressedTouches {
		if g.hasActiveTouch { break }
		px, py := ebiten.TouchPosition(id)
		g.pointerCapture.Begin(targets, image.Pt(px, py))
		g.activeTouch, g.hasActiveTouch = id, true
	}
	g.releasedTouches = inpututil.AppendJustReleasedTouchIDs(g.releasedTouches[:0])
	for _, id := range g.releasedTouches {
		if !g.hasActiveTouch || id != g.activeTouch { continue }
		px, py := inpututil.TouchPositionInPreviousTick(id)
		activated := g.pointerCapture.End(targets, image.Pt(px, py))
		g.hasActiveTouch = false
		switch activated {
		case "character-name":
			g.requestCharacterNameEdit(assets)
		case "job-warrior": g.characterCreationJob = 0
		case "job-wizard": g.characterCreationJob = 1
		case "job-taoist": g.characterCreationJob = 2
		case "sex-male": g.characterCreationSex = 0
		case "sex-female": g.characterCreationSex = 1
		case "close":
			g.characterCreationPending = false
			g.characterCreationName = ""
		case "confirm":
			g.mu.RLock()
			name := strings.TrimSpace(g.characterCreationName)
			job, sex := g.characterCreationJob, g.characterCreationSex
			g.mu.RUnlock()
			if name == "" { g.requestCharacterNameEdit(assets); break }
			hair := strconv.Itoa(rand.Intn(5)+1) // IntroScn.SelChrNewOk uses 1 + Random(5).
			if err := controller.CreateCharacter(name, hair, strconv.Itoa(job), strconv.Itoa(sex)); err == nil {
				g.characterCreationPending = false
				g.characterCreationName = ""
			}
		}
	}
}

func characterCreationHitTargets(assets *gameassets.LoginSceneAssets, x, y int) []loginui.HitTarget {
	dialog := loginui.CharacterCreationDialog
	targets := make([]loginui.HitTarget, 0, len(dialog.Buttons)+1)
	for _, button := range dialog.Buttons {
		frame, exists := assets.Frame(string(button.Frame.Library), button.Frame.Index)
		if !exists || frame.Image == nil { continue }
		targets = append(targets, loginui.HitTarget{
			Name: button.Name, Frame: frame.Image,
			Origin: image.Pt(x+button.Anchor.X, y+button.Anchor.Y),
		})
	}
	targets = append(targets, loginui.HitTarget{
		Name: "character-name",
		Frame: opaqueRect{rect: image.Rect(0, 0, dialog.NameFieldWidth, dialog.NameFieldHeight)},
		Origin: image.Pt(x+dialog.NameFieldAnchor.X, y+dialog.NameFieldAnchor.Y),
	})
	return targets
}

// SetCharacterName receives the name entered through Android's native IME.
func (g *Game) SetCharacterName(value string) {
	g.mu.Lock()
	g.characterCreationName = strings.TrimSpace(value)
	g.mu.Unlock()
}

func characterSelectionHitTargets(assets *gameassets.LoginSceneAssets) []loginui.HitTarget {
	targets := make([]loginui.HitTarget, 0, len(loginui.CharacterSelectionButtons))
	for _, button := range loginui.CharacterSelectionButtons {
		frame, ok := assets.Frame(string(button.Frame.Library), button.Frame.Index)
		if !ok || frame.Image == nil { continue }
		targets = append(targets, loginui.HitTarget{
			Name: button.Name, Frame: frame.Image,
			Origin: image.Pt(button.Anchor.X, button.Anchor.Y),
		})
	}
	return targets
}

// drawServerSelectionScene follows the English/localized branch in
// FState.Initialize. The dialog is centered from its decoded WIL dimensions;
// child button anchors are relative to the dialog's top-left.
func (g *Game) drawServerSelectionScene(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, servers []clientflow.ServerOption) bool {
	background, ok := assets.Frame(string(loginui.ServerSelectionBackground.Library), loginui.ServerSelectionBackground.Index)
	if !ok || background.Image == nil {
		return false
	}
	dialogX := (loginui.ScreenWidth - background.Width) / 2
	dialogY := (loginui.ScreenHeight - background.Height) / 2
	if !g.drawSourceFrame(screen, assets, background.Library, background.Index, dialogX, dialogY) {
		return false
	}
	closeButton := loginui.EnglishServerCloseButton
	if !g.drawSourceFrame(screen, assets, string(closeButton.Frame.Library), closeButton.Frame.Index,
		dialogX+closeButton.Anchor.X, dialogY+closeButton.Anchor.Y) {
		return false
	}
	count := len(servers)
	if count > len(loginui.EnglishServerButtons) {
		count = len(loginui.EnglishServerButtons)
	}
	for i := 0; i < count; i++ {
		button := loginui.EnglishServerButtons[i]
		y, visible := loginui.EnglishServerButtonY(i, count)
		if !visible {
			continue
		}
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index,
			dialogX+button.Anchor.X, dialogY+y) {
			return false
		}
		if frame, ok := assets.Frame(string(button.Frame.Library), button.Frame.Index); ok && frame.Image != nil {
			g.drawServerButtonText(screen, servers[i].Name, dialogX+button.Anchor.X, dialogY+y, frame.Width, frame.Height)
		}
	}
	return true
}

// drawCharacterSelectionScene follows TSelectChrScene.PlayScene and the
// scene-local TDControl anchors extracted from FState.Initialize.
func (g *Game) drawCharacterSelectionScene(screen *ebiten.Image, assets *gameassets.LoginSceneAssets) bool {
	background, ok := assets.Frame(string(loginui.CharacterSelectionBackground.Library), loginui.CharacterSelectionBackground.Index)
	if !ok || background.Image == nil {
		return false
	}
	x := (loginui.ScreenWidth - background.Width) / 2
	y := (loginui.ScreenHeight - background.Height) / 2
	if !g.drawSourceFrame(screen, assets, background.Library, background.Index, x, y) {
		return false
	}
	if !g.indexedSceneChecked {
		g.indexedSceneChecked = true
		if background.Width == LoginSceneWidth && background.Height == LoginSceneHeight &&
			x == 0 && y == 0 && len(background.Indices) == LoginSceneWidth*LoginSceneHeight {
			opaque := true
			for _, index := range background.Indices {
				if index == 0 { opaque = false; break }
			}
			if opaque {
				g.indexedScene, _ = gameassets.NewIndexedSurface(LoginSceneWidth, LoginSceneHeight, background.Palette)
			}
		}
	}
	indexedScene := g.indexedScene
	if indexedScene != nil {
		copy(indexedScene.Pixels, background.Indices)
	}
	g.drawCharacterPreviewSprites(screen, assets, indexedScene)
	g.drawCharacterSelectionText(screen)
	for _, button := range loginui.CharacterSelectionButtons {
		if !g.drawSourceFrame(screen, assets, string(button.Frame.Library), button.Frame.Index, button.Anchor.X, button.Anchor.Y) { return false }
	}
	return true
}

// characterPreviewVisible keeps the inactive character slot empty, as in
// the original character-selection scene. Its frozen animation state is
// retained internally for a later selection, but is never painted.
func characterPreviewVisible(visual characterVisualState) bool {
	return visual.valid && visual.selected
}

func (g *Game) drawCharacterPreviewSprites(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, indexedScene *gameassets.IndexedSurface) {
	g.mu.RLock()
	controller := g.controller
	g.mu.RUnlock()
	if controller == nil { return }
	slots := controller.Characters()
	for index, visual := range g.characterVisuals {
		// Delphi's character-selection scene presents the active character
		// only. The inactive slot remains an empty frame; its internal
		// freeze-state animation must not render a second character preview.
		if !characterPreviewVisible(visual) { continue }
		var slot clientflow.CharacterSlot
		found := false
		for _, candidate := range slots {
			if candidate.Valid && candidate.Name == visual.name { slot, found = candidate, true; break }
		}
		if !found || slot.Job < 0 || slot.Job > 2 || slot.Sex < 0 || slot.Sex > 1 { continue }
		bx, by, fx, fy, ex, ey := characterPreviewOrigins(index, slot.Job, slot.Sex)
		base := 60 + slot.Job*40 + slot.Sex*120
		frame, x, y := -1, bx, by
		switch {
		case visual.unfreezing: frame = base + visual.aniIndex
		case visual.freezing: frame = base + 12 - visual.aniIndex - 1
		case !visual.freezeState: frame = 40 + slot.Job*40 + visual.aniIndex + slot.Sex*120; x, y = fx, fy
		}
		if frame >= 0 {
			sourceFrame, sourceFrameOK := assets.Frame(string(loginui.ChrSelImages), frame)
			darkened := !visual.unfreezing && !visual.freezing && !visual.freezeState && visual.darkLevel > 0
			if indexedScene != nil {
				if darkened || !sourceFrameOK || !indexedScene.DrawFrame(sourceFrame, x, y) {
					indexedScene = nil
				}
			}
			if darkened {
				darkLevel := 30 - visual.darkLevel
				if darkLevel > 0 {
					if !g.drawDarkSourceFrame(screen, assets, string(loginui.ChrSelImages), frame, x, y, darkLevel) {
						_ = g.drawSourceFrame(screen, assets, string(loginui.ChrSelImages), frame, x, y)
					}
				} else {
					_ = g.drawSourceFrame(screen, assets, string(loginui.ChrSelImages), frame, x, y)
				}
			} else {
				_ = g.drawSourceFrame(screen, assets, string(loginui.ChrSelImages), frame, x, y)
			}
		}
		if visual.unfreezing && visual.effIndex < 14 {
			effectFrame, effectOK := assets.Frame(string(loginui.ChrSelImages), 4+visual.effIndex)
			if indexedScene != nil && effectOK && g.indexedOverlay.Draw(screen, indexedScene, effectFrame, ex, ey) {
				continue
			}
			_ = g.drawAntiBlendSourceFrame(screen, assets, string(loginui.ChrSelImages), 4+visual.effIndex, ex, ey)
		}
	}
}

func characterPreviewOrigins(slot, job, sex int) (bx, by, fx, fy, ex, ey int) {
	switch job {
	case 0: if sex == 0 { bx, by, fx, fy = 71, 52, 71, 52 } else { bx, by, fx, fy = 65, 55, 65, 55 }
	case 1: if sex == 0 { bx, by, fx, fy = 77, 46, 77, 46 } else { bx, by, fx, fy = 171, 97, 141, 83 }
	case 2: if sex == 0 { bx, by, fx, fy = 85, 63, 85, 63 } else { bx, by, fx, fy = 164, 103, 141, 83 }
	}
	ex, ey = 90, 58
	if slot == 1 { bx, by, fx, fy, ex, ey = bx+340, by+2, fx+340, fy+2, 430, 60 }
	return
}

func (g *Game) sourceTexture(assets *gameassets.LoginSceneAssets, library string, index int) (*ebiten.Image, bool) {
	if assets == nil {
		return nil, false
	}
	frame, ok := assets.Frame(library, index)
	if !ok || frame.Image == nil {
		return nil, false
	}
	key := gameassets.FrameKey{Library: library, Index: index}
	g.mu.Lock()
	if g.textures == nil {
		g.textures = make(map[gameassets.FrameKey]*ebiten.Image)
	}
	texture := g.textures[key]
	if texture == nil {
		texture = ebiten.NewImageFromImage(frame.Image)
		g.textures[key] = texture
	}
	g.mu.Unlock()
	return texture, true
}

func (g *Game) drawSourceFrame(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, library string, index, x, y int) bool {
	texture, ok := g.sourceTexture(assets, library, index)
	if !ok {
		return false
	}
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(float64(x), float64(y))
	screen.DrawImage(texture, op)
	return true
}


type darkTextureKey struct {
	frame gameassets.FrameKey
	level int
}

func (g *Game) drawDarkSourceFrame(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, library string, index, x, y, level int) bool {
	frame, ok := assets.Frame(library, index)
	if !ok || frame.Image == nil { return false }
	key := darkTextureKey{frame: gameassets.FrameKey{Library: library, Index: index}, level: level}
	g.mu.Lock()
	if g.darkTextures == nil { g.darkTextures = make(map[darkTextureKey]*ebiten.Image) }
	texture := g.darkTextures[key]
	if texture == nil {
		dark, valid := gameassets.DarkenFrame(frame, level)
		if !valid { g.mu.Unlock(); return false }
		texture = ebiten.NewImageFromImage(dark)
		g.darkTextures[key] = texture
	}
	g.mu.Unlock()
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(float64(x), float64(y))
	screen.DrawImage(texture, op)
	return true
}

func (g *Game) drawAntiBlendSourceFrame(screen *ebiten.Image, assets *gameassets.LoginSceneAssets, library string, index, x, y int) bool {
	texture, ok := g.sourceTexture(assets, library, index)
	if !ok {
		return false
	}
	op := &ebiten.DrawImageOptions{Blend: delphiAntiBlend}
	op.GeoM.Translate(float64(x), float64(y))
	screen.DrawImage(texture, op)
	return true
}

func (g *Game) Layout(outsideWidth, outsideHeight int) (int, int) {
	g.mu.RLock()
	controller := g.controller
	g.mu.RUnlock()
	if controller == nil || controller.State() != clientflow.StateInGame {
		return LoginSceneWidth, LoginSceneHeight
	}
	return LogicalWidth, LogicalHeight
}


// ConsumeHostAction returns and clears a one-shot request for the Android host.
// It is used for source-defined controls whose original action closes the form.
func (g *Game) ConsumeHostAction() string {
	g.mu.Lock()
	defer g.mu.Unlock()
	action := g.pendingHostAction
	g.pendingHostAction = ""
	return action
}
