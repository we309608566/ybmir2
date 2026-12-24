// Package clientflow coordinates the Delphi-compatible login and character
// selection exchange over the embedded MarfaGo single-connection runtime.
package clientflow

import (
	"errors"
	"fmt"
	"encoding/binary"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/we309608566/ybmir2/internal/clientnet"
	wire "github.com/guozi9999/marfago/clientprotocol"
)

// The values are taken from the pinned Delphi client source:
// Grobal2.pas CLIENT_VERSION_NUMBER and Share.pas RUNLOGINCODE.
const (
	DelphiClientVersion = 120040918
	DelphiRunLoginCode  = 9
)

// State describes the user-visible connection/login stage.
type State uint8

const (
	StateDisconnected State = iota
	StateConnected
	StateAuthenticating
	StateServerSelection
	StateCharacterLoading
	StateCharacterSelection
	StateEnteringGame
	StateInGame
	StateFailed
	// StateAwaitingRunGate means CM_SELCHR was sent and SM_STARTPLAY
	// has not yet supplied the run-gate handoff.
	StateAwaitingRunGate
	StateRegisteringAccount
	StateChangingPassword
)

func (s State) String() string {
	switch s {
	case StateDisconnected:
		return "disconnected"
	case StateConnected:
		return "connected"
	case StateAuthenticating:
		return "authenticating"
	case StateServerSelection:
		return "server-selection"
	case StateCharacterLoading:
		return "character-loading"
	case StateCharacterSelection:
		return "character-selection"
	case StateEnteringGame:
		return "entering-game"
	case StateInGame:
		return "in-game"
	case StateFailed:
		return "failed"
	case StateAwaitingRunGate:
		return "awaiting-run-gate"
	case StateRegisteringAccount:
		return "registering-account"
	case StateChangingPassword:
		return "changing-password"
	default:
		return "unknown"
	}
}

// Transport is implemented by clientnet.Client. Keeping the interface here
// allows the state machine to be tested without real sockets.
type Transport interface {
	SendLogin(account, password string) error
	SendCreateAccount(registration clientnet.AccountRegistration) error
	SendChangePassword(account, currentPassword, newPassword string) error
	SendSelectServer(serverName string) error
	SendQueryCharacters(account string, certification int32) error
	SendCreateCharacter(account, name, hair, job, sex string) error
	SendDeleteCharacter(character string) error
	SendSelectCharacter(account, character string) error
	SendRunLogin(account, character string, certification int32, clientVersion, runLoginCode int) error
	SendMove(ident uint16, x, y int, direction uint16) error
	Events() <-chan clientnet.Event
	Errors() <-chan error
	Done() <-chan struct{}
}

// Controller consumes network events and issues the next protocol command.
// It performs no blocking socket I/O; all sends are queued by clientnet.
type pendingAction uint8

const (
	pendingNone pendingAction = iota
	pendingServerSelection
	pendingCharacterQuery
	pendingCharacterCreate
	pendingCharacterDelete
	pendingCharacterSelection
	pendingRunLogin
)

type WorldEntry struct {
	MapName string
	X, Y int
	Darkness int
}

// PlayerEntry is the source-decoded SM_LOGON self actor descriptor.
type PlayerEntry struct {
	RecogID int32
	X, Y int
	Direction uint8
	Light uint8
	Sex uint8
	Feature int32
	Race uint8
	Weapon uint8
	Hair uint8
	Dress uint8
	Status int32
	Tag1 int32
	Tag2 int32
	AllowGroup bool
	ActionIdent uint16
	RushRight bool
	DigFragment bool
}

type Controller struct {
	mu sync.Mutex
	transport Transport
	events    <-chan clientnet.Event
	errors    <-chan error
	done      <-chan struct{}

	state         State
	account       string
	certification int32
	server        string
	character     string
	servers       []ServerOption
	characters    [2]CharacterSlot
	runGate       GateHandoff
	worldEntry    WorldEntry
	playerEntry   PlayerEntry
	actors        ActorRegistry
	lastError     error
	pending       pendingAction
	movementPending bool
	movementPendingSince time.Time
	movementFailUntil time.Time
	eventsClosed  bool
}

func NewController(transport Transport) (*Controller, error) {
	if transport == nil {
		return nil, errors.New("clientflow: transport is required")
	}
	return &Controller{
		transport: transport,
		events:    transport.Events(),
		errors:    transport.Errors(),
		done:      transport.Done(),
		state:     StateConnected,
	}, nil
}

func (c *Controller) State() State { c.mu.Lock(); defer c.mu.Unlock(); return c.state }
func (c *Controller) Account() string { c.mu.Lock(); defer c.mu.Unlock(); return c.account }
func (c *Controller) Servers() []ServerOption { c.mu.Lock(); defer c.mu.Unlock(); return append([]ServerOption(nil), c.servers...) }
func (c *Controller) SelectedServer() string { c.mu.Lock(); defer c.mu.Unlock(); return c.server }
func (c *Controller) Characters() [2]CharacterSlot { c.mu.Lock(); defer c.mu.Unlock(); return c.characters }
func (c *Controller) RunGate() GateHandoff { c.mu.Lock(); defer c.mu.Unlock(); return c.runGate }
func (c *Controller) WorldEntry() WorldEntry { c.mu.Lock(); defer c.mu.Unlock(); return c.worldEntry }
func (c *Controller) PlayerEntry() PlayerEntry { c.mu.Lock(); defer c.mu.Unlock(); return c.playerEntry }

// ActorEntries returns the current server-observed non-player actor snapshot.
func (c *Controller) ActorEntries() []ActorEntry {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.actors.Entries()
}

// ActorBlockedAt applies Delphi walk or run actor occupancy rules to a tile.
// The run-through flags must come from the verified client/server configuration.
func (c *Controller) ActorBlockedAt(x, y int, running bool, policy RunThroughPolicy) bool {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.actors.BlockedAt(x, y, running, policy)
}
