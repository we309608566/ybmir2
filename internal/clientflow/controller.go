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
	SendLoginNoticeOK() error
	SendRunLogin(account, character string, certification int32, clientVersion, runLoginCode int) error
	SendMove(ident uint16, x, y int, direction uint16) error
	SendHit(ident uint16, x, y int, direction uint16) error
	SendSkillSpell(skillID uint16, direction uint16) error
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

// ActionSpeed contains server-authoritative action-rate settings delivered by
// SM_PLAYER_ACTION_SPEED. Percentages are 100 at the configured baseline.
type ActionSpeed struct {
	MovePercent int
	AttackPercent int
	WizardSpellIntervalMS int
	TaoistSpellIntervalMS int
}

// PlayerEntry is the source-decoded SM_LOGON self actor descriptor.
// PlayerAbility mirrors Delphi's packed TAbility (50 bytes) plus the
// MarfaGo extension fields used for combat speed and recovery.
type PlayerAbility struct {
	Level uint16
	AC, MAC, DC, MC, SC uint32
	HP, MaxHP, MP, MaxMP uint16
	Exp, MaxExp uint32
	Weight, MaxWeight, WearWeight, MaxWearWeight, HandWeight, MaxHandWeight uint16
	HitPoint, SpeedPoint, BonusPoint uint16
	Gold uint32
	HitSpeed int16
	AntiMagic, AntiPoison, PoisonRecover, HealthRecover, SpellRecover uint16
}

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
	ActionRevision uint64
	RushRight bool
	DigFragment bool
	ThrustingEnabled bool
	HitEffectEnabled bool
	HitEffectNumber uint8
	MagLight uint8
}

// Delphi state bit checked by TfrmMain.CanNextAction before player actions.
const DelphiStateMovementLocked uint32 = 0x04000000

var (
	ErrMovementStateLocked = errors.New("clientflow: Delphi player state blocks movement")
	ErrMovementAnimationBusy = errors.New("clientflow: player action animation is not idle")
	ErrMovementDizzyLocked = errors.New("clientflow: Delphi dizzy delay has not elapsed")
)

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
	loginNoticeText string
	loginNoticePending bool
	playerEntry   PlayerEntry
	playerAbility PlayerAbility
	actionSpeed   ActionSpeed
	actors        ActorRegistry
	lastError     error
	pending       pendingAction
	movementPending bool
	movementPendingSince time.Time
	movementFailUntil time.Time
	movementAnimationIdle bool
	movementDizzyUntil time.Time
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
		movementAnimationIdle: true,
	}, nil
}

func (c *Controller) State() State { c.mu.Lock(); defer c.mu.Unlock(); return c.state }
func (c *Controller) Account() string { c.mu.Lock(); defer c.mu.Unlock(); return c.account }
func (c *Controller) Servers() []ServerOption { c.mu.Lock(); defer c.mu.Unlock(); return append([]ServerOption(nil), c.servers...) }
func (c *Controller) SelectedServer() string { c.mu.Lock(); defer c.mu.Unlock(); return c.server }
func (c *Controller) Characters() [2]CharacterSlot { c.mu.Lock(); defer c.mu.Unlock(); return c.characters }
func (c *Controller) RunGate() GateHandoff { c.mu.Lock(); defer c.mu.Unlock(); return c.runGate }
func (c *Controller) WorldEntry() WorldEntry { c.mu.Lock(); defer c.mu.Unlock(); return c.worldEntry }
func (c *Controller) LoginNotice() (string, bool) { c.mu.Lock(); defer c.mu.Unlock(); return c.loginNoticeText, c.loginNoticePending }

// AcknowledgeLoginNotice mirrors Delphi ClientGetSendNotice: the game-entry
// handshake continues only after the user confirms the modal notice.
func (c *Controller) AcknowledgeLoginNotice() error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if !c.loginNoticePending { return errors.New("clientflow: no login notice is awaiting acknowledgement") }
	if err := c.transport.SendLoginNoticeOK(); err != nil { return c.fail(err) }
	c.loginNoticePending = false
	c.loginNoticeText = ""
	return nil
}
func (c *Controller) PlayerEntry() PlayerEntry { c.mu.Lock(); defer c.mu.Unlock(); return c.playerEntry }
func (c *Controller) PlayerAbility() PlayerAbility { c.mu.Lock(); defer c.mu.Unlock(); return c.playerAbility }
func (c *Controller) ActionSpeed() ActionSpeed { c.mu.Lock(); defer c.mu.Unlock(); return c.actionSpeed }

// SetMovementAnimationState mirrors the non-network portion of Delphi
// CanNextAction. The renderer reports whether the current one-shot actor
// action has reached its final frame; dizzyDelay is supplied only when that
// action completes (e.g. SM_RUSH / SM_BACKSTEP).
func (c *Controller) SetMovementAnimationState(idle bool, dizzyDelay time.Duration) {
	if c == nil { return }
	c.mu.Lock()
	c.movementAnimationIdle = idle
	if dizzyDelay > 0 {
		until := time.Now().Add(dizzyDelay)
		if until.After(c.movementDizzyUntil) { c.movementDizzyUntil = until }
	}
	c.mu.Unlock()
}

// ActorEntries returns the current server-observed non-player actor snapshot.
func (c *Controller) ActorEntries() []ActorEntry {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.actors.Entries()
}

// ActorEntriesInto appends the current remote actor snapshot into reusable
// caller storage, avoiding a fresh allocation on every game tick.
func (c *Controller) ActorEntriesInto(dst []ActorEntry) []ActorEntry {
	if c == nil {
		return dst[:0]
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.actors.AppendEntries(dst)
}

// ActorBlockedAt applies Delphi walk or run actor occupancy rules to a tile.
// The run-through flags must come from verified client/server configuration.
func (c *Controller) ActorBlockedAt(x, y int, running bool, policy RunThroughPolicy) bool {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.actors.BlockedAt(x, y, running, policy)
}

// Move queues a source-compatible walk or run command from the latest
// server-confirmed player tile. Position is not advanced optimistically:
// the next SM_WALK/SM_RUN event remains authoritative.
func (c *Controller) Move(direction uint16, running bool) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateInGame {
		return fmt.Errorf("clientflow: movement is not valid in state %s", c.state)
	}
	if c.playerEntry.RecogID == 0 {
		return errors.New("clientflow: player actor is not initialized")
	}
	// TfrmMain.CanNextAction rejects actions while this bit is set, before
	// ServerAcceptNextAction or the client movement command is considered.
	if uint32(c.playerEntry.Status)&DelphiStateMovementLocked != 0 {
		return ErrMovementStateLocked
	}
	if !c.movementAnimationIdle {
		return ErrMovementAnimationBusy
	}
	if time.Now().Before(c.movementDizzyUntil) {
		return ErrMovementDizzyLocked
	}
	if c.movementPending {
		if time.Since(c.movementPendingSince) > 10*time.Second {
			// Delphi ServerAcceptNextAction clears ActionLock after ten seconds
			// but still rejects this tick; the following tick may proceed.
			c.movementPending = false
			c.movementPendingSince = time.Time{}
		}
		return ErrMovementPending
	}
	if time.Now().Before(c.movementFailUntil) {
		return ErrMovementFailLocked
	}
	steps := 1
	ident := uint16(wire.CMWalk)
	if running {
		steps = 2
		ident = uint16(wire.CMRun)
	}
	x, y, err := clientnet.NextPosition(c.playerEntry.X, c.playerEntry.Y, direction, steps)
	if err != nil {
		return err
	}
	if err := c.transport.SendMove(ident, x, y, direction); err != nil {
		return err
	}
	c.movementPending = true
	c.movementPendingSince = time.Now()
	return nil
}

// Attack queues a Delphi melee action from the current server-confirmed
// player tile. The same action lock used by movement serializes hit commands;
// the server decides target range, skill eligibility and attack speed.
// hasThrustingTargetInFacingDirectionLocked mirrors the Delphi client
// condition: an adjacent target is selected first, then the second tile in
// that same direction is checked for a living thrusting target.
func (c *Controller) hasThrustingTargetInFacingDirectionLocked() bool {
	if c.playerEntry.Direction > 7 {
		return false
	}
	x1, y1, err := clientnet.NextPosition(c.playerEntry.X, c.playerEntry.Y, uint16(c.playerEntry.Direction), 1)
	if err != nil {
		return false
	}
	x2, y2, err := clientnet.NextPosition(c.playerEntry.X, c.playerEntry.Y, uint16(c.playerEntry.Direction), 2)
	if err != nil {
		return false
	}
	adjacent, second := false, false
	for _, actor := range c.actors.Entries() {
		if !actor.Visible || actor.Death {
			continue
		}
		if actor.X == x1 && actor.Y == y1 {
			adjacent = true
		}
		if actor.X == x2 && actor.Y == y2 {
			second = true
		}
	}
	return adjacent && second
}

func (c *Controller) Attack(ident uint16) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateInGame {
		return fmt.Errorf("clientflow: attack is not valid in state %s", c.state)
	}
	if c.playerEntry.RecogID == 0 {
		return errors.New("clientflow: player actor is not initialized")
	}
	if uint32(c.playerEntry.Status)&DelphiStateMovementLocked != 0 {
		return ErrMovementStateLocked
	}
	if !c.movementAnimationIdle {
		return ErrMovementAnimationBusy
	}
	if time.Now().Before(c.movementDizzyUntil) {
		return ErrMovementDizzyLocked
	}
	if c.movementPending {
		if time.Since(c.movementPendingSince) > 10*time.Second {
			c.movementPending = false
			c.movementPendingSince = time.Time{}
		}
		return ErrMovementPending
	}
	if time.Now().Before(c.movementFailUntil) {
		return ErrMovementFailLocked
	}
	// The ordinary mobile attack control follows Delphi AttackTarget:
	// when the learned 刺杀 skill is enabled and both the adjacent target and
	// the second-tile thrust target are alive in the facing direction, send
	// CM_LONGHIT instead of CM_HIT. The server remains authoritative.
	if ident == uint16(wire.CMHit) && c.playerEntry.ThrustingEnabled && c.hasThrustingTargetInFacingDirectionLocked() {
		ident = uint16(wire.CMLongHit)
	}
	if err := c.transport.SendHit(ident, c.playerEntry.X, c.playerEntry.Y, uint16(c.playerEntry.Direction)); err != nil {
		return err
	}
	c.movementPending = true
	c.movementPendingSince = time.Now()
	return nil
}

// ToggleThrustingSkill requests Delphi SKILL_ERGUM (12) through CM_SPELL.
// The server owns the learned-skill check and confirms state with +LNG/+ULNG.
func (c *Controller) ToggleThrustingSkill() error {
	c.mu.Lock(); defer c.mu.Unlock()
	if c.state != StateInGame { return fmt.Errorf("clientflow: skill toggle is not valid in state %s", c.state) }
	if c.playerEntry.RecogID == 0 { return errors.New("clientflow: player actor is not initialized") }
	if c.playerEntry.Direction > 7 { return fmt.Errorf("clientflow: invalid player direction %d", c.playerEntry.Direction) }
	return c.transport.SendSkillSpell(12, uint16(c.playerEntry.Direction))
}

func (c *Controller) LastError() error { c.mu.Lock(); defer c.mu.Unlock(); return c.lastError }

// Login starts account authentication. Credentials are retained only for the
// subsequent Delphi CM_QUERYCHR and **runlogin messages in this session.
func (c *Controller) Login(account, password string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateConnected && c.state != StateFailed {
		return fmt.Errorf("clientflow: login is not valid in state %s", c.state)
	}
	account = strings.ToLower(strings.TrimSpace(account))
	if account == "" || password == "" {
		return errors.New("clientflow: account and password are required")
	}
	if err := c.transport.SendLogin(account, password); err != nil {
		return c.fail(err)
	}
	c.account = account
	c.certification = 0
	c.pending = pendingNone
	c.server, c.character = "", ""
	c.servers = nil
	c.characters = [2]CharacterSlot{}
	c.runGate = GateHandoff{}
	c.worldEntry = WorldEntry{}
	c.loginNoticeText = ""
	c.loginNoticePending = false
	c.playerEntry = PlayerEntry{}
	c.playerAbility = PlayerAbility{}
	c.actionSpeed = ActionSpeed{}
	c.actors.Reset()
	c.movementPending = false
	c.movementPendingSince = time.Time{}
	c.movementFailUntil = time.Time{}
	c.movementAnimationIdle = true
	c.movementDizzyUntil = time.Time{}
	c.lastError = nil
	c.state = StateAuthenticating
	return nil
}

func (c *Controller) SelectServer(name string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateServerSelection {
		return fmt.Errorf("clientflow: server selection is not valid in state %s", c.state)
	}
	name = strings.TrimSpace(name)
	found := false
	for _, option := range c.servers {
		if option.Name == name {
			found = true
			break
		}
	}
	if !found {
		return fmt.Errorf("clientflow: server %q is not in the received server list", name)
	}
	// A new server selection invalidates every character/game-entry value
	// received from the previously selected server before the next response.
	c.certification = 0
	c.character = ""
	c.characters = [2]CharacterSlot{}
	c.runGate = GateHandoff{}
	c.worldEntry = WorldEntry{}
	c.playerEntry = PlayerEntry{}
	c.actors.Reset()
	c.movementPending = false
	c.movementFailUntil = time.Time{}
	c.movementAnimationIdle = true
	c.movementDizzyUntil = time.Time{}
	if err := c.transport.SendSelectServer(name); err != nil {
		return c.fail(err)
	}
	c.server = name
	c.pending = pendingServerSelection
	c.state = StateCharacterLoading
	c.lastError = nil
	return nil
}

// RegisterAccount follows Delphi TLoginScene.CheckUserEntrys/NewAccountOk.
// Registration is a separate path: it never gates the built-in 123456 test login.
// ChangePassword follows Delphi TLoginScene.ChgpwOk and CM_CHANGEPASSWORD.
func (c *Controller) ChangePassword(account, currentPassword, newPassword, confirmation string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateConnected {
		return fmt.Errorf("clientflow: password change is not valid in state %s", c.state)
	}
	account = strings.ToLower(strings.TrimSpace(account))
	if account == "" || currentPassword == "" || newPassword == "" {
		return errors.New("clientflow: account and password fields are required")
	}
	if newPassword != confirmation {
		return errors.New("clientflow: new password confirmation does not match")
	}
	if len(newPassword) < 3 {
		return errors.New("clientflow: new password must contain at least 3 characters")
	}
	if err := c.transport.SendChangePassword(account, currentPassword, newPassword); err != nil {
		return c.fail(err)
	}
	c.state = StateChangingPassword
	c.lastError = nil
	return nil
}

func (c *Controller) RegisterAccount(reg clientnet.AccountRegistration) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateConnected {
		return fmt.Errorf("clientflow: account registration is not valid in state %s", c.state)
	}
	if len(strings.TrimSpace(reg.Account)) < 3 {
		return errors.New("clientflow: account name must contain at least 3 characters")
	}
	if len(reg.Password) < 3 {
		return errors.New("clientflow: password must contain at least 3 characters")
	}
	if reg.Password != reg.ConfirmPassword {
		return errors.New("clientflow: password confirmation does not match")
	}
	if strings.TrimSpace(reg.Quiz) == "" || strings.TrimSpace(reg.Answer) == "" ||
		strings.TrimSpace(reg.Quiz2) == "" || strings.TrimSpace(reg.Answer2) == "" ||
		strings.TrimSpace(reg.UserName) == "" || strings.TrimSpace(reg.SSNo) == "" {
		return errors.New("clientflow: Delphi registration requires name, identity number and both security questions/answers")
	}
	if !validDelphiSSNo(reg.SSNo) {
		return errors.New("clientflow: identity number must match Delphi's 6-7 digit format")
	}
	if !validDelphiBirthday(reg.BirthDay) {
		return errors.New("clientflow: birthday must be year/month/day within Delphi's allowed range")
	}
	reg.Account = strings.ToLower(strings.TrimSpace(reg.Account))
	reg.UserName = strings.TrimSpace(reg.UserName)
	reg.Quiz = strings.TrimSpace(reg.Quiz)
	reg.Answer = strings.TrimSpace(reg.Answer)
	reg.Quiz2 = strings.TrimSpace(reg.Quiz2)
	reg.Answer2 = strings.TrimSpace(reg.Answer2)
	if err := c.transport.SendCreateAccount(reg); err != nil {
		return c.fail(err)
	}
	c.state = StateRegisteringAccount
	c.lastError = nil
	return nil
}

func validDelphiSSNo(value string) bool {
	parts := strings.Split(strings.TrimSpace(value), "-")
	if len(parts) != 2 || len(parts[0]) != 6 || len(parts[1]) != 7 {
		return false
	}
	month, errMonth := strconv.Atoi(parts[0][2:4])
	day, errDay := strconv.Atoi(parts[0][4:6])
	sex, errSex := strconv.Atoi(parts[1][:1])
	return errMonth == nil && errDay == nil && errSex == nil &&
		month >= 1 && month <= 12 && day >= 1 && day <= 31 && sex >= 1 && sex <= 2
}

func validDelphiBirthday(value string) bool {
	parts := strings.Split(strings.TrimSpace(value), "/")
	if len(parts) != 3 {
		return false
	}
	year, errYear := strconv.Atoi(parts[0])
	month, errMonth := strconv.Atoi(parts[1])
	day, errDay := strconv.Atoi(parts[2])
	return errYear == nil && errMonth == nil && errDay == nil &&
		year > 1890 && year <= 2101 && month >= 1 && month <= 12 && day >= 1 && day <= 31
}

func (c *Controller) CreateCharacter(name, hair, job, sex string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateCharacterSelection {
		return fmt.Errorf("clientflow: character creation is not valid in state %s", c.state)
	}
	if strings.TrimSpace(name) == "" {
		return errors.New("clientflow: character name is required")
	}
	// The pinned Delphi client has exactly two character slots. Do not send
	// CM_NEWCHR when both server-reported slots are occupied.
	hasFreeSlot := false
	for _, slot := range c.characters {
		if !slot.Valid {
			hasFreeSlot = true
			break
		}
	}
	if !hasFreeSlot {
		return errors.New("clientflow: account already has the maximum of two characters")
	}
	// Values mirror IntroScn.pas: hair is 1..5, job is 0..2, sex is 0..1.
	if !oneOf(hair, "1", "2", "3", "4", "5") {
		return fmt.Errorf("clientflow: invalid hair value %q", hair)
	}
	if !oneOf(job, "0", "1", "2") {
		return fmt.Errorf("clientflow: invalid job value %q", job)
	}
	if !oneOf(sex, "0", "1") {
		return fmt.Errorf("clientflow: invalid sex value %q", sex)
	}
	if err := c.transport.SendCreateCharacter(c.account, strings.TrimSpace(name), hair, job, sex); err != nil {
		return c.fail(err)
	}
	c.pending = pendingCharacterCreate
	c.state = StateCharacterLoading
	c.lastError = nil
	return nil
}

func oneOf(value string, allowed ...string) bool {
	for _, candidate := range allowed {
		if value == candidate {
			return true
		}
	}
	return false
}

func (c *Controller) DeleteCharacter(name string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateCharacterSelection {
		return fmt.Errorf("clientflow: character deletion is not valid in state %s", c.state)
	}
	if !c.hasCharacter(name) {
		return fmt.Errorf("clientflow: character %q is not in the received character list", name)
	}
	if err := c.transport.SendDeleteCharacter(name); err != nil {
		return c.fail(err)
	}
	c.pending = pendingCharacterDelete
	c.state = StateCharacterLoading
	c.lastError = nil
	return nil
}

func (c *Controller) SelectCharacter(name string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if c.state != StateCharacterSelection {
		return fmt.Errorf("clientflow: character selection is not valid in state %s", c.state)
	}
	if !c.hasCharacter(name) {
		return fmt.Errorf("clientflow: character %q is not in the received character list", name)
	}
	if err := c.transport.SendSelectCharacter(c.account, name); err != nil {
		return c.fail(err)
	}
	c.character = name
	c.pending = pendingCharacterSelection
	c.state = StateAwaitingRunGate
	c.lastError = nil
	return nil
}

func (c *Controller) hasCharacter(name string) bool {
	for _, slot := range c.characters {
		if slot.Valid && slot.Name == name {
			return true
		}
	}
	return false
}

// HandleEvent advances the state machine for one decoded server message.
func (c *Controller) HandleEvent(event clientnet.Event) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	if event.Control != "" {
		if event.Control == "=DIG" {
			if c.state == StateInGame && c.playerEntry.RecogID != 0 {
				c.playerEntry.DigFragment = true
			}
			return nil
		}
		if strings.HasPrefix(event.Control, "+") {
			code := strings.SplitN(strings.TrimPrefix(event.Control, "+"), "/", 2)[0]
			switch code {
			case "GOOD":
				c.movementPending = false
				c.movementPendingSince = time.Time{}
				c.movementFailUntil = time.Time{}
			case "LNG":
				// Delphi SKILL_ERGUM toggles ThrustingOnOff and emits +LNG.
				if c.state == StateInGame && c.playerEntry.RecogID != 0 {
					c.playerEntry.ThrustingEnabled = true
				}
			case "ULNG":
				if c.state == StateInGame && c.playerEntry.RecogID != 0 {
					c.playerEntry.ThrustingEnabled = false
				}
			case "FAIL":
				// Delphi ActionFailed clears the pending action and local
				// actor animation, then blocks another action for 1000ms.
				c.movementPending = false
				c.movementPendingSince = time.Time{}
				c.movementFailUntil = time.Now().Add(time.Second)
				if c.playerEntry.RecogID != 0 {
					c.playerEntry.ActionIdent = wire.SMTurn
					c.playerEntry.ActionRevision++
				}
			}
		}
		return nil
	}
	msg := event.Message
	// SM_PLAYER_ACTION_SPEED overloads Recog with a percentage, not an actor ID.
	// These server packets overload Recog with player statistics, not actor IDs.
	if c.state == StateInGame &&
		msg.Ident != wire.SMPlayerActionSpeed &&
		msg.Ident != wire.SMAbility &&
		msg.Ident != wire.SMWeightChanged &&
		msg.Recog != 0 && msg.Recog != c.playerEntry.RecogID {
		c.actors.Apply(event)
	}
	switch msg.Ident {
	case wire.SMAbility:
		// Delphi TAbility is a packed 50-byte record. MarfaGo appends
		// HitPoint/SpeedPoint/BonusPoint/Gold, signed HitSpeed, and five
		// resistance/recovery values; retain only fields actually present.
		body := []byte(event.Body)
		if len(body) < 50 {
			return fmt.Errorf("clientflow: SM_ABILITY body has %d decoded bytes, need at least 50", len(body))
		}
		a := PlayerAbility{
			Level: binary.LittleEndian.Uint16(body[0:2]),
			AC: binary.LittleEndian.Uint32(body[2:6]),
			MAC: binary.LittleEndian.Uint32(body[6:10]),
			DC: binary.LittleEndian.Uint32(body[10:14]),
			MC: binary.LittleEndian.Uint32(body[14:18]),
			SC: binary.LittleEndian.Uint32(body[18:22]),
			// Delphi TAbility packed order is HP, MP, MaxHP, MaxMP.
			HP: binary.LittleEndian.Uint16(body[22:24]),
			MP: binary.LittleEndian.Uint16(body[24:26]),
			MaxHP: binary.LittleEndian.Uint16(body[26:28]),
			MaxMP: binary.LittleEndian.Uint16(body[28:30]),
			Exp: binary.LittleEndian.Uint32(body[30:34]),
			MaxExp: binary.LittleEndian.Uint32(body[34:38]),
			Weight: binary.LittleEndian.Uint16(body[38:40]),
			MaxWeight: binary.LittleEndian.Uint16(body[40:42]),
			WearWeight: binary.LittleEndian.Uint16(body[42:44]),
			MaxWearWeight: binary.LittleEndian.Uint16(body[44:46]),
			HandWeight: binary.LittleEndian.Uint16(body[46:48]),
			MaxHandWeight: binary.LittleEndian.Uint16(body[48:50]),
		}
		if len(body) >= 62 {
			a.HitPoint = binary.LittleEndian.Uint16(body[50:52])
			a.SpeedPoint = binary.LittleEndian.Uint16(body[52:54])
			a.BonusPoint = binary.LittleEndian.Uint16(body[54:56])
			a.Gold = binary.LittleEndian.Uint32(body[56:60])
			a.HitSpeed = int16(binary.LittleEndian.Uint16(body[60:62]))
		}
		if len(body) >= 72 {
			a.AntiMagic = binary.LittleEndian.Uint16(body[62:64])
			a.AntiPoison = binary.LittleEndian.Uint16(body[64:66])
			a.PoisonRecover = binary.LittleEndian.Uint16(body[66:68])
			a.HealthRecover = binary.LittleEndian.Uint16(body[68:70])
			a.SpellRecover = binary.LittleEndian.Uint16(body[70:72])
		}
		c.playerAbility = a

	case wire.SMWeightChanged:
		// Delphi ClMain.pas updates Weight/ WearWeight/ HandWeight from
		// Recog/Param/Tag; maxima are supplied by the TAbility record.
		c.playerAbility.Weight = uint16(msg.Recog)
		c.playerAbility.WearWeight = msg.Param
		c.playerAbility.HandWeight = msg.Tag

	case wire.SMPlayerActionSpeed:
		// MarfaGo sends percentages in Recog/Param and class-specific spell
		// intervals in Tag/Series. Keep this server-owned; do not locally
		// alter action dispatch timing based on display settings.
		movePercent, attackPercent := int(msg.Recog), int(msg.Param)
		wizardSpell, taoistSpell := int(msg.Tag), int(msg.Series)
		if movePercent >= 10 && movePercent <= 300 && attackPercent >= 10 && attackPercent <= 300 &&
			wizardSpell > 0 && taoistSpell > 0 {
			c.actionSpeed = ActionSpeed{
				MovePercent: movePercent, AttackPercent: attackPercent,
				WizardSpellIntervalMS: wizardSpell, TaoistSpellIntervalMS: taoistSpell,
			}
		}

	case wire.SMPassOKSelectServer:
		if c.state != StateAuthenticating {
			return nil // Ignore a delayed login response from an earlier attempt.
		}
		servers, err := ParseServerList(msg, event.Body)
		if err != nil {
			return c.fail(err)
		}
		c.servers = servers
		c.pending = pendingNone
		c.state = StateServerSelection
		c.lastError = nil

	case wire.SMChgPasswdSuccess:
		if c.state != StateChangingPassword {
			return nil // Ignore a delayed response from a completed password-change attempt.
		}
		c.state = StateConnected
		c.lastError = nil

	case wire.SMChgPasswdFail:
		if c.state != StateChangingPassword {
			return nil
		}
		c.state = StateConnected
		return c.setError(fmt.Errorf("clientflow: password change rejected (code %d)", msg.Recog))

	case wire.SMNewIDSuccess:
		if c.state != StateRegisteringAccount {
			return nil // Ignore a delayed response from a completed registration attempt.
		}
		c.state = StateConnected
		c.lastError = nil

	case wire.SMNewIDFail:
		if c.state != StateRegisteringAccount {
			return nil
		}
		c.state = StateConnected
		return c.setError(fmt.Errorf("clientflow: account registration rejected (code %d)", msg.Recog))

	case wire.SMPasswdFail, wire.SMIDNotFound:
		if c.state != StateAuthenticating {
			return nil
		}
		return c.fail(fmt.Errorf("clientflow: login rejected (message %d, code %d)", msg.Ident, msg.Recog))

	case wire.SMSelectServerOK:
		if c.state != StateCharacterLoading || c.pending != pendingServerSelection {
			return nil // Ignore an unsolicited or stale server-selection response.
		}
		// Do not let a delayed/retried server response inherit character state.
		c.character = ""
		c.characters = [2]CharacterSlot{}
		c.runGate = GateHandoff{}
		handoff, err := ParseSelectServerHandoff(msg, event.Body)
		if err != nil {
			return c.fail(err)
		}
		c.certification = int32(handoff.Certification)
		// The embedded MarfaGo runtime intentionally keeps one TCP session
		// alive across login, server selection and character selection.
		// Its CM_QUERYCHR handler accepts the same account/cert tuple without
		// requiring a Delphi-style socket reconnect.
		if err := c.transport.SendQueryCharacters(c.account, c.certification); err != nil {
			return c.fail(err)
		}
		c.pending = pendingCharacterQuery
		c.state = StateCharacterLoading
		c.lastError = nil

	case wire.SMQueryChr:
		if c.state != StateCharacterLoading || c.pending != pendingCharacterQuery {
			return nil
		}
		characters, err := ParseCharacterList(msg, event.Body)
		if err != nil {
			return c.fail(err)
		}
		c.characters = characters
		c.pending = pendingNone
		c.state = StateCharacterSelection
		c.lastError = nil

	case wire.SMQueryChrFail:
		if c.state != StateCharacterLoading || c.pending != pendingCharacterQuery {
			return nil
		}
		c.pending = pendingNone
		c.certification = 0
		c.character = ""
		c.characters = [2]CharacterSlot{}
		c.runGate = GateHandoff{}
		c.state = StateServerSelection
		return c.setError(fmt.Errorf("clientflow: server rejected character-list request (code %d)", msg.Recog))

	case wire.SMNewChrSuccess:
		if c.state != StateCharacterLoading || c.pending != pendingCharacterCreate {
			return nil
		}
		if err := c.transport.SendQueryCharacters(c.account, c.certification); err != nil {
			return c.fail(err)
		}
		c.pending = pendingCharacterQuery
		c.state = StateCharacterLoading
		c.lastError = nil

	case wire.SMDelChrSuccess:
		if c.state != StateCharacterLoading || c.pending != pendingCharacterDelete {
			return nil
		}
		if err := c.transport.SendQueryCharacters(c.account, c.certification); err != nil {
			return c.fail(err)
		}
		c.pending = pendingCharacterQuery
		c.state = StateCharacterLoading
		c.lastError = nil

	case wire.SMNewChrFail:
		if c.state != StateCharacterLoading || c.pending != pendingCharacterCreate {
			return nil
		}
		c.pending = pendingNone
		c.state = StateCharacterSelection
		return c.setError(fmt.Errorf("clientflow: character operation failed (message %d, code %d)", msg.Ident, msg.Recog))

	case wire.SMDelChrFail:
		if c.state != StateCharacterLoading || c.pending != pendingCharacterDelete {
			return nil
		}
		c.pending = pendingNone
		c.state = StateCharacterSelection
		return c.setError(fmt.Errorf("clientflow: character operation failed (message %d, code %d)", msg.Ident, msg.Recog))

	case wire.SMStartPlay:
		if c.state != StateAwaitingRunGate || c.pending != pendingCharacterSelection {
			return nil
		}
		handoff, err := ParseRunGateHandoff(msg, event.Body)
		if err != nil {
			return c.fail(err)
		}
		c.runGate = handoff
		// MarfaGo's Android runtime returns its configured listener address
		// here and expects **runlogin on the existing connection. Do not dial
		// a second socket: the server's handoff handler supports both models.
		if err := c.transport.SendRunLogin(c.account, c.character, c.certification, DelphiClientVersion, DelphiRunLoginCode); err != nil {
			return c.fail(err)
		}
		c.pending = pendingRunLogin
		c.state = StateEnteringGame
		c.lastError = nil

	case wire.SMStartFail:
		if (c.state != StateAwaitingRunGate || c.pending != pendingCharacterSelection) &&
			(c.state != StateEnteringGame || c.pending != pendingRunLogin) {
			return nil // Ignore an obsolete game-entry failure after the attempt has ended.
		}
		// Delphi ClMain.pas handles SM_STARTFAIL with ClientGetSelectServer(),
		// returning to the server-selection dialog rather than the character list.
		// Drop the failed character/handoff so a later attempt cannot reuse it.
		c.character = ""
		c.runGate = GateHandoff{}
		c.worldEntry = WorldEntry{}
		c.playerEntry = PlayerEntry{}
		c.pending = pendingNone
		c.state = StateServerSelection
		return c.setError(fmt.Errorf("clientflow: server rejected game entry (code %d)", msg.Recog))

	case wire.SMLogon:
		if c.state != StateInGame {
			return nil
		}
		if len(event.Body) < 16 {
			return c.fail(fmt.Errorf("clientflow: SM_LOGON body has %d decoded bytes, need 16", len(event.Body)))
		}
		body := []byte(event.Body)
		series := msg.Series
		tag1 := int32(binary.LittleEndian.Uint32(body[8:12]))
		sex := uint8(0)
		for _, slot := range c.characters {
			if slot.Valid && slot.Name == c.character {
				sex = uint8(slot.Sex)
				break
			}
		}
		c.playerEntry = PlayerEntry{
			RecogID: msg.Recog,
			X: int(msg.Param), Y: int(msg.Tag),
			Direction: uint8(series & 0xff), Light: uint8(series >> 8), Sex: sex,
			Feature: int32(binary.LittleEndian.Uint32(body[0:4])),
			Race: uint8(body[0]), Weapon: uint8(body[1]), Hair: uint8(body[2]), Dress: uint8(body[3]),
			Status: int32(binary.LittleEndian.Uint32(body[4:8])),
			Tag1: tag1,
			Tag2: int32(binary.LittleEndian.Uint32(body[12:16])),
			AllowGroup: uint8(tag1) == 1,
			ActionRevision: 1,
		}

	case wire.SMFeatureChanged:
		if c.state != StateInGame || c.playerEntry.RecogID == 0 || msg.Recog != c.playerEntry.RecogID {
			return nil
		}
		// ClMain.pas reconstructs the 32-bit feature from Param/Tag and
		// the extended status from Series. Keep the byte fields in sync.
		feature := int32(uint32(msg.Param) | uint32(msg.Tag)<<16)
		c.playerEntry.Feature = feature
		c.playerEntry.Race = uint8(feature)
		c.playerEntry.Weapon = uint8(uint32(feature) >> 8)
		c.playerEntry.Hair = uint8(uint32(feature) >> 16)
		c.playerEntry.Dress = uint8(uint32(feature) >> 24)
		c.playerEntry.Status = int32(msg.Series)

	case wire.SMTurn, wire.SMMoveFail, wire.SMWalk, wire.SMSitdown, wire.SMRun, wire.SMHorseRun, wire.SMBackStep,
		wire.SMThrow, wire.SMRush, wire.SMRushKung, wire.SMHit, wire.SMHeavyHit, wire.SMBigHit,
		wire.SMSpell, wire.SMPowerHit, wire.SMLongHit, wire.SMWideHit, wire.SMFireHit,
		wire.SMCrsHit, wire.SMTwinHit, wire.SMStruck, wire.SMDeath, wire.SMNowDeath,
		wire.SMSkeleton, wire.SMAlive, wire.SMDigUp:
		if c.state != StateInGame || c.playerEntry.RecogID == 0 || msg.Recog != c.playerEntry.RecogID {
			return nil
		}
		c.playerEntry.X, c.playerEntry.Y = int(msg.Param), int(msg.Tag)
		c.playerEntry.Direction = uint8(msg.Series & 0xff)
		c.playerEntry.Light = uint8(msg.Series >> 8)
		c.playerEntry.ActionIdent = msg.Ident
		c.playerEntry.HitEffectEnabled = msg.Ident == wire.SMLongHit
		c.playerEntry.HitEffectNumber = 0
		c.playerEntry.MagLight = 0
		if c.playerEntry.HitEffectEnabled {
			c.playerEntry.HitEffectNumber = 2
			c.playerEntry.MagLight = 2
		}
		c.playerEntry.ActionRevision++
		if msg.Ident == wire.SMRush {
			// Actor.pas starts with m_nRushDir=0 (left), then toggles
			// between ActRushLeft and ActRushRight on each SM_RUSH.
			c.playerEntry.RushRight = !c.playerEntry.RushRight
		}
		if msg.Ident == wire.SMMoveFail {
			// Delphi calls ActionFailed on SM_MOVEFAIL as well as +FAIL:
			// release the pending action and apply its one-second fail lock.
			c.movementPending = false
			c.movementPendingSince = time.Time{}
			c.movementFailUntil = time.Now().Add(time.Second)
			c.playerEntry.ActionIdent = wire.SMTurn
		}
		if msg.Ident == wire.SMAlive {
			c.playerEntry.ActionIdent = 0
		}

	case wire.SMSendNotice:
		// Delphi ClientGetSendNotice splits decoded text on ASCII ESC (0x1b),
		// displays a modal [mbOk] dialog, then sends CM_LOGINNOTICEOK.
		// Keep the handshake pending until the UI explicitly confirms it.
		c.loginNoticeText = strings.ReplaceAll(event.Body, "\x1b", "\n")
		c.loginNoticePending = true

	case wire.SMNewMap:
		if (c.state == StateEnteringGame && c.pending == pendingRunLogin) || c.state == StateInGame {
			// Delphi ClMain.pas passes SM_NEWMAP Param/Tag/Series as map X/Y/darkness
			// and decodes its body as the map filename before PlayScene.SendMsg.
			c.movementPending = false
			c.movementPendingSince = time.Time{}
			c.movementAnimationIdle = true
			c.movementDizzyUntil = time.Time{}
			c.actors.Reset()
			c.worldEntry = WorldEntry{MapName: strings.TrimSpace(event.Body), X: int(msg.Param), Y: int(msg.Tag), Darkness: int(msg.Series)}
			if c.playerEntry.RecogID != 0 {
				c.playerEntry.X, c.playerEntry.Y = int(msg.Param), int(msg.Tag)
			}
			c.pending = pendingNone
			c.state = StateInGame
			c.lastError = nil
		}
	}
	return nil
}

// Poll drains currently available events without waiting. Call it from the
// game update loop; socket reads and writes remain on clientnet goroutines.
func (c *Controller) Poll() int {
	processed := 0
	for processed < 128 {
		if c.eventsClosed {
			break
		}
		select {
		case event, ok := <-c.events:
			if !ok {
				c.mu.Lock()
				c.eventsClosed = true
				c.markDisconnected(ErrTransportClosed)
				c.mu.Unlock()
				return c.pollError(processed)
			}
			_ = c.HandleEvent(event)
			processed++
		default:
			processed = c.pollError(processed)
			return processed
		}
	}
	return c.pollError(processed)
}

func (c *Controller) pollError(processed int) int {
	c.mu.Lock()
	defer c.mu.Unlock()
	select {
	case err := <-c.errors:
		if err != nil {
			c.markDisconnected(err)
		}
	default:
		select {
		case <-c.done:
			c.markDisconnected(ErrTransportClosed)
		default:
		}
	}
	return processed
}

// ErrMovementPending means the previous movement command has not yet been
// acknowledged by Delphi's +GOOD/+FAIL control frame.
var ErrMovementPending = errors.New("clientflow: movement awaits server action confirmation")

// ErrMovementFailLocked mirrors Delphi ActionFailLock for one second after +FAIL.
var ErrMovementFailLocked = errors.New("clientflow: movement temporarily locked after server rejection")

// ErrTransportClosed marks an orderly transport shutdown without a socket error.
var ErrTransportClosed = errors.New("clientflow: transport closed")

// markDisconnected invalidates all state that belongs to the dead TCP session.
// It is called with c.mu held by Poll/pollError.
func (c *Controller) markDisconnected(cause error) {
	c.pending = pendingNone
	c.movementPending = false
	c.movementFailUntil = time.Time{}
	c.actors.Reset()
	c.certification = 0
	c.server = ""
	c.character = ""
	c.servers = nil
	c.characters = [2]CharacterSlot{}
	c.runGate = GateHandoff{}
	c.state = StateDisconnected
	if cause != nil {
		c.lastError = fmt.Errorf("clientflow: network: %w", cause)
	}
}

func (c *Controller) fail(err error) error {
	c.pending = pendingNone
	c.movementPending = false
	c.movementFailUntil = time.Time{}
	c.state = StateFailed
	c.lastError = err
	return err
}

func (c *Controller) setError(err error) error {
	c.lastError = err
	return err
}
