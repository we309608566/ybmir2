// Package clientflow parses login and character-selection responses from
// the Delphi-compatible MIR2 protocol. It contains no socket or UI work.
package clientflow

import (
	"fmt"
	"strconv"
	"strings"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

// ServerOption is one entry from SM_PASSOK_SELECTSERVER.
type ServerOption struct {
	Name   string
	Status int
}

// GateHandoff is the address and credential tuple returned when a server
// selection succeeds. Certification is the third body field in Delphi's
// ClientGetPasswdSuccess handler.
type GateHandoff struct {
	Address       string
	Port          int
	Certification int
}

// ParseSelectServerHandoff parses SM_SELECTSERVER_OK as address/port/certification.
func ParseSelectServerHandoff(msg wire.DefaultMessage, body string) (GateHandoff, error) {
	if msg.Ident != wire.SMSelectServerOK {
		return GateHandoff{}, fmt.Errorf("clientflow: message %d is not SM_SELECTSERVER_OK", msg.Ident)
	}
	fields := splitProtocolFields(body)
	if len(fields) < 3 || fields[0] == "" {
		return GateHandoff{}, fmt.Errorf("clientflow: incomplete select-server handoff")
	}
	port, err := strconv.Atoi(fields[1])
	if err != nil || port < 1 || port > 65535 {
		return GateHandoff{}, fmt.Errorf("clientflow: invalid select-server port %q", fields[1])
	}
	certification, err := strconv.Atoi(fields[2])
	if err != nil {
		return GateHandoff{}, fmt.Errorf("clientflow: invalid certification %q: %w", fields[2], err)
	}
	return GateHandoff{Address: fields[0], Port: port, Certification: certification}, nil
}

// ParseRunGateHandoff parses SM_STARTPLAY as run-gate address/port.
func ParseRunGateHandoff(msg wire.DefaultMessage, body string) (GateHandoff, error) {
	if msg.Ident != wire.SMStartPlay {
		return GateHandoff{}, fmt.Errorf("clientflow: message %d is not SM_STARTPLAY", msg.Ident)
	}
	fields := splitProtocolFields(body)
	if len(fields) < 2 || fields[0] == "" {
		return GateHandoff{}, fmt.Errorf("clientflow: incomplete run-gate handoff")
	}
	port, err := strconv.Atoi(fields[1])
	if err != nil || port < 1 || port > 65535 {
		return GateHandoff{}, fmt.Errorf("clientflow: invalid run-gate port %q", fields[1])
	}
	return GateHandoff{Address: fields[0], Port: port}, nil
}

// CharacterSlot is one of the two character records returned by SM_QUERYCHR.
type CharacterSlot struct {
	Name     string
	Job      int
	Hair     int
	Level    int
	Sex      int
	Valid    bool
	Selected bool
}

// ParseServerList decodes the slash-delimited server-name/status pairs.
// Delphi's client consumes at most six entries, using msg.Series as the count.
func ParseServerList(msg wire.DefaultMessage, body string) ([]ServerOption, error) {
	if msg.Ident != wire.SMPassOKSelectServer {
		return nil, fmt.Errorf("clientflow: message %d is not SM_PASSOK_SELECTSERVER", msg.Ident)
	}
	count := int(msg.Series)
	if count > 6 {
		count = 6
	}
	if count == 0 {
		return []ServerOption{}, nil
	}

	fields := splitProtocolFields(body)
	if len(fields) < count*2 {
		return nil, fmt.Errorf("clientflow: server list has %d fields, need %d", len(fields), count*2)
	}
	servers := make([]ServerOption, 0, count)
	for i := 0; i < count; i++ {
		name := fields[i*2]
		statusText := fields[i*2+1]
		if name == "" {
			return nil, fmt.Errorf("clientflow: server %d has an empty name", i)
		}
		status, err := strconv.Atoi(statusText)
		if err != nil {
			return nil, fmt.Errorf("clientflow: server %d has invalid status %q: %w", i, statusText, err)
		}
		servers = append(servers, ServerOption{Name: name, Status: status})
	}
	return servers, nil
}

// ParseCharacterList decodes the two fixed character slots in SM_QUERYCHR.
// Each slot is name/job/hair/level/sex; a leading '*' marks the selected slot.
func ParseCharacterList(msg wire.DefaultMessage, body string) ([2]CharacterSlot, error) {
	var slots [2]CharacterSlot
	if msg.Ident != wire.SMQueryChr {
		return slots, fmt.Errorf("clientflow: message %d is not SM_QUERYCHR", msg.Ident)
	}

	fields := splitProtocolFields(body)
	if len(fields) > 10 {
		for _, extra := range fields[10:] {
			if extra != "" {
				return slots, fmt.Errorf("clientflow: unexpected character-list field %q", extra)
			}
		}
		fields = fields[:10]
	}
	for len(fields) < 10 {
		fields = append(fields, "")
	}

	for i := range slots {
		offset := i * 5
		name := fields[offset]
		jobText, hairText := fields[offset+1], fields[offset+2]
		levelText, sexText := fields[offset+3], fields[offset+4]
		if name == "" {
			if jobText != "" || hairText != "" || levelText != "" || sexText != "" {
				return slots, fmt.Errorf("clientflow: character slot %d has fields but no name", i)
			}
			continue
		}

		selected := strings.HasPrefix(name, "*")
		if selected {
			name = strings.TrimPrefix(name, "*")
		}
		if name == "" {
			return slots, fmt.Errorf("clientflow: character slot %d has an empty marked name", i)
		}
		job, err := parseCharacterNumber(i, "job", jobText)
		if err != nil {
			return slots, err
		}
		hair, err := parseCharacterNumber(i, "hair", hairText)
		if err != nil {
			return slots, err
		}
		level, err := parseCharacterNumber(i, "level", levelText)
		if err != nil {
			return slots, err
		}
		sex, err := parseCharacterNumber(i, "sex", sexText)
		if err != nil {
			return slots, err
		}
		slots[i] = CharacterSlot{
			Name: name, Job: job, Hair: hair, Level: level, Sex: sex,
			Valid: true, Selected: selected,
		}
	}
	return slots, nil
}

func parseCharacterNumber(slot int, field, value string) (int, error) {
	n, err := strconv.Atoi(value)
	if err != nil {
		return 0, fmt.Errorf("clientflow: character slot %d has invalid %s %q: %w", slot, field, value, err)
	}
	return n, nil
}

// splitProtocolFields preserves interior empty values and removes only the
// optional final empty field produced by a trailing slash delimiter.
func splitProtocolFields(body string) []string {
	fields := strings.Split(body, "/")
	if len(fields) > 0 && fields[len(fields)-1] == "" {
		fields = fields[:len(fields)-1]
	}
	return fields
}
