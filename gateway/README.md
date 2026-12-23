# Phase 1 test gateway

Run from this directory:

    go mod download
    go run .

Listens on TCP port 5000. Test credentials are `test` / `1234`.

The gateway contract is a little-endian uint16 packet length, then one byte packet ID, then payload. Login payload is exactly 16 GBK bytes for account followed by 16 GBK bytes for password. This is a test harness contract and is not yet certified as the production Delphi protocol.
