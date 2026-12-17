# Optional remote login-gate configuration

The Activity reads this optional file during startup after storage access is granted:

`/storage/emulated/0/mir2/server.cfg`

If the file is absent or invalid, the deterministic local mock session remains active. If valid, the client installs the TCP login/session backend. Blocking login, account, character, world-entry, and walk/run movement requests are serialized on a background worker; the RunGate event receiver uses a separate bounded worker.

Example format (replace the host, port, and name with values supplied by your server operator):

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

The parser rejects unknown or duplicate keys, malformed DNS labels, path separators in the server name, invalid ports, and out-of-range timeouts. If the file is missing or invalid, the app keeps the local mock session and displays a configuration notice.

Do not put account passwords in this file. The server's SelGate and RunGate addresses are negotiated through the login-gate protocol; they are not guessed or hard-coded here.

A valid file only configures the client endpoint. The actual login, character, and world handshake still requires a compatible running server. Live world entity, combat, skill, loot, and NPC packet decoding is not complete; these systems remain local mock simulation. The TCP event pump currently handles confirmed map-description/music and ground-item show/hide messages. It preserves unknown messages as opaque events. Live actor/NPC updates, combat, skills, loot, and NPC dialogue still require further packet decoding.
