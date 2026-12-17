# Optional remote login-gate configuration

The client uses its local mock server by default. To connect the login and server-selection flow to a real Mir2 login gate, create this UTF-8 text file:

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

The parser rejects unknown or duplicate keys, malformed DNS labels, path separators in the server name, invalid ports, and out-of-range timeouts. If the file is missing, the local mock server remains active. If the file is invalid, the app reports the configuration error and continues with the mock server.

Do not put account passwords in this file. The server's RunGate address is negotiated through the login-gate protocol; it is not guessed or hard-coded here.

A valid configuration enables the TCP login/session backend, but it does not make local combat, skills, NPC dialogue, or item pickup server-authoritative. Those remain mock simulation until the matching live server event handlers are connected.
