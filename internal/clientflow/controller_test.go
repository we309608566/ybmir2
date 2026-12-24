package clientflow

import (
	"encoding/binary"
	"errors"
	"reflect"
	"strings"
	"testing"
	"time"

	"github.com/we309608566/ybmir2/internal/clientnet"
	wire "github.com/guozi9999/marfago/clientprotocol"
)

type movementCall struct {
	ident uint16
	x, y int
	direction uint16
}

type fakeTransport struct {
	events chan clientnet.Event
	errors chan error
	done   chan struct{}
	calls  []string
	moves  []movementCall
	hits   []movementCall
	skillSpells []movementCall
}

func newFakeTransport() *fakeTransport {
	return &fakeTransport{events: make(chan clientnet.Event, 16), errors: make(chan error, 1), done: make(chan struct{})}
}
func (f *fakeTransport) SendLogin(a, p string) error { f.calls = append(f.calls, "login:"+a); return nil }
func (f *fakeTransport) SendCreateAccount(reg clientnet.AccountRegistration) error { f.calls = append(f.calls, "register:"+reg.Account); return nil }
func (f *fakeTransport) SendChangePassword(a, old, next string) error { f.calls = append(f.calls, "changepw:"+a+":"+old+":"+next); return nil }
func (f *fakeTransport) SendSelectServer(s string) error { f.calls = append(f.calls, "server:"+s); return nil }
func (f *fakeTransport) SendQueryCharacters(a string, cert int32) error { f.calls = append(f.calls, "query:"+a); return nil }
func (f *fakeTransport) SendCreateCharacter(a, n, h, j, s string) error { f.calls = append(f.calls, "create:"+n); return nil }
func (f *fakeTransport) SendDeleteCharacter(n string) error { f.calls = append(f.calls, "delete:"+n); return nil }
func (f *fakeTransport) SendSelectCharacter(a, n string) error { f.calls = append(f.calls, "select:"+n); return nil }
func (f *fakeTransport) SendLoginNoticeOK() error { f.calls = append(f.calls, "login-notice-ok"); return nil }
func (f *fakeTransport) SendMove(ident uint16, x, y int, direction uint16) error {
	f.moves = append(f.moves, movementCall{ident: ident, x: x, y: y, direction: direction})
	return nil
}
func (f *fakeTransport) SendHit(ident uint16, x, y int, direction uint16) error {
	f.hits = append(f.hits, movementCall{ident: ident, x: x, y: y, direction: direction})
	return nil
}
func (f *fakeTransport) SendSkillSpell(skillID uint16, direction uint16) error {
	f.skillSpells = append(f.skillSpells, movementCall{ident: skillID, direction: direction})
	return nil
}
func (f *fakeTransport) SendRunLogin(a, n string, cert int32, version, code int) error {
	f.calls = append(f.calls, "runlogin:"+n)
	if version != DelphiClientVersion || code != DelphiRunLoginCode { return errors.New("wrong Delphi runlogin constants") }
	return nil
}
func (f *fakeTransport) Events() <-chan clientnet.Event { return f.events }
func (f *fakeTransport) Errors() <-chan error { return f.errors }
func (f *fakeTransport) Done() <-chan struct{} { return f.done }

func event(id uint16, series uint16, body string) clientnet.Event {
	return clientnet.Event{Message: wire.MakeDefaultMsg(id, 0, 0, 0, series), Body: body}
}

func TestControllerLoginToGameEntry(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	if err := controller.Login("Hero", "secret"); err != nil { t.Fatal(err) }
	if controller.State() != StateAuthenticating { t.Fatalf("state = %s", controller.State()) }

	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if controller.State() != StateServerSelection { t.Fatalf("state = %s", controller.State()) }
	if err := controller.SelectServer("Main"); err != nil { t.Fatal(err) }

	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/1234/")); err != nil { t.Fatal(err) }
	if controller.State() != StateCharacterLoading { t.Fatalf("state = %s", controller.State()) }
	if controller.certification != 1234 { t.Fatalf("certification = %d", controller.certification) }

	body := "*Warrior/0/1/20/0/Mage/1/2/10/1/"
	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, body)); err != nil { t.Fatal(err) }
	if controller.State() != StateCharacterSelection { t.Fatalf("state = %s", controller.State()) }
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if controller.State() != StateAwaitingRunGate { t.Fatalf("state = %s, want awaiting-run-gate", controller.State()) }
	// A map packet before SM_STARTPLAY must not falsely mark the client in-game.
	premature := clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 11, 12, 3), Body: "premature"}
	if err := controller.HandleEvent(premature); err != nil { t.Fatal(err) }
	if controller.State() != StateAwaitingRunGate { t.Fatalf("premature map changed state to %s", controller.State()) }
	if got := controller.WorldEntry(); got.MapName != "" { t.Fatalf("premature map packet was stored: %+v", got) }

	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if controller.State() != StateEnteringGame { t.Fatalf("state = %s", controller.State()) }
	entered := clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 321, 654, 2), Body: "M2"}
	if err := controller.HandleEvent(entered); err != nil { t.Fatal(err) }
	if controller.State() != StateInGame { t.Fatalf("state = %s", controller.State()) }
	if got := controller.WorldEntry(); got != (WorldEntry{MapName: "M2", X: 321, Y: 654, Darkness: 2}) {
		t.Fatalf("world entry = %+v, want map M2 at (321,654), darkness 2", got)
	}

	want := []string{"login:hero", "server:Main", "query:hero", "select:Warrior", "runlogin:Warrior"}
	if !reflect.DeepEqual(transport.calls, want) { t.Fatalf("calls = %#v, want %#v", transport.calls, want) }
}


func TestControllerCapturesDelphiLogonPlayerDescriptor(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("Main"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/1234/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, "Warrior/0/1/20/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message:wire.MakeDefaultMsg(wire.SMNewMap,0,321,654,2),Body:"M2"}); err != nil { t.Fatal(err) }
	body := make([]byte,16)
	binary.LittleEndian.PutUint32(body[0:4],0x12345678)
	binary.LittleEndian.PutUint32(body[4:8],0x01020304)
	binary.LittleEndian.PutUint32(body[8:12],0x00000101)
	binary.LittleEndian.PutUint32(body[12:16],0x11223344)
	msg := wire.MakeDefaultMsg(wire.SMLogon,77,321,654,uint16(5 | (9 << 8)))
	if err := controller.HandleEvent(clientnet.Event{Message:msg,Body:string(body)}); err != nil { t.Fatal(err) }
	want := PlayerEntry{RecogID:77,X:321,Y:654,Direction:5,Light:9,Sex:1,Feature:0x12345678,Race:0x78,Weapon:0x56,Hair:0x34,Dress:0x12,Status:0x01020304,Tag1:1,Tag2:0x11223344,AllowGroup:true}
	if got:=controller.PlayerEntry(); got!=want { t.Fatalf("player entry = %+v, want %+v",got,want) }
}

func TestControllerParsesDelphiAbilityAndSignedHitSpeed(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	body := make([]byte, 72)
	binary.LittleEndian.PutUint16(body[0:2], 35)
	binary.LittleEndian.PutUint32(body[2:6], 11)
	binary.LittleEndian.PutUint32(body[6:10], 12)
	binary.LittleEndian.PutUint32(body[10:14], 13)
	binary.LittleEndian.PutUint32(body[14:18], 14)
	binary.LittleEndian.PutUint32(body[18:22], 15)
	binary.LittleEndian.PutUint16(body[22:24], 101) // HP
	binary.LittleEndian.PutUint16(body[24:26], 202) // MP
	binary.LittleEndian.PutUint16(body[26:28], 303) // MaxHP
	binary.LittleEndian.PutUint16(body[28:30], 404) // MaxMP
	binary.LittleEndian.PutUint16(body[38:40], 140)
	binary.LittleEndian.PutUint16(body[40:42], 100)
	binary.LittleEndian.PutUint16(body[42:44], 55)
	binary.LittleEndian.PutUint16(body[44:46], 50)
	binary.LittleEndian.PutUint16(body[46:48], 31)
	binary.LittleEndian.PutUint16(body[48:50], 30)
	binary.LittleEndian.PutUint16(body[60:62], uint16(65533))
	binary.LittleEndian.PutUint16(body[62:64], 7)
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMAbility, 35, 0, 0, 0), Body: string(body)}); err != nil { t.Fatal(err) }
	got := controller.PlayerAbility()
	if got.Level != 35 || got.AC != 11 || got.SC != 15 || got.HP != 101 || got.MP != 202 || got.MaxHP != 303 || got.MaxMP != 404 || got.Weight != 140 || got.MaxWeight != 100 ||
		got.WearWeight != 55 || got.MaxWearWeight != 50 || got.HandWeight != 31 || got.MaxHandWeight != 30 ||
		got.HitSpeed != -3 || got.AntiMagic != 7 {
		t.Fatalf("parsed ability = %+v", got)
	}
}

func TestControllerRejectsTruncatedAbilityRecord(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMAbility, 1, 0, 0, 0), Body: string(make([]byte, 49))}); err == nil {
		t.Fatal("expected truncated ability error")
	}
}

func TestControllerAppliesDelphiWeightChangedFields(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	controller.playerAbility = PlayerAbility{MaxWeight: 100, MaxWearWeight: 50, MaxHandWeight: 30}
	msg := wire.MakeDefaultMsg(wire.SMWeightChanged, 140, 55, 31, 0)
	if err := controller.HandleEvent(clientnet.Event{Message: msg}); err != nil { t.Fatal(err) }
	got := controller.PlayerAbility()
	if got.Weight != 140 || got.WearWeight != 55 || got.HandWeight != 31 ||
		got.MaxWeight != 100 || got.MaxWearWeight != 50 || got.MaxHandWeight != 30 {
		t.Fatalf("weight update = %+v", got)
	}
}

func TestControllerCapturesServerActionSpeed(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	msg := wire.MakeDefaultMsg(wire.SMPlayerActionSpeed, 125, 110, 640, 720)
	if err := controller.HandleEvent(clientnet.Event{Message: msg}); err != nil {
		t.Fatal(err)
	}
	want := ActionSpeed{
		MovePercent: 125, AttackPercent: 110,
		WizardSpellIntervalMS: 640, TaoistSpellIntervalMS: 720,
	}
	if got := controller.ActionSpeed(); got != want {
		t.Fatalf("action speed = %+v, want %+v", got, want)
	}
}

func TestActionSpeedPacketIsNotRegisteredAsRemoteActor(t *testing.T) {
	controller, _ := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 10, 20, 0), Body: "M2"}); err != nil { t.Fatal(err) }
	msg := wire.MakeDefaultMsg(wire.SMPlayerActionSpeed, 125, 110, 640, 720)
	if err := controller.HandleEvent(clientnet.Event{Message: msg}); err != nil { t.Fatal(err) }
	if got := controller.ActorEntries(); len(got) != 0 {
		t.Fatalf("speed packet was registered as remote actor: %+v", got)
	}
}

func TestPlayerStatPacketsAreNotRegisteredAsRemoteActors(t *testing.T) {
	controller, _ := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 10, 20, 0), Body: "M2"}); err != nil { t.Fatal(err) }
	abilityBody := make([]byte, 50)
	binary.LittleEndian.PutUint16(abilityBody[0:2], 35) // Recog=level is not an actor ID.
	messages := []clientnet.Event{
		{Message: wire.MakeDefaultMsg(wire.SMAbility, 35, 0, 0, 0), Body: string(abilityBody)},
		{Message: wire.MakeDefaultMsg(wire.SMWeightChanged, 140, 55, 31, 0)},
		{Message: wire.MakeDefaultMsg(wire.SMPlayerActionSpeed, 125, 110, 640, 720)},
	}
	for _, msg := range messages {
		if err := controller.HandleEvent(msg); err != nil { t.Fatal(err) }
	}
	if got := controller.ActorEntries(); len(got) != 0 {
		t.Fatalf("player stat packets polluted remote actor registry: %+v", got)
	}
}

func TestControllerIgnoresInvalidServerActionSpeed(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	controller.actionSpeed = ActionSpeed{MovePercent: 100, AttackPercent: 100, WizardSpellIntervalMS: 600, TaoistSpellIntervalMS: 600}
	msg := wire.MakeDefaultMsg(wire.SMPlayerActionSpeed, 0, 500, 0, 0)
	if err := controller.HandleEvent(clientnet.Event{Message: msg}); err != nil {
		t.Fatal(err)
	}
	want := ActionSpeed{MovePercent: 100, AttackPercent: 100, WizardSpellIntervalMS: 600, TaoistSpellIntervalMS: 600}
	if got := controller.ActionSpeed(); got != want {
		t.Fatalf("invalid action speed overwrote current values: %+v", got)
	}
}

func TestControllerRejectsShortLogonDescriptor(t *testing.T) {
	transport:=newFakeTransport()
	controller,_:=NewController(transport)
	if err:=controller.Login("hero","secret"); err!=nil { t.Fatal(err) }
	if err:=controller.HandleEvent(event(wire.SMPassOKSelectServer,1,"Main/1/")); err!=nil { t.Fatal(err) }
	if err:=controller.SelectServer("Main"); err!=nil { t.Fatal(err) }
	if err:=controller.HandleEvent(event(wire.SMSelectServerOK,0,"127.0.0.1/7000/1234/")); err!=nil { t.Fatal(err) }
	if err:=controller.HandleEvent(event(wire.SMQueryChr,0,"Warrior/0/1/20/0/")); err!=nil { t.Fatal(err) }
	if err:=controller.SelectCharacter("Warrior"); err!=nil { t.Fatal(err) }
	if err:=controller.HandleEvent(event(wire.SMStartPlay,0,"127.0.0.1/7000/")); err!=nil { t.Fatal(err) }
	if err:=controller.HandleEvent(clientnet.Event{Message:wire.MakeDefaultMsg(wire.SMNewMap,0,1,2,0),Body:"M2"}); err!=nil { t.Fatal(err) }
	if err:=controller.HandleEvent(clientnet.Event{Message:wire.MakeDefaultMsg(wire.SMLogon,77,1,2,0),Body:"short"}); err==nil { t.Fatal("expected truncated SM_LOGON descriptor error") }
}

func TestControllerCharacterMutationRefreshesList(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("Main"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/99/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, "Warrior/0/1/20/0/")); err != nil { t.Fatal(err) }

	if err := controller.CreateCharacter("NewHero", "2", "0", "1"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMNewChrSuccess, 0, "")); err != nil { t.Fatal(err) }
	if controller.State() != StateCharacterLoading { t.Fatalf("state = %s", controller.State()) }

	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, "Warrior/0/1/20/0/*NewHero/1/2/1/1/")); err != nil { t.Fatal(err) }
	if err := controller.DeleteCharacter("NewHero"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMDelChrSuccess, 0, "")); err != nil { t.Fatal(err) }
	if got := transport.calls[len(transport.calls)-1]; got != "query:hero" { t.Fatalf("last call = %q", got) }
}


func TestDeleteCharacterDoesNotConfuseServerDefaultMarkerWithFreezeState(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t,
		"*Warrior/0/1/20/0/Mage/1/2/10/1/")
	if err := controller.DeleteCharacter("Mage"); err != nil {
		t.Fatalf("DeleteCharacter rejected valid unmarked slot: %v", err)
	}
	if got := transport.calls[len(transport.calls)-1]; got != "delete:Mage" {
		t.Fatalf("last call = %q, want delete:Mage", got)
	}
	if controller.State() != StateCharacterLoading {
		t.Fatalf("state = %s, want character-loading", controller.State())
	}
}

func TestControllerRejectsUnlistedSelections(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("unknown"); err == nil { t.Fatal("expected invalid state") }
	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("unknown"); err == nil { t.Fatal("expected unknown server to be rejected") }
}

func TestControllerNetworkFailureDisconnects(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	transport.errors <- errors.New("broken pipe")
	controller.Poll()
	if controller.State() != StateDisconnected { t.Fatalf("state = %s", controller.State()) }
	if controller.LastError() == nil { t.Fatal("expected network error") }
}

func TestControllerPollConsumesQueuedServerEvents(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	transport.events <- event(wire.SMPassOKSelectServer, 1, "Main/1/")
	if processed := controller.Poll(); processed != 1 {
		t.Fatalf("Poll() processed %d events, want 1", processed)
	}
	if controller.State() != StateServerSelection {
		t.Fatalf("state = %s, want server-selection", controller.State())
	}
}

func TestControllerPollKeepsSocketErrorWhenEventStreamCloses(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	transport.errors <- errors.New("connection reset")
	close(transport.events)
	controller.Poll()
	if controller.State() != StateDisconnected {
		t.Fatalf("state = %s, want disconnected", controller.State())
	}
	if controller.LastError() == nil {
		t.Fatal("expected the socket error to be retained")
	}
}

func TestControllerStartFailReturnsToServerSelection(t *testing.T) {
	controller, _ := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil {
		t.Fatal(err)
	}
	if controller.State() != StateAwaitingRunGate {
		t.Fatalf("state = %s, want awaiting-run-gate", controller.State())
	}
	if err := controller.HandleEvent(event(wire.SMStartFail, 7, "")); err == nil {
		t.Fatal("expected game-entry failure to be surfaced")
	}
	if controller.State() != StateServerSelection {
		t.Fatalf("state = %s, want server-selection after SM_STARTFAIL", controller.State())
	}
	if handoff := controller.RunGate(); handoff.Address != "" || handoff.Port != 0 {
		t.Fatalf("RunGate = %+v, want cleared after SM_STARTFAIL", handoff)
	}
	if controller.LastError() == nil || !strings.Contains(controller.LastError().Error(), "game entry") {
		t.Fatalf("LastError = %v, want game-entry failure", controller.LastError())
	}
}

func TestControllerRejectsMalformedRunGateHandoffWithoutRunLogin(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("Main"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/99/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, "Warrior/0/1/20/0/")); err != nil { t.Fatal(err) }
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	before := len(transport.calls)
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/not-a-port/")); err == nil {
		t.Fatal("expected malformed run-gate handoff to fail")
	}
	if controller.State() != StateFailed { t.Fatalf("state = %s, want failed", controller.State()) }
	for _, call := range transport.calls[before:] {
		if strings.HasPrefix(call, "runlogin:") { t.Fatalf("runlogin sent after malformed handoff: %q", call) }
	}
}


func TestControllerAttackSendsSourceVerifiedCurrentTileAndDirection(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 321, 654, 2), Body: "M2"}); err != nil { t.Fatal(err) }
	body := make([]byte, 16)
	binary.LittleEndian.PutUint32(body[0:4], 0x12345678)
	binary.LittleEndian.PutUint32(body[4:8], 0x01020304)
	binary.LittleEndian.PutUint32(body[8:12], 0x00000101)
	binary.LittleEndian.PutUint32(body[12:16], 0x11223344)
	logon := wire.MakeDefaultMsg(wire.SMLogon, 77, 321, 654, uint16(5 | (9 << 8)))
	if err := controller.HandleEvent(clientnet.Event{Message: logon, Body: string(body)}); err != nil { t.Fatal(err) }

	if err := controller.Attack(wire.CMLongHit); err != nil { t.Fatal(err) }
	if len(transport.hits) != 1 { t.Fatalf("hit calls = %#v, want one", transport.hits) }
	if got := transport.hits[0]; got != (movementCall{ident: wire.CMLongHit, x: 321, y: 654, direction: 5}) {
		t.Fatalf("hit = %+v, want current tile (321,654), direction 5", got)
	}
	if err := controller.Attack(wire.CMHit); !errors.Is(err, ErrMovementPending) {
		t.Fatalf("second attack error = %v, want action-pending", err)
	}
	if err := controller.HandleEvent(clientnet.Event{Control: "+GOOD/123"}); err != nil { t.Fatal(err) }
	if err := controller.Attack(wire.CMHit); err != nil { t.Fatalf("attack after server acknowledgement: %v", err) }
	if len(transport.hits) != 2 { t.Fatalf("hit calls after acknowledgement = %d, want 2", len(transport.hits)) }
}

func TestToggleThrustingSkillUsesDelphiSkillIDAndServerAcknowledgement(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 321, 654, 2), Body: "M2"}); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMLogon, 77, 321, 654, 5), Body: string(make([]byte, 16))}); err != nil { t.Fatal(err) }
	if err := controller.ToggleThrustingSkill(); err != nil { t.Fatal(err) }
	if len(transport.skillSpells) != 1 || transport.skillSpells[0] != (movementCall{ident: 12, direction: 5}) { t.Fatalf("skill spell calls = %+v", transport.skillSpells) }
	if controller.PlayerEntry().ThrustingEnabled { t.Fatal("toggle must wait for server acknowledgement") }
	if err := controller.HandleEvent(clientnet.Event{Control: "+LNG"}); err != nil { t.Fatal(err) }
	if !controller.PlayerEntry().ThrustingEnabled { t.Fatal("+LNG did not enable thrusting") }
	if err := controller.ToggleThrustingSkill(); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Control: "+ULNG"}); err != nil { t.Fatal(err) }
	if controller.PlayerEntry().ThrustingEnabled { t.Fatal("+ULNG did not disable thrusting") }
}

func controllerAtCharacterSelection(t *testing.T, body string) (*Controller, *fakeTransport) {
	t.Helper()
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("Main"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/99/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, body)); err != nil { t.Fatal(err) }
	return controller, transport
}

func TestCreateCharacterRejectsFullTwoSlotAccount(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t,
		"Warrior/0/1/20/0/Mage/1/2/10/1/")
	before := len(transport.calls)
	err := controller.CreateCharacter("Third", "1", "0", "0")
	if err == nil || !strings.Contains(err.Error(), "maximum of two characters") {
		t.Fatalf("CreateCharacter error = %v, want two-character limit", err)
	}
	if len(transport.calls) != before {
		t.Fatalf("CM_NEWCHR was sent despite full slots: %#v", transport.calls[before:])
	}
	if controller.State() != StateCharacterSelection {
		t.Fatalf("state = %s, want character-selection", controller.State())
	}
}

func TestCreateCharacterValidatesDelphiAppearanceValues(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	for _, args := range [][4]string{
		{"New", "0", "0", "0"},
		{"New", "1", "3", "0"},
		{"New", "1", "0", "2"},
	} {
		if err := controller.CreateCharacter(args[0], args[1], args[2], args[3]); err == nil {
			t.Fatalf("CreateCharacter%v unexpectedly succeeded", args)
		}
	}
	if len(transport.calls) != 3 {
		t.Fatalf("invalid appearance values sent protocol calls: %#v", transport.calls)
	}
	if err := controller.CreateCharacter("New", "5", "2", "1"); err != nil {
		t.Fatalf("valid Delphi appearance values rejected: %v", err)
	}
	if got := transport.calls[len(transport.calls)-1]; got != "create:New" {
		t.Fatalf("last call = %q, want create:New", got)
	}
}

func validTestRegistration() clientnet.AccountRegistration {
	return clientnet.AccountRegistration{
		Account: "NewHero", Password: "secret", ConfirmPassword: "secret",
		UserName: "Hero Name", SSNo: "900101-1234567", BirthDay: "1990/01/01",
		Quiz: "Question 1", Answer: "Answer 1",
		Quiz2: "Question 2", Answer2: "Answer 2",
	}
}

func TestControllerAccountRegistrationWaitsForServerResponse(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	reg := validTestRegistration()
	if err := controller.RegisterAccount(reg); err != nil { t.Fatal(err) }
	if controller.State() != StateRegisteringAccount { t.Fatalf("state = %s", controller.State()) }
	if !reflect.DeepEqual(transport.calls, []string{"register:NewHero"}) { t.Fatalf("calls = %#v", transport.calls) }

	if err := controller.HandleEvent(event(wire.SMNewIDSuccess, 0, "")); err != nil { t.Fatal(err) }
	if controller.State() != StateConnected { t.Fatalf("state = %s, want connected after server success", controller.State()) }
	if controller.LastError() != nil { t.Fatalf("unexpected registration error: %v", controller.LastError()) }
}

func TestControllerAccountRegistrationFailureDoesNotBlockTestLogin(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.RegisterAccount(validTestRegistration()); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMNewIDFail, 0, "")); err == nil {
		t.Fatal("expected server registration rejection")
	}
	if controller.State() != StateConnected { t.Fatalf("state = %s, want connected after rejection", controller.State()) }
	if err := controller.Login("123456", "123456"); err != nil {
		t.Fatalf("registration rejection blocked built-in test login: %v", err)
	}
	if controller.State() != StateAuthenticating { t.Fatalf("state = %s, want authenticating", controller.State()) }
}

func TestControllerRejectsInvalidDelphiRegistrationBeforeSending(t *testing.T) {
	cases := []struct{name string; mutate func(*clientnet.AccountRegistration)}{
		{"short account", func(r *clientnet.AccountRegistration) { r.Account = "ab" }},
		{"short password", func(r *clientnet.AccountRegistration) { r.Password = "ab"; r.ConfirmPassword = "ab" }},
		{"password mismatch", func(r *clientnet.AccountRegistration) { r.ConfirmPassword = "different" }},
		{"missing security answer", func(r *clientnet.AccountRegistration) { r.Answer2 = "" }},
		{"invalid identity number", func(r *clientnet.AccountRegistration) { r.SSNo = "bad" }},
		{"invalid birthday", func(r *clientnet.AccountRegistration) { r.BirthDay = "1890/01/01" }},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			transport := newFakeTransport()
			controller, _ := NewController(transport)
			reg := validTestRegistration()
			tc.mutate(&reg)
			if err := controller.RegisterAccount(reg); err == nil { t.Fatal("expected validation error") }
			if len(transport.calls) != 0 { t.Fatalf("invalid registration sent: %#v", transport.calls) }
			if controller.State() != StateConnected { t.Fatalf("state = %s", controller.State()) }
		})
	}
}

func TestControllerPasswordChangeWaitsForServerAndReturnsToLogin(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.ChangePassword("Hero", "oldpass", "newpass", "newpass"); err != nil { t.Fatal(err) }
	if controller.State() != StateChangingPassword { t.Fatalf("state = %s", controller.State()) }
	if got := transport.calls[0]; got != "changepw:hero:oldpass:newpass" { t.Fatalf("call = %q", got) }
	if err := controller.HandleEvent(event(wire.SMChgPasswdSuccess, 0, "")); err != nil { t.Fatal(err) }
	if controller.State() != StateConnected { t.Fatalf("state = %s, want connected", controller.State()) }
}

func TestControllerPasswordChangeFailureDoesNotDisconnect(t *testing.T) {
	transport := newFakeTransport()
	controller, _ := NewController(transport)
	if err := controller.ChangePassword("hero", "oldpass", "newpass", "newpass"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMChgPasswdFail, -1, "")); err == nil { t.Fatal("expected rejection") }
	if controller.State() != StateConnected { t.Fatalf("state = %s, want connected", controller.State()) }
}

func TestControllerPasswordChangeValidatesBeforeSending(t *testing.T) {
	cases := []struct{name, account, old, next, confirm string}{
		{"missing account", "", "old", "new", "new"},
		{"missing current", "hero", "", "new", "new"},
		{"mismatch", "hero", "old", "new", "other"},
		{"short new password", "hero", "old", "ab", "ab"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			transport := newFakeTransport()
			controller, _ := NewController(transport)
			if err := controller.ChangePassword(tc.account, tc.old, tc.next, tc.confirm); err == nil { t.Fatal("expected validation error") }
			if len(transport.calls) != 0 { t.Fatalf("invalid password change sent: %#v", transport.calls) }
		})
	}
}

func TestControllerSelectingAnotherServerClearsPreviousCharacterState(t *testing.T) {
	controller, _ := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil {
		t.Fatal(err)
	}
	if err := controller.HandleEvent(event(wire.SMStartFail, 7, "")); err == nil {
		t.Fatal("expected game-entry failure")
	}
	if err := controller.SelectServer("Main"); err != nil {
		t.Fatal(err)
	}
	if controller.certification != 0 {
		t.Fatalf("certification = %d, want cleared while loading another server", controller.certification)
	}
	if controller.character != "" || controller.characters != [2]CharacterSlot{} {
		t.Fatalf("stale character selection retained: character=%q slots=%+v", controller.character, controller.characters)
	}
	if handoff := controller.RunGate(); handoff.Address != "" || handoff.Port != 0 {
		t.Fatalf("stale RunGate retained: %+v", handoff)
	}
}

func TestControllerQueryCharactersFailureClearsStaleSelection(t *testing.T) {
	controller, _ := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectServer("Main"); err != nil {
		t.Fatal(err)
	}
	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/5678/")); err != nil {
		t.Fatal(err)
	}
	// Simulate stale UI values while a new character query is pending.
	controller.character = "Warrior"
	controller.characters = [2]CharacterSlot{{Name: "Warrior", Valid: true}}
	controller.runGate = GateHandoff{Address: "127.0.0.1", Port: 7001}
	if err := controller.HandleEvent(event(wire.SMQueryChrFail, 3, "")); err == nil {
		t.Fatal("expected character-query failure")
	}
	if controller.State() != StateServerSelection {
		t.Fatalf("state = %s, want server-selection", controller.State())
	}
	if controller.certification != 0 || controller.character != "" || controller.characters != [2]CharacterSlot{} {
		t.Fatalf("stale character state retained: certification=%d character=%q slots=%+v", controller.certification, controller.character, controller.characters)
	}
	if handoff := controller.RunGate(); handoff.Address != "" || handoff.Port != 0 {
		t.Fatalf("stale RunGate retained: %+v", handoff)
	}
}

func TestControllerIgnoresUnsolicitedCharacterAndGameResponses(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	beforeCalls := append([]string(nil), transport.calls...)
	beforeCharacters := controller.Characters()

	for _, response := range []clientnet.Event{
		event(wire.SMQueryChr, 0, "Intruder/0/1/1/0/"),
		event(wire.SMNewChrSuccess, 0, ""),
		event(wire.SMDelChrSuccess, 0, ""),
		event(wire.SMStartPlay, 0, "127.0.0.1/7000/"),
	} {
		if err := controller.HandleEvent(response); err != nil {
			t.Fatalf("unsolicited response %d returned error: %v", response.Message.Ident, err)
		}
	}
	if controller.State() != StateCharacterSelection {
		t.Fatalf("state = %s, want character-selection", controller.State())
	}
	if got := controller.Characters(); got != beforeCharacters {
		t.Fatalf("unsolicited response replaced character slots: got %+v want %+v", got, beforeCharacters)
	}
	if got := controller.RunGate(); got.Address != "" || got.Port != 0 {
		t.Fatalf("unsolicited SM_STARTPLAY installed RunGate: %+v", got)
	}
	if !reflect.DeepEqual(transport.calls, beforeCalls) {
		t.Fatalf("unsolicited response caused transport calls: got %#v want %#v", transport.calls, beforeCalls)
	}
}

func TestControllerIgnoresLateResponsesAfterStartFail(t *testing.T) {
	controller, transport := controllerAtCharacterSelection(t, "Warrior/0/1/20/0/")
	if err := controller.SelectCharacter("Warrior"); err != nil {
		t.Fatal(err)
	}
	if err := controller.HandleEvent(event(wire.SMStartFail, 7, "")); err == nil {
		t.Fatal("expected game-entry failure")
	}
	beforeCalls := append([]string(nil), transport.calls...)
	beforeCharacters := controller.Characters()

	for _, response := range []clientnet.Event{
		event(wire.SMStartPlay, 0, "127.0.0.1/7000/"),
		event(wire.SMQueryChr, 0, "StaleHero/0/1/1/0/"),
		event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/5678/"),
	} {
		if err := controller.HandleEvent(response); err != nil {
			t.Fatalf("late response %d returned error: %v", response.Message.Ident, err)
		}
	}
	if controller.State() != StateServerSelection {
		t.Fatalf("late response changed state to %s", controller.State())
	}
	if got := controller.Characters(); got != beforeCharacters {
		t.Fatalf("late response replaced character slots: got %+v want %+v", got, beforeCharacters)
	}
	if got := controller.RunGate(); got.Address != "" || got.Port != 0 {
		t.Fatalf("late response restored failed RunGate: %+v", got)
	}
	if !reflect.DeepEqual(transport.calls, beforeCalls) {
		t.Fatalf("late response caused transport calls: got %#v want %#v", transport.calls, beforeCalls)
	}
}

func TestControllerIgnoresLateAccountAndGameResponses(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil {
		t.Fatal(err)
	}

	responses := []clientnet.Event{
		event(wire.SMChgPasswdSuccess, 0, ""),
		event(wire.SMChgPasswdFail, 1, ""),
		event(wire.SMNewIDSuccess, 0, ""),
		event(wire.SMNewIDFail, 1, ""),
		event(wire.SMStartFail, 1, ""),
	}
	for _, response := range responses {
		if err := controller.HandleEvent(response); err != nil {
			t.Fatalf("late response %d returned error: %v", response.Message.Ident, err)
		}
	}
	if controller.State() != StateConnected {
		t.Fatalf("state = %s, want connected", controller.State())
	}
	if controller.LastError() != nil {
		t.Fatalf("late response replaced LastError: %v", controller.LastError())
	}
	if len(transport.calls) != 0 {
		t.Fatalf("late response caused transport calls: %#v", transport.calls)
	}
}


func TestControllerDisconnectClearsSessionState(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	controller.account = "hero"
	controller.certification = 1234
	controller.server = "Main"
	controller.character = "Warrior"
	controller.servers = []ServerOption{{Name: "Main"}}
	controller.characters = [2]CharacterSlot{{Name: "Warrior", Valid: true}}
	controller.runGate = GateHandoff{Address: "127.0.0.1", Port: 7001}
	controller.pending = pendingRunLogin
	controller.state = StateEnteringGame

	transport.errors <- errors.New("connection reset")
	controller.Poll()

	if controller.State() != StateDisconnected { t.Fatalf("state = %s, want disconnected", controller.State()) }
	if controller.pending != pendingNone || controller.certification != 0 || controller.server != "" || controller.character != "" {
		t.Fatalf("stale session identifiers retained: pending=%d cert=%d server=%q character=%q", controller.pending, controller.certification, controller.server, controller.character)
	}
	if len(controller.servers) != 0 || controller.characters != [2]CharacterSlot{} {
		t.Fatalf("stale lists retained: servers=%+v characters=%+v", controller.servers, controller.characters)
	}
	if controller.runGate != (GateHandoff{}) { t.Fatalf("stale RunGate retained: %+v", controller.runGate) }
	if controller.LastError() == nil { t.Fatal("disconnect error was not retained") }
}

func TestControllerClosedEventStreamClearsSessionState(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	controller.certification = 99
	controller.character = "Warrior"
	controller.pending = pendingCharacterSelection
	controller.state = StateAwaitingRunGate
	close(transport.events)

	controller.Poll()

	if controller.State() != StateDisconnected { t.Fatalf("state = %s, want disconnected", controller.State()) }
	if controller.pending != pendingNone || controller.certification != 0 || controller.character != "" {
		t.Fatalf("closed stream retained session state: pending=%d cert=%d character=%q", controller.pending, controller.certification, controller.character)
	}
	if controller.LastError() == nil { t.Fatal("closed event stream should record transport closure") }
}

func TestControllerTracksSelfActorUpdates(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	controller.state = StateInGame
	controller.playerEntry = PlayerEntry{RecogID: 77, X: 10, Y: 20, Direction: 2, Sex: 1}

	feature := uint32(9) | uint32(4)<<8 | uint32(2)<<16 | uint32(7)<<24
	featureEvent := clientnet.Event{Message: wire.DefaultMessage{
		Recog: 77, Ident: wire.SMFeatureChanged,
		Param: uint16(feature), Tag: uint16(feature >> 16), Series: 0x1234,
	}}
	if err := controller.HandleEvent(featureEvent); err != nil { t.Fatal(err) }
	got := controller.PlayerEntry()
	if got.Feature != int32(feature) || got.Race != 9 || got.Weapon != 4 || got.Hair != 2 || got.Dress != 7 || got.Status != 0x1234 {
		t.Fatalf("feature update was not decoded: %+v", got)
	}

	moveEvent := clientnet.Event{Message: wire.DefaultMessage{
		Recog: 77, Ident: wire.SMTurn, Param: 31, Tag: 42, Series: 0x0506,
	}}
	if err := controller.HandleEvent(moveEvent); err != nil { t.Fatal(err) }
	got = controller.PlayerEntry()
	if got.X != 31 || got.Y != 42 || got.Direction != 6 || got.Light != 5 || got.ActionIdent != wire.SMTurn {
		t.Fatalf("turn update was not applied: %+v", got)
	}

	moveEvent.Message.Ident = wire.SMAlive
	if err := controller.HandleEvent(moveEvent); err != nil { t.Fatal(err) }
	if got = controller.PlayerEntry(); got.ActionIdent != 0 {
		t.Fatalf("SM_ALIVE should clear current action, got %d", got.ActionIdent)
	}

	moveEvent.Message.Ident = wire.SMMoveFail
	moveEvent.Message.Param, moveEvent.Message.Tag, moveEvent.Message.Series = 32, 43, 0x0207
	if err := controller.HandleEvent(moveEvent); err != nil { t.Fatal(err) }
	if got = controller.PlayerEntry(); got.ActionIdent != wire.SMTurn || got.X != 32 || got.Y != 43 || got.Direction != 7 || got.Light != 2 {
		t.Fatalf("SM_MOVEFAIL should resolve to source SM_TURN state: %+v", got)
	}
	for _, ident := range []uint16{wire.SMThrow, wire.SMSitdown, wire.SMRun, wire.SMHorseRun} {
		moveEvent.Message.Ident = ident
		if err := controller.HandleEvent(moveEvent); err != nil {
			t.Fatalf("actor action %d returned error: %v", ident, err)
		}
		if got = controller.PlayerEntry(); got.ActionIdent != ident {
			t.Fatalf("actor action %d was not retained: %+v", ident, got)
		}
	}

	moveEvent.Message.Ident = wire.SMRush
	if err := controller.HandleEvent(moveEvent); err != nil { t.Fatal(err) }
	if got = controller.PlayerEntry(); got.ActionIdent != wire.SMRush || got.RushRight {
		t.Fatalf("first SM_RUSH should select ActRushLeft: %+v", got)
	}
	if err := controller.HandleEvent(moveEvent); err != nil { t.Fatal(err) }
	if got = controller.PlayerEntry(); got.ActionIdent != wire.SMRush || !got.RushRight {
		t.Fatalf("second SM_RUSH should select ActRushRight: %+v", got)
	}

	before := got
	moveEvent.Message.Recog = 88
	moveEvent.Message.Param, moveEvent.Message.Tag, moveEvent.Message.Series = 99, 98, 0x0103
	if err := controller.HandleEvent(moveEvent); err != nil { t.Fatal(err) }
	if got = controller.PlayerEntry(); got != before {
		t.Fatalf("updates for another actor must not mutate the local player: got %+v, want %+v", got, before)
	}
}


func TestControllerMoveUsesDelphiWalkAndRunOffsets(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil {
		t.Fatal(err)
	}
	controller.state = StateInGame
	controller.playerEntry = PlayerEntry{X: 100, Y: 200}

	if err := controller.Move(1, false); err != nil {
		t.Fatal(err)
	}
	if err := controller.Move(4, true); err != nil {
		t.Fatal(err)
	}
	want := []movementCall{
		{ident: wire.CMWalk, x: 101, y: 199, direction: 1},
		{ident: wire.CMRun, x: 100, y: 202, direction: 4},
	}
	if !reflect.DeepEqual(transport.moves, want) {
		t.Fatalf("moves=%+v, want %+v", transport.moves, want)
	}
	if got := controller.PlayerEntry(); got.X != 100 || got.Y != 200 {
		t.Fatalf("movement changed authoritative player tile optimistically: %+v", got)
	}
}

func TestControllerMoveRequiresInGameState(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil {
		t.Fatal(err)
	}
	if err := controller.Move(0, false); err == nil {
		t.Fatal("expected movement state error")
	}
	if len(transport.moves) != 0 {
		t.Fatalf("unexpected movement messages: %+v", transport.moves)
	}
}


func TestControllerMoveWaitsForDelphiGoodFailControl(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	if err := controller.Login("hero", "secret"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMPassOKSelectServer, 1, "Main/1/")); err != nil { t.Fatal(err) }
	if err := controller.SelectServer("Main"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMSelectServerOK, 0, "127.0.0.1/7000/1234/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMQueryChr, 0, "Warrior/0/1/20/0/")); err != nil { t.Fatal(err) }
	if err := controller.SelectCharacter("Warrior"); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMStartPlay, 0, "127.0.0.1/7000/")); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMNewMap, 0, 321, 654, 0), Body: "M2"}); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMLogon, 77, 321, 654, 2), Body: string(make([]byte, 16))}); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Control: "=DIG"}); err != nil { t.Fatal(err) }
	if !controller.PlayerEntry().DigFragment {
		t.Fatal("=DIG control did not set the local player's dig-fragment flag")
	}

	if err := controller.HandleEvent(clientnet.Event{Control: "+LNG"}); err != nil { t.Fatal(err) }
	if !controller.PlayerEntry().ThrustingEnabled {
		t.Fatal("+LNG did not enable the learned thrusting skill")
	}
	// Delphi AttackTarget requires the selected adjacent target and a living
	// second-tile target along the same direction before choosing CM_LONGHIT.
	if err := controller.HandleEvent(actorEvent(wire.SMTurn, 101, 322, 654, 12)); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(actorEvent(wire.SMTurn, 102, 323, 654, 12)); err != nil { t.Fatal(err) }
	if err := controller.Attack(uint16(wire.CMHit)); err != nil { t.Fatal(err) }
	if len(transport.hits) != 1 || transport.hits[0].ident != uint16(wire.CMLongHit) {
		t.Fatalf("ordinary attack with active thrusting targets = %+v, want CM_LONGHIT", transport.hits)
	}
	if err := controller.HandleEvent(clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMLongHit, 77, 321, 654, 2), Body: string(make([]byte, 8))}); err != nil { t.Fatal(err) }
	if got := controller.PlayerEntry(); !got.HitEffectEnabled || got.HitEffectNumber != 2 || got.MagLight != 2 {
		t.Fatalf("local SM_LONGHIT effect state = %+v, want enabled effect 2 / MagLight 2", got)
	}
	if err := controller.HandleEvent(clientnet.Event{Control: "+GOOD/"}); err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(clientnet.Event{Control: "+ULNG"}); err != nil { t.Fatal(err) }
	if controller.PlayerEntry().ThrustingEnabled {
		t.Fatal("+ULNG did not disable the thrusting skill")
	}
	if err := controller.Attack(uint16(wire.CMHit)); err != nil { t.Fatal(err) }
	if len(transport.hits) != 2 || transport.hits[1].ident != uint16(wire.CMHit) {
		t.Fatalf("ordinary attack after +ULNG = %+v, want CM_HIT", transport.hits)
	}
	if err := controller.HandleEvent(clientnet.Event{Control: "+GOOD/"}); err != nil { t.Fatal(err) }

	if err := controller.Move(2, false); err != nil { t.Fatal(err) }
	if err := controller.Move(2, false); !errors.Is(err, ErrMovementPending) {
		t.Fatalf("second move error = %v, want ErrMovementPending", err)
	}
	if len(transport.moves) != 1 {
		t.Fatalf("queued moves before acknowledgement = %d, want 1", len(transport.moves))
	}

	// Actor movement updates the displayed tile but does not release Delphi's
	// ActionLock; only the separate +GOOD/+FAIL short frame does that.
	actorUpdate := clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMWalk, 77, 322, 654, 2)}
	if err := controller.HandleEvent(actorUpdate); err != nil { t.Fatal(err) }
	if err := controller.Move(2, false); !errors.Is(err, ErrMovementPending) {
		t.Fatalf("move after actor update = %v, want ErrMovementPending", err)
	}
	if got := controller.PlayerEntry(); got.X != 322 || got.Y != 654 {
		t.Fatalf("authoritative player position = (%d,%d), want (322,654)", got.X, got.Y)
	}
	if got := controller.PlayerEntry().ActionRevision; got < 2 {
		t.Fatalf("player action revision = %d after SM_WALK, want at least 2", got)
	}

	// +GOOD releases the action lock.
	if err := controller.HandleEvent(clientnet.Event{Control: "+GOOD/"}); err != nil { t.Fatal(err) }
	if err := controller.Move(2, false); err != nil { t.Fatalf("move after +GOOD: %v", err) }
	if len(transport.moves) != 2 {
		t.Fatalf("queued moves after +GOOD = %d, want 2", len(transport.moves))
	}

	// Delphi also calls ActionFailed directly for SM_MOVEFAIL.
	moveFail := clientnet.Event{Message: wire.MakeDefaultMsg(wire.SMMoveFail, 77, 322, 654, 2)}
	if err := controller.HandleEvent(moveFail); err != nil { t.Fatal(err) }
	if err := controller.Move(2, false); !errors.Is(err, ErrMovementFailLocked) {
		t.Fatalf("move after SM_MOVEFAIL = %v, want ErrMovementFailLocked", err)
	}
	controller.movementFailUntil = time.Now().Add(-time.Millisecond)
	if err := controller.Move(2, false); err != nil { t.Fatalf("move after SM_MOVEFAIL lock expiry: %v", err) }
	if len(transport.moves) != 3 {
		t.Fatalf("queued moves after SM_MOVEFAIL lock expiry = %d, want 3", len(transport.moves))
	}

	// =DIG is a separate Delphi short control frame and sets the player flag.
	if err := controller.HandleEvent(clientnet.Event{Control: "=DIG"}); err != nil { t.Fatal(err) }
	if !controller.PlayerEntry().DigFragment {
		t.Fatal("=DIG did not set the player's dig-fragment flag")
	}

	// +FAIL releases the in-flight lock, ends the local actor action, and
	// applies Delphi's one-second retry lock.
	beforeFailRevision := controller.PlayerEntry().ActionRevision
	if err := controller.HandleEvent(clientnet.Event{Control: "+FAIL/"}); err != nil { t.Fatal(err) }
	if got := controller.PlayerEntry(); got.ActionIdent != wire.SMTurn || got.ActionRevision != beforeFailRevision+1 {
		t.Fatalf("player action after +FAIL = ident %d revision %d, want SM_TURN revision %d", got.ActionIdent, got.ActionRevision, beforeFailRevision+1)
	}
	if err := controller.Move(2, false); !errors.Is(err, ErrMovementFailLocked) {
		t.Fatalf("move immediately after +FAIL = %v, want ErrMovementFailLocked", err)
	}
	controller.movementFailUntil = time.Now().Add(-time.Millisecond)
	if err := controller.Move(2, false); err != nil { t.Fatalf("move after failure lock expiry: %v", err) }
	if len(transport.moves) != 4 {
		t.Fatalf("queued moves after failure lock expiry = %d, want 4", len(transport.moves))
	}

	// Delphi's ServerAcceptNextAction has a ten-second missing-response watchdog.
	controller.movementPendingSince = time.Now().Add(-11 * time.Second)
	if err := controller.Move(2, false); !errors.Is(err, ErrMovementPending) {
		t.Fatalf("first move check after ten-second watchdog = %v, want one final blocked tick", err)
	}
	if err := controller.Move(2, false); err != nil {
		t.Fatalf("move on tick after watchdog release: %v", err)
	}
	if len(transport.moves) != 5 {
		t.Fatalf("queued moves after watchdog expiry = %d, want 5", len(transport.moves))
	}
}

func TestControllerMoveHonorsDelphiPlayerStateMovementLock(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil {
		t.Fatal(err)
	}
	controller.state = StateInGame
	controller.playerEntry = PlayerEntry{
		RecogID: 7,
		X: 100,
		Y: 200,
		Status: int32(DelphiStateMovementLocked),
	}
	if err := controller.Move(0, false); !errors.Is(err, ErrMovementStateLocked) {
		t.Fatalf("movement error = %v, want Delphi state lock", err)
	}
	if len(transport.moves) != 0 {
		t.Fatalf("movement was sent while Delphi state lock was set: %+v", transport.moves)
	}

	controller.playerEntry.Status = 0
	if err := controller.Move(0, false); err != nil {
		t.Fatalf("movement after state lock cleared = %v", err)
	}
	if len(transport.moves) != 1 {
		t.Fatalf("movement count after state lock cleared = %d, want 1", len(transport.moves))
	}
}

func TestControllerMoveHonorsAnimationIdleGateAndDizzyDelay(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	controller.state = StateInGame
	controller.playerEntry = PlayerEntry{RecogID: 7, X: 100, Y: 200}
	controller.SetMovementAnimationState(false, 0)
	if err := controller.Move(0, false); !errors.Is(err, ErrMovementAnimationBusy) {
		t.Fatalf("movement error while animation active = %v, want animation busy", err)
	}
	if len(transport.moves) != 0 { t.Fatalf("movement sent during active animation: %+v", transport.moves) }

	controller.SetMovementAnimationState(true, 40*time.Millisecond)
	if err := controller.Move(0, false); !errors.Is(err, ErrMovementDizzyLocked) {
		t.Fatalf("movement error during dizzy delay = %v, want dizzy lock", err)
	}
	if len(transport.moves) != 0 { t.Fatalf("movement sent during dizzy delay: %+v", transport.moves) }

	time.Sleep(50 * time.Millisecond)
	if err := controller.Move(0, false); err != nil {
		t.Fatalf("movement after animation and dizzy gates clear = %v", err)
	}
	if len(transport.moves) != 1 { t.Fatalf("movement count = %d, want 1", len(transport.moves)) }
}

func TestLoginNoticeRequiresExplicitAcknowledgement(t *testing.T) {
	transport := newFakeTransport()
	controller, err := NewController(transport)
	if err != nil { t.Fatal(err) }
	if err := controller.HandleEvent(event(wire.SMSendNotice, 0, "first\x1bsecond")); err != nil { t.Fatal(err) }
	got, pending := controller.LoginNotice()
	if !pending || got != "first\nsecond" { t.Fatalf("notice=(%q,%v)", got, pending) }
	if err := controller.AcknowledgeLoginNotice(); err != nil { t.Fatal(err) }
	if _, pending := controller.LoginNotice(); pending { t.Fatal("notice remained pending after acknowledgement") }
	if !reflect.DeepEqual(transport.calls, []string{"login-notice-ok"}) { t.Fatalf("calls=%#v", transport.calls) }
	if err := controller.AcknowledgeLoginNotice(); err == nil { t.Fatal("second acknowledgement should be rejected") }
}
