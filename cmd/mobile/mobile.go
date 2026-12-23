// Package mobile exposes the Ebitengine game and the embedded MarfaGo
// server to the Android Kotlin host.
package mobile

import (
	"context"
	"sync"
	"time"

	"github.com/hajimehoshi/ebiten/v2/mobile"
	"github.com/we309608566/ybmir2/internal/client"
	"github.com/we309608566/ybmir2/internal/clientnet"
	"github.com/we309608566/ybmir2/internal/marfago"
)

var (
	startOnce sync.Once
	serverMu  sync.Mutex
	localServer *marfago.LocalServer
	localClient *clientnet.Client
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

// StartGame registers the platform-independent Ebitengine client game. The Android
// host must attach the generated EbitenView to display it. The current Game remains
// an explicit bootstrap screen until verified resources and protocol scenes are ported.
func StartGame() {
	startOnce.Do(func() {
		mobile.SetGame(client.NewGame())
	})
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
// server's actual loopback listener. It sends no guessed handshake packet.
func ConnectLocalClient() string {
	serverMu.Lock()
	s := localServer
	existing := localClient
	serverMu.Unlock()
	if s == nil {
		return "embedded server is not started"
	}
	if existing != nil {
		return ""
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
	serverMu.Unlock()
	if c != nil {
		c.Close()
	}
	return ""
}

// StopLocalClient closes the in-process client's TCP transport.
func StopLocalClient() {
	serverMu.Lock()
	c := localClient
	localClient = nil
	serverMu.Unlock()
	if c != nil {
		c.Close()
	}
}
