package clientflow

import (
	"reflect"
	"testing"

	wire "github.com/we309608566/ybmir2/third_party/marfago/clientprotocol"
)

func TestParseServerList(t *testing.T) {
	msg := wire.MakeDefaultMsg(wire.SMPassOKSelectServer, 0, 0, 0, 2)
	got, err := ParseServerList(msg, "Main/1/Classic/0/")
	if err != nil {
		t.Fatal(err)
	}
	want := []ServerOption{{Name: "Main", Status: 1}, {Name: "Classic", Status: 0}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("ParseServerList() = %#v, want %#v", got, want)
	}
}

func TestParseServerListCapsAtDelphiLimit(t *testing.T) {
	msg := wire.MakeDefaultMsg(wire.SMPassOKSelectServer, 0, 0, 0, 7)
	got, err := ParseServerList(msg, "A/1/B/2/C/3/D/4/E/5/F/6/G/7/")
	if err != nil {
		t.Fatal(err)
	}
	if len(got) != 6 || got[5].Name != "F" {
		t.Fatalf("unexpected capped server list: %#v", got)
	}
}

func TestParseCharacterList(t *testing.T) {
	msg := wire.MakeDefaultMsg(wire.SMQueryChr, 0, 0, 0, 0)
	got, err := ParseCharacterList(msg, "*Warrior/0/3/35/0/Mage/1/2/28/1/")
	if err != nil {
		t.Fatal(err)
	}
	want := [2]CharacterSlot{
		{Name: "Warrior", Job: 0, Hair: 3, Level: 35, Sex: 0, Valid: true, Selected: true},
		{Name: "Mage", Job: 1, Hair: 2, Level: 28, Sex: 1, Valid: true},
	}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("ParseCharacterList() = %#v, want %#v", got, want)
	}
}

func TestParseCharacterListAllowsEmptySecondSlot(t *testing.T) {
	msg := wire.MakeDefaultMsg(wire.SMQueryChr, 0, 0, 0, 0)
	got, err := ParseCharacterList(msg, "Hero/0/1/10/0/")
	if err != nil {
		t.Fatal(err)
	}
	if !got[0].Valid || got[1].Valid {
		t.Fatalf("unexpected slots: %#v", got)
	}
}

func TestParseCharacterListRejectsPartialRecord(t *testing.T) {
	msg := wire.MakeDefaultMsg(wire.SMQueryChr, 0, 0, 0, 0)
	if _, err := ParseCharacterList(msg, "Hero/0//10/0/"); err == nil {
		t.Fatal("expected malformed character record to fail")
	}
}

func TestParsersRejectWrongMessageID(t *testing.T) {
	if _, err := ParseServerList(wire.MakeDefaultMsg(wire.SMQueryChr, 0, 0, 0, 0), ""); err == nil {
		t.Fatal("server parser accepted wrong message ID")
	}
	if _, err := ParseCharacterList(wire.MakeDefaultMsg(wire.SMPassOKSelectServer, 0, 0, 0, 0), ""); err == nil {
		t.Fatal("character parser accepted wrong message ID")
	}
}
