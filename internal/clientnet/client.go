// Package clientnet implements the non-blocking TCP transport for the
// Delphi-compatible MIR2 client protocol.
package clientnet

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"strings"
	"sync"
	"time"

	wire "github.com/guozi9999/marfago/clientprotocol"
)

var (
	ErrClosed    = errors.New("clientnet: connection closed")
	ErrQueueFull = errors.New("clientnet: send queue full")
)

// Event is one decoded server message. RawBody preserves the encoded payload
// for message types composed of multiple independently encoded buffers.
type Event struct {
	Message wire.DefaultMessage
	Body    string
	RawBody string
	// Control preserves Delphi's short +GOOD/+FAIL and =DIG frames.
	Control string
}

// Client owns the socket reader/writer goroutines. Game Update must only enqueue
// messages and drain Events; it must never perform synchronous socket I/O.
type Client struct {
	conn   net.Conn
	sendQ  chan []byte
	events chan Event
	errors chan error
	done   chan struct{}

	seqMu sync.Mutex
	seq   byte
	once  sync.Once
}

// Dial opens a TCP connection and starts the independent read/write loops.
func Dial(ctx context.Context, address string) (*Client, error) {
	d := net.Dialer{Timeout: 5 * time.Second, KeepAlive: 30 * time.Second}
	conn, err := d.DialContext(ctx, "tcp", address)
	if err != nil {
		return nil, fmt.Errorf("clientnet: dial %s: %w", address, err)
	}
	c := New(conn)
	go func() {
		select {
		case <-ctx.Done():
			c.Close()
		case <-c.done:
		}
	}()
	return c, nil
}

// New wraps an already-connected socket. It is also useful for deterministic
// transport tests using net.Pipe.
func New(conn net.Conn) *Client {
	c := &Client{
		conn:   conn,
		sendQ:  make(chan []byte, 256),
		events: make(chan Event, 128),
		errors: make(chan error, 1),
		done:   make(chan struct{}),
		seq:    1,
	}
	go c.writeLoop()
	go c.readLoop()
	return c
}

// SendEncoded queues a DefaultMessage and an already 6Bit-encoded body.
// It returns immediately and never writes to the socket on the caller's thread.
func (c *Client) SendEncoded(msg wire.DefaultMessage, encodedBody string) error {
	if c.isClosed() {
		return ErrClosed
	}
	payload := wire.EncodeMessage(msg) + encodedBody
	c.seqMu.Lock()
	defer c.seqMu.Unlock()
	next := c.seq
	frame := wire.FormatClientFrame(payload, &next)
	select {
	case c.sendQ <- []byte(frame):
		c.seq = next
		return nil
	case <-c.done:
		return ErrClosed
	default:
		return ErrQueueFull
	}
}

// SendRawEncoded queues a raw 6Bit-encoded Delphi payload such as the
// **runlogin handoff. It still uses the normal #sequence...! socket frame.
func (c *Client) SendRawEncoded(encodedPayload string) error {
	if c.isClosed() {
		return ErrClosed
	}
	c.seqMu.Lock()
	defer c.seqMu.Unlock()
	next := c.seq
	frame := wire.FormatClientFrame(encodedPayload, &next)
	select {
	case c.sendQ <- []byte(frame):
		c.seq = next
		return nil
	case <-c.done:
		return ErrClosed
	default:
		return ErrQueueFull
	}
}

// SendSelectServer sends CM_SELECTSERVER with the selected server name.
func (c *Client) SendSelectServer(serverName string) error {
	msg := wire.MakeDefaultMsg(wire.CMSelectServer, 0, 0, 0, 0)
	return c.SendEncoded(msg, wire.EncodeString(serverName))
}

// AccountRegistration contains the Delphi TUserEntry and TUserEntryAdd fields.
// Empty optional fields are encoded as zero-length Delphi short strings.
type AccountRegistration struct {
	Account     string
	Password    string
	ConfirmPassword string // client-side only; Delphi does not transmit this field
	UserName    string
	SSNo        string
	Phone       string
	Quiz        string
	Answer      string
	Email       string
	Quiz2       string
	Answer2     string
	BirthDay    string
	MobilePhone string
}

// SendCreateAccount sends CM_ADDNEWUSER exactly as Delphi ClMain.pas:
// EncodeMessage + EncodeBuffer(TUserEntry) + EncodeBuffer(TUserEntryAdd).
// The two records MUST remain separately 6Bit-encoded segments.
func (c *Client) SendCreateAccount(reg AccountRegistration) error {
	var ue wire.UserEntry
	ue.SetAccount(strings.ToLower(strings.TrimSpace(reg.Account)))
	ue.SetPassword(reg.Password)
	ue.SetUserName(reg.UserName)
	ue.SetSSNo(reg.SSNo)
	ue.SetPhone(reg.Phone)
	ue.SetQuiz(reg.Quiz)
	ue.SetAnswer(reg.Answer)
	ue.SetEMail(reg.Email)

	var ua wire.UserEntryAdd
	ua.SetQuiz2(reg.Quiz2)
	ua.SetAnswer2(reg.Answer2)
	ua.SetBirthDay(reg.BirthDay)
	ua.SetMobilePhone(reg.MobilePhone)

	msg := wire.MakeDefaultMsg(wire.CMAddNewUser, 0, 0, 0, 0)
	body := wire.EncodeBuffer(ue.Bytes()) + wire.EncodeBuffer(ua.Bytes())
	return c.SendEncoded(msg, body)
}

// SendChangePassword sends CM_CHANGEPASSWORD with Delphi's tab-delimited body.
func (c *Client) SendChangePassword(account, currentPassword, newPassword string) error {
	msg := wire.MakeDefaultMsg(wire.CMChangePassword, 0, 0, 0, 0)
	body := wire.EncodeString(strings.ToLower(account) + "\t" + currentPassword + "\t" + newPassword)
	return c.SendEncoded(msg, body)
}

// SendRunLogin sends the raw **loginID/character/cert/version/code payload
// used by Delphi when reconnecting to the game gate after character selection.
func (c *Client) SendRunLogin(account, character string, certification int32, clientVersion, runLoginCode int) error {
	raw := fmt.Sprintf("**%s/%s/%d/%d/%d", strings.ToLower(account), character, certification, clientVersion, runLoginCode)
	return c.SendRawEncoded(wire.EncodeString(raw))
}

// SendLogin sends the Delphi CM_IDPASSWORD message:
// EncodeMessage(CM_IDPASSWORD) + EncodeString(account + "/" + password).
func (c *Client) SendLogin(account, password string) error {
	msg := wire.MakeDefaultMsg(wire.CMIDPassword, 0, 0, 0, 0)
	return c.SendEncoded(msg, wire.EncodeString(strings.ToLower(account)+"/"+password))
}

// SendQueryCharacters sends CM_QUERYCHR with account/certification.
func (c *Client) SendQueryCharacters(account string, certification int32) error {
	msg := wire.MakeDefaultMsg(wire.CMQueryChr, 0, 0, 0, 0)
	body := wire.EncodeString(fmt.Sprintf("%s/%d", account, certification))
	return c.SendEncoded(msg, body)
}

// SendSelectCharacter sends CM_SELCHR with account/character.
func (c *Client) SendSelectCharacter(account, character string) error {
	msg := wire.MakeDefaultMsg(wire.CMSelChr, 0, 0, 0, 0)
	return c.SendEncoded(msg, wire.EncodeString(account+"/"+character))
}

// SendLoginNoticeOK acknowledges the modal notice shown by SM_SENDNOTICE.
// Delphi ClMain.pas sends CM_LOGINNOTICEOK with CLIENTTYPE=RMCLIENT (99).
func (c *Client) SendLoginNoticeOK() error {
	msg := wire.MakeDefaultMsg(wire.CMLoginNoticeOK, 0, 0, 0, 99)
	return c.SendEncoded(msg, "")
}

// SendDeleteCharacter sends CM_DELCHR with the character name.
func (c *Client) SendDeleteCharacter(character string) error {
	msg := wire.MakeDefaultMsg(wire.CMDelChr, 0, 0, 0, 0)
	return c.SendEncoded(msg, wire.EncodeString(character))
}

// SendCreateCharacter sends CM_NEWCHR using the original five slash-separated
// fields. Hair/job/sex are strings because Delphi transmits their string form.
func (c *Client) SendCreateCharacter(account, name, hair, job, sex string) error {
	msg := wire.MakeDefaultMsg(wire.CMNewChr, 0, 0, 0, 0)
	body := wire.EncodeString(account + "/" + name + "/" + hair + "/" + job + "/" + sex)
	return c.SendEncoded(msg, body)
}

// Events yields decoded server messages until the connection closes.
func (c *Client) Events() <-chan Event { return c.events }

// Errors yields the first asynchronous socket error, if any.
func (c *Client) Errors() <-chan error { return c.errors }

// Done closes when either socket loop terminates or Close is called.
func (c *Client) Done() <-chan struct{} { return c.done }

// Close terminates both socket loops.
func (c *Client) Close() {
	if c == nil {
		return
	}
	c.once.Do(func() {
		close(c.done)
		_ = c.conn.Close()
	})
}

func (c *Client) isClosed() bool {
	select {
	case <-c.done:
		return true
	default:
		return false
	}
}

func (c *Client) reportError(err error) {
	if err == nil || c.isClosed() {
		return
	}
	select {
	case c.errors <- err:
	default:
	}
	c.Close()
}

func (c *Client) queueKeepaliveAck() {
	select {
	case c.sendQ <- []byte{'*'}:
	case <-c.done:
	}
}

func (c *Client) writeLoop() {
	buf := make([]byte, 0, 4096)
	for {
		select {
		case <-c.done:
			return
		case frame := <-c.sendQ:
			if len(frame) == 0 {
				continue
			}
			buf = append(buf[:0], frame...)
			for len(buf) > 0 {
				n, err := c.conn.Write(buf)
				if err != nil {
					c.reportError(fmt.Errorf("clientnet: write: %w", err))
					return
				}
				if n == 0 {
					c.reportError(io.ErrUnexpectedEOF)
					return
				}
				buf = buf[n:]
			}
		}
	}
}

func (c *Client) readLoop() {
	defer close(c.events)
	var scanner wire.FrameScanner
	buf := make([]byte, 4096)
	for {
		n, err := c.conn.Read(buf)
		if err != nil {
			if !c.isClosed() {
				c.reportError(fmt.Errorf("clientnet: read: %w", err))
			}
			return
		}
		if n == 0 {
			continue
		}
		payloads, overflow := scanner.Feed(buf[:n], false, c.queueKeepaliveAck)
		if overflow {
			c.reportError(errors.New("clientnet: receive frame buffer overflow"))
			return
		}
		for _, payload := range payloads {
			if strings.HasPrefix(payload, "+") || strings.HasPrefix(payload, "=") {
				select {
				case c.events <- Event{Control: payload}:
				case <-c.done:
					return
				}
				continue
			}
			if len(payload) < wire.DefBlockSize {
				c.reportError(fmt.Errorf("clientnet: short server message: %d bytes", len(payload)))
				return
			}
			msg := wire.DecodeMessage(payload[:wire.DefBlockSize])
			rawBody := payload[wire.DefBlockSize:]
			body := wire.DecodeString(rawBody)
			select {
			case c.events <- Event{Message: msg, Body: body, RawBody: rawBody}:
			case <-c.done:
				return
			}
		}
	}
}
