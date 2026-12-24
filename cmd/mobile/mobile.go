// Package mobile exposes the Ebitengine game and the embedded MarfaGo
// server/client flow to the Android Kotlin host.
package mobile

import (
	"context"
	"encoding/json"
	"sync"
	"time"

	"github.com/hajimehoshi/ebiten/v2/mobile"
	"github.com/we309608566/ybmir2/internal/client"
	"github.com/we309608566/ybmir2/internal/clientflow"
	"github.com/we309608566/ybmir2/internal/clientnet"
	"github.com/we309608566/ybmir2/internal/gameassets"
	"github.com/we309608566/ybmir2/internal/marfago"
)

var (
	startOnce sync.Once
	serverMu  sync.Mutex
	flowMu    sync.Mutex
	assetsMu  sync.RWMutex
	loginAssets *gameassets.LoginSceneAssets
	gameResourceRoot string
	localServer *marfago.LocalServer
	localClient *clientnet.Client
	localGame *client.Game
	localFlow *clientflow.Controller
)

// StartLocalServer starts MarfaGo with config extracted from APK assets into
// Android app-private storage. It never reads the user's third-party server/.
func StartLocalServer(resourceRoot, configDir string) string {
	serverMu.Lock()
	defer serverMu.Unlock()
	if localServer != nil {
		return ""
	}
	s, err := marfago.NewAndroidResourceServer(resourceRoot, configDir)
	if err != nil {
		return err.Error()
	}
	if err := s.Start(context.Background()); err != nil {
		return err.Error()
	}
	localServer = s
	return ""
}

// StopLocalServer gracefully stops the embedded server and persists its
// upstream state. An empty result means shutdown completed successfully.
func StopLocalServer() string {
	StopLocalClient()
	serverMu.Lock()
	s := localServer
	localServer = nil
	serverMu.Unlock()
	if s == nil {
		return ""
	}
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	if err := s.Shutdown(ctx); err != nil {
		return err.Error()
	}
	return ""
}

// StartGame registers the platform-independent Ebitengine game and attaches
// the local protocol controller. Game.Update polls its event queue; exported
// bridge functions below submit user actions without performing socket I/O.
func StartGame() {
	startOnce.Do(func() {
		game := client.NewGame()
		assetsMu.RLock()
		assets := loginAssets
		resourceRoot := gameResourceRoot
		assetsMu.RUnlock()
		if assets != nil { game.AttachLoginSceneAssets(assets) }
		if resourceRoot!="" { game.AttachWorldMapResourceRoot(resourceRoot) }
		flowMu.Lock()
		localGame = game
		flowMu.Unlock()
		flowMu.Lock()
		controller := localFlow
		flowMu.Unlock()
		if controller != nil {
			game.AttachController(controller)
		} else {
			serverMu.Lock()
			transport := localClient
			serverMu.Unlock()
			if transport != nil {
				attachClientFlow(transport)
			}
		}
		mobile.SetGame(game)
	})
}

func attachClientFlow(transport *clientnet.Client) string {
	flowMu.Lock()
	controller := localFlow
	flowMu.Unlock()
	if controller == nil {
		created, err := clientflow.NewController(transport)
		if err != nil {
			return err.Error()
		}
		flowMu.Lock()
		if localFlow == nil {
			localFlow = created
		}
		controller = localFlow
		game := localGame
		flowMu.Unlock()
		if game != nil {
			game.AttachController(controller)
		}
		return ""
	}
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.AttachController(controller)
	}
	return ""
}

// Dummy is required by ebitenmobile so the package exports a symbol.
func Dummy() {}

// LocalServerAddress returns the actual loopback TCP address after startup.
func LocalServerAddress() string {
	serverMu.Lock()
	defer serverMu.Unlock()
	if localServer == nil {
		return ""
	}
	return localServer.Address()
}

// ConnectLocalClient opens the Delphi-protocol TCP transport to the embedded
// server's actual loopback listener. No speculative handshake packet is sent.
func ConnectLocalClient() string {
	serverMu.Lock()
	s := localServer
	existing := localClient
	serverMu.Unlock()
	if s == nil {
		return "embedded server is not started"
	}
	if existing != nil {
		select {
		case <-existing.Done():
			// A dead Client remains in the global slot until explicitly replaced.
			// Drop its controller too; a fresh TCP session needs a fresh state machine.
			StopLocalClient()
		default:
			return ""
		}
	}
	address := s.Address()
	if address == "" {
		return "embedded server listener address is unavailable"
	}
	c, err := clientnet.Dial(context.Background(), address)
	if err != nil {
		return err.Error()
	}
	serverMu.Lock()
	if localClient == nil {
		localClient = c
		c = nil
	}
	transport := localClient
	serverMu.Unlock()
	if c != nil {
		c.Close()
	}
	flowMu.Lock()
	hasFlow := localFlow != nil
	flowMu.Unlock()
	if !hasFlow && transport != nil {
		return attachClientFlow(transport)
	}
	return ""
}

// StopLocalClient closes the in-process client's TCP transport.
func StopLocalClient() {
	serverMu.Lock()
	c := localClient
	localClient = nil
	serverMu.Unlock()
	flowMu.Lock()
	localFlow = nil
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.AttachController(nil)
	}
	if c != nil {
		c.Close()
	}
}

func currentFlow() *clientflow.Controller {
	flowMu.Lock()
	defer flowMu.Unlock()
	return localFlow
}

// Login starts account authentication over the already-connected local server.
func Login(account, password string) string {
	flow := currentFlow()
	if flow == nil {
		return "local client is not connected"
	}
	if err := flow.Login(account, password); err != nil {
		return err.Error()
	}
	return ""
}

// SelectServer submits a server name received from the server list.
func SelectServer(name string) string {
	flow := currentFlow()
	if flow == nil {
		return "local client is not connected"
	}
	if err := flow.SelectServer(name); err != nil {
		return err.Error()
	}
	return ""
}

// CreateCharacter submits the original hair/job/sex string fields.
func CreateCharacter(name, hair, job, sex string) string {
	flow := currentFlow()
	if flow == nil {
		return "local client is not connected"
	}
	if err := flow.CreateCharacter(name, hair, job, sex); err != nil {
		return err.Error()
	}
	return ""
}

// DeleteCharacter deletes a character currently present in the received list.
func DeleteCharacter(name string) string {
	flow := currentFlow()
	if flow == nil {
		return "local client is not connected"
	}
	if err := flow.DeleteCharacter(name); err != nil {
		return err.Error()
	}
	return ""
}

// SelectCharacter requests entry with a character in the received list.
func SelectCharacter(name string) string {
	flow := currentFlow()
	if flow == nil {
		return "local client is not connected"
	}
	if err := flow.SelectCharacter(name); err != nil {
		return err.Error()
	}
	return ""
}

// InspectGameResources reports the active Delphi login libraries found in
// the selected resource root. It searches only Data/ and never reads the
// third-party server/ directory. For decoder-accepted libraries it also
// reports source-referenced frame dimensions, HotX/HotY, and transparent-pixel
// counts measured from the actual WIL frames. The JSON contains no secrets.
func InspectGameResources(resourceRoot string) string {
	return gameassets.InspectJSON(resourceRoot)
}

// InspectWorldActorResources reports map and player WIL/WIX availability and
// decoder acceptance without treating those checks as proof that all frames
// or dynamic appearance libraries are valid.
func InspectWorldActorResources(resourceRoot string) string {
	return gameassets.InspectWorldActorJSON(resourceRoot)
}

// LoadLoginSceneResources decodes the exact Delphi-referenced login, server,
// and character-selection frames from the selected Data/ directory. It returns
// JSON suitable for the Android diagnostics panel and keeps decoded pixels attached
// to the Ebitengine game when it has already started. It returns
// frame dimensions and WIL hotspots as JSON and attaches decoded pixels to the
// game. Source-verified login and character-selection art is rendered; touch
// controls and pixel-accurate hit testing remain a separate implementation step.
func LoadLoginSceneResources(resourceRoot string) string {
	assets, err := gameassets.LoadLoginScene(resourceRoot)
	if err != nil {
		data, _ := json.Marshal(struct { Error string `json:"error"` }{Error: err.Error()})
		return string(data)
	}
	assetsMu.Lock()
	loginAssets = assets
	gameResourceRoot = resourceRoot
	assetsMu.Unlock()
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.AttachLoginSceneAssets(assets)
		game.AttachWorldMapResourceRoot(resourceRoot)
	}
	data, err := json.Marshal(assets)
	if err != nil {
		return "{\"error\":\"login scene metadata encoding failed\"}"
	}
	return string(data)
}

// ClientSnapshot returns a JSON view of the current login/character flow.
// It contains no password or other authentication secret.
func ClientSnapshot() string {
	flow := currentFlow()
	if flow == nil {
		return "{\"state\":\"disconnected\",\"error\":\"local client is not connected\"}"
	}
	snapshot := struct {
		State      string                      `json:"state"`
		Servers    []clientflow.ServerOption   `json:"servers"`
		Characters [2]clientflow.CharacterSlot `json:"characters"`
		RunGate    clientflow.GateHandoff      `json:"runGate"`
		World      clientflow.WorldEntry        `json:"world"`
		Player     clientflow.PlayerEntry       `json:"player"`
		Ability    clientflow.PlayerAbility     `json:"ability"`
		ActionSpeed clientflow.ActionSpeed      `json:"actionSpeed"`
		Error      string                      `json:"error,omitempty"`
	}{
		State: flow.State().String(), Servers: flow.Servers(),
		Characters: flow.Characters(), RunGate: flow.RunGate(), World: flow.WorldEntry(), Player: flow.PlayerEntry(),
		Ability: flow.PlayerAbility(), ActionSpeed: flow.ActionSpeed(),
	}
	if err := flow.LastError(); err != nil {
		snapshot.Error = err.Error()
	}
	data, err := json.Marshal(snapshot)
	if err != nil {
		return "{\"state\":\"error\",\"error\":\"snapshot encoding failed\"}"
	}
	return string(data)
}


// ConsumeHostAction returns a one-shot host action requested by a source UI control.
func ConsumeHostAction() string {
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game == nil {
		return ""
	}
	return game.ConsumeHostAction()
}


// SetSourceEditField updates a source-declared Delphi TEdit from Android IME.
func SetSourceEditField(scope, field, value string) {
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.SetSourceEditField(scope, field, value)
	}
}

// SetLoginField passes a value entered through Android's native IME to the
// platform-independent login scene. Only the named credential field is accepted.
func SetLoginField(field, value string) {
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.SetLoginField(field, value)
	}
}

// SetRegistrationField passes a value into one of the source-declared
// Delphi TEdit controls in the original account-registration dialog.
func SetRegistrationField(field, value string) {
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.SetRegistrationField(field, value)
	}
}

// SetChangePasswordField passes a value into one of the Delphi password
// dialog's source-declared TEdit controls.
func SetChangePasswordField(field, value string) {
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.SetChangePasswordField(field, value)
	}
}

// SetCharacterName passes the native Android IME value to the active
// Delphi-compatible character-creation dialog.
func SetCharacterName(value string) {
	flowMu.Lock()
	game := localGame
	flowMu.Unlock()
	if game != nil {
		game.SetCharacterName(value)
	}
}
