# Delphi Movement Input Source Audit

Authority: `lzxsz/MIR2`, commit `98711dad31567d9a7e272956f6c5a2487000848b`.

Inspected client units:
- `GameOfMir/MirClient/ClMain.pas`
- `GameOfMir/MirClient/ClFunc.pas`
- `GameOfMir/MirClient/Actor.pas`
- `GameOfMir/MirClient/PlayScn.pas`
- `GameOfMir/MirClient/Grobal2.pas`

## Direction and tile displacement

`ClFunc.pas` defines the eight directions in this order:

| Direction | Delta per tile |
|---:|---:|
| 0 / DR_UP | (0, -1) |
| 1 / DR_UPRIGHT | (+1, -1) |
| 2 / DR_RIGHT | (+1, 0) |
| 3 / DR_DOWNRIGHT | (+1, +1) |
| 4 / DR_DOWN | (0, +1) |
| 5 / DR_DOWNLEFT | (-1, +1) |
| 6 / DR_LEFT | (-1, 0) |
| 7 / DR_UPLEFT | (-1, -1) |

The same direction delta is multiplied by 1 for `GetNextPosXY` (walk), 2 for `GetNextRunXY` (run), and 3 for `GetNextHorseRunXY` (horse run). This matches the current `internal/clientnet.NextPosition` table and its 1/2/3 step contract.

## Client action selection

`ClMain.pas:TfrmMain.ProcessActionMessages` is target-driven:
- It only processes a movement target while `CanNextAction` and `ServerAcceptNextAction` are true.
- It calculates direction with `GetNextDirection(currentX,currentY,targetX,targetY)`.
- Walk selects one-tile displacement, checks `IsUnLockAction(CM_WALK, dir)`, actor `CanWalk`, and `PlayScene.CanWalk`.
- Run requires run readiness, actor `CanRun`, distance at least two tiles, and `IsUnLockAction(CM_RUN, dir)`; it selects two-tile displacement and checks `PlayScene.CanRun`. If the run check fails, the original client falls back to walk.
- If movement cannot proceed but the desired direction differs from the actor direction, it queues `CM_TURN` at the current tile.

The mobile joystick must not emit one command per render frame. It should respect action readiness / server acceptance and avoid flooding the actor's action queue.

## Message queue semantics

`Actor.pas:TActor.UpdateMsg` removes queued client action messages in the range 3000..3099 for the local actor before appending the replacement action. `ProcMsg` consumes the queue head only while the current action is idle. `GetMessage` copies and removes the head item.

For local movement, `ReadyAction` validates `CM_WALK` using `PlayScene.CanWalk(x,y)` and `CM_RUN` using `PlayScene.CanRun(currentX,currentY,x,y)`. The current actor tile is then advanced through the action-processing path; it must not be changed optimistically by joystick input.

## Collision and walk/run checks

`PlayScn.pas:TPlayScene.CanWalk` requires `Map.CanMove(destination)` and rejects a tile occupied by a visible, holding, non-dead actor (`CrashMan`).

`TPlayScene.CanRun(startX,startY,endX,endY)` computes the adjacent tile in the movement direction and requires both that tile and the final tile to pass map movement and `CanWalkEx` checks. `CanWalkEx` also rejects blocking actors, with the original race-specific pass-through settings.

`Actor.pas:TActor.CanWalk` enforces the post-spell movement delay. `CanRun` rejects running when HP is below `RUN_MINHEALTH = 10`.

## Wire message layout

`ClMain.pas:SendActMsg` constructs `MakeDefaultMsg(ident, MakeLong(x,y), 0, dir, 0)`. Thus X is the low 16-bit word, Y is the high 16-bit word, and direction is carried in the message Tag field. The clientnet `SendMove` encoder follows this layout.

The Delphi constants in `Grobal2.pas` include `CM_TURN=3010`, `CM_WALK=3011`, and `CM_RUN=3013`.


## Server action lock control frames

`ClMain.pas:SendActMsg` sets `ActionLock := TRUE` and records `ActionLockTime` after sending a turn/walk/run command. `ServerAcceptNextAction` returns false while that lock is set; it has a 10-second watchdog fallback.

`ClMain.pas:DecodeMessagePacket` handles short text frames beginning with `+` before standard `TDefaultMessage` decoding:
- `+GOOD` clears `ActionLock` and increments the receive counter.
- `+FAIL` calls `ActionFailed`, clears `ActionLock`, and increments the receive counter.
- `SM_MOVEFAIL` also calls `ActionFailed` before the actor is converted to an `SM_TURN` update.
- `ActionFailed` clears the current target and starts `ActionFailLock`; `IsUnLockAction` releases that lock after 1000ms.
- The short `=DIG` frame sets `g_MySelf.m_boDigFragment := TRUE`.

These are not `SM_WALK`/`SM_RUN` animation messages. The actor action message updates the authoritative tile/action state; the separate `+GOOD`/`+FAIL` control frame releases `ServerAcceptNextAction`. A separate short `=DIG` frame sets `g_MySelf.m_boDigFragment := TRUE`; it is not an action acknowledgement.

The Go transport now preserves `+` and `=` short control frames as `clientnet.Event.Control` rather than treating them as truncated standard messages. `clientflow.Controller` uses `+GOOD` to release its in-flight movement gate; `+FAIL` and `SM_MOVEFAIL` release it while applying the source-defined one-second retry lock. The `=DIG` flag is also retained on the local player entry.

The separate Delphi `CanNextAction` condition still matters: it requires the local actor to be idle and not in the dizzy state. The current Go movement gate covers server acceptance and failure cooldown; it does not yet claim full parity with actor-idle/stun readiness or map collision checks.


## Local actor-idle gate still required

ClMain.pas:CanNextAction requires all three conditions: g_MySelf.IsIdle, the actor status bit $04000000 clear, and GetTickCount - g_dwDizzyDelayStart > g_dwDizzyDelayTime.

Actor.pas:TActor.IsIdle is true only when m_nCurrentAction = 0 and m_MsgList.Count = 0. ActionFinished is weaker: it is true when the current action is zero or the current frame has reached the end frame. For the local player, TActor.Run only calls ActionEnded and resets m_nCurrentAction after the action frame ends and ServerAcceptNextAction has also become true. This means the client must wait for both the +GOOD/+FAIL response and local actor animation/message-queue completion before issuing the next action.

ActionFailed calls g_MySelf.MoveFail, which resets m_nCurrentAction to zero, restores the old tile/direction, and clears queued actor messages; the separate ActionFailLock then blocks actions until the strict >1000ms check in IsUnLockAction.

The current Go Controller now models server action acceptance, the 10-second watchdog, and the one-second fail lock. It does not yet model the Delphi actor message queue, the $04000000 status gate, or dizzy-delay timestamps. Do not connect continuous joystick dispatch until those local readiness conditions are represented from verified actor/action data. The renderer's frame index alone is not proof of Delphi IsIdle.

## Remaining integration work

The Go client already has:
- `clientnet.Client.SendMove`
- `clientnet.NextPosition`
- `clientflow.Controller.Move(direction,running)`
- server-authoritative player position updates from `SM_WALK` / `SM_RUN`

The current Ebitengine `Game.Update` path does not yet dispatch in-game touch movement. Before adding a visible joystick, its hit area, size, and anchor must be grounded in the chosen mobile UI reference/assets; do not invent original Delphi control coordinates (the desktop Delphi client uses target/mouse/keyboard input rather than a native mobile joystick). The eventual touch adapter should send direction changes at an action-safe cadence and preserve server-authoritative coordinates.

## Server-side GOOD/FAIL emission evidence

At the same pinned Delphi commit, `GameOfMir/Common/Grobal2.pas` defines `sSTATUS_GOOD = '+GOOD/'` and `sSTATUS_FAIL = '+FAIL/'`. `GameOfMir/M2Server/ObjBase.pas` emits these short statuses from the `CM_TURN` (3010), `CM_WALK` (3011), and `CM_RUN` (3013) processing branches after the corresponding `ClientChangeDir`, `ClientWalkXY`, or `ClientRunXY` call. The successful branch updates the server-side action tick and then emits `+GOOD/` plus the tick value; immediate rejection emits `+FAIL/` plus the tick value. This confirms that the transport must recognize the whole short `#...!` frame payload, including the slash-delimited tick suffix, and the controller must parse the status token before `/`.

The client transport now preserves the full control payload; the controller extracts the first slash-delimited token, accepts `GOOD` and `FAIL`, and handles `=DIG` separately. Network tests cover receiving the short `+GOOD/` frame; controller tests cover the movement gate, actor-scoped updates, `+GOOD`, `+FAIL`, and the Delphi ten-second missing-response watchdog.
