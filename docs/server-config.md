# Optional remote login-gate configuration

The client currently uses its local mock server. The TCP session backend and this validated configuration format are prepared, but the Activity does not activate remote sessions yet: login operations still run synchronously on the UI thread, so remote activation is intentionally held until they are moved to a worker thread. This file documents the configuration contract for that integration; creating it in the current build does not switch the app to a real server.

`/storage/emulated/0/mir2/server.cfg`

Example format (replace the example host, port, and name with the values supplied by your server operator):

```ini
host=login.example.com
port=7000
server_name=YourServer
connect_timeout_ms=5000
response_timeout_ms=10000
```

Required keys:

- `host`: login-gate DNS name or IPv4 address.
- `port`: login-gate TCP port (1–65535).
- `server_name`: exact server name expected by the login gate.

Optional timeout keys default to 5000 ms for connection and 10000 ms for responses. Each timeout must be between 1000 and 60000 ms.

The parser rejects unknown or duplicate keys, malformed DNS labels, path separators in the server name, invalid ports, and out-of-range timeouts. If the file is missing or invalid, the local mock remains the active session. The current Activity stays on the local mock even when this file is valid.

Do not put account passwords in this file. The server's RunGate address is negotiated through the login-gate protocol; it is not guessed or hard-coded here.

When asynchronous UI dispatch is added, a valid configuration can be passed to the TCP login/session backend. Even then, local combat, skills, NPC dialogue, and item pickup will remain mock simulation until the matching live server event handlers are connected.
