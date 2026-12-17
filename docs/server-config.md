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

A valid file only configures the client endpoint. The actual login, character, and world handshake still requires a compatible running server.

The TCP event pump currently applies these source-confirmed server messages:

- `SM_MAPDESCRIPTION`: updates the map-music track.
- `SM_ITEM_SHOW` / `SM_ITEM_HIDE`: creates, updates, and removes ground drops by server object ID and original `DnItems.wzl` Looks index.
- Delphi `TCharDesc` actor messages: update non-human monster movement, facing, appearance, hit/death actions, HP, names, hide/despawn and clear-object state.
- Race-0 remote humans: render from original `Hum.wzl`, `Hair.wzl`, and `Weapon.wzl` frame bands and apply supported movement, turn, attack, struck, sit, and death actions.
- Race-50 `TNpcActor` messages: render from `Npc.wzl` and apply movement, appearance, name, hide and cleanup updates.
- `SM_ABILITY` / `SM_HEALTHSPELLCHANGED`, `SM_STRUCK`, `SM_DEATH`, `SM_NOWDEATH`, and `SM_ALIVE`: update local-player attributes, HP, revive, and death state.
- `SM_SPELL`: starts the confirmed spell-cast animation for the local player or a remote human actor.
- `SM_SENDMYMAGIC`: decodes the server's learned-magic list; the skill picker submits the selected magic ID and target tile using the Delphi `CM_SPELL` header layout.
- `SM_MAGICFIRE`: decodes both Delphi and packed RunGate field layouts, resolves the caster/target, and renders the source-mapped Magic/Magic2/WMon21/WMon22 flight, ground, explosion, lightning, and monster-magic frames through the world object's Y-sorted render pass. Effect timing and caster-failure cleanup are bounded.
- `SM_MERCHANTSAY` and merchant-dialog-close: parse NPC name, line breaks, centered text and tagged links; selectable links are sent back with `CM_MERCHANTDLGSELECT`.
- `SM_CLEAROBJECTS`: clears remote actors without clearing the local player or ground drops.

Unknown messages remain opaque events; their meanings are not guessed. Merchant link selection and spell requests are implemented, but full buy/sell/repair transactions, authoritative inventory/loot synchronization, some authoritative combat/skill effect variants, remaining uncommon MagicFire families and additional map-object messages still require protocol implementation. The local mock continues to provide deterministic account, character, movement, combat, skills, inventory, and NPC-dialogue flows when no valid `server.cfg` is present.
