# Delphi assassin-sword attack evidence

## Authority and scope

This note is based on the authoritative Delphi source repository
`lzxsz/MIR2`, fixed commit
`98711dad31567d9a7e272956f6c5a2487000848`. It records the original
client/server attack path; it does not claim that the Android client has
implemented or tested this feature.

## Verified identifiers

From `GameOfMir/MirClient/Grobal2.pas`:

- `CM_LONGHIT = 3019`: client request for 刺杀.
- `SM_LONGHIT = 19`: server broadcast/action identifier for 刺杀.
- `SKILL_ERGUM = 12`: 刺杀剑法 skill identifier.
- `CM_HIT = 3014` / `SM_HIT = 14`: ordinary slash.
- `CM_BIGHIT = 3016` / `SM_BIGHIT = 16`: big-hit action, distinct from
  刺杀.
- `CM_POWERHIT = 3018` / `SM_POWERHIT = 18`: 攻杀, also distinct from
  刺杀.
- `CM_CRSHIT = 3036` and `CM_TWINHIT = 3038` are separate attack IDs.

Source lines: 167-175, 190-202, 1053-1055, 1270-1271.

## Skill activation is a toggle, not the attack packet

In `GameOfMir/M2Server/ObjBase.pas`, handling `SKILL_ERGUM` checks that
the character owns `m_MagicErgumSkill`, toggles `m_boUseThrusting`, and
sends the text control marker `+LNG` when enabling or `+ULNG` when
disabling. The server helper `ThrustingOnOff` changes the same state.

Source lines: 9038-9051 and 9711-9721.

This means a mobile implementation must not treat tapping the ordinary
attack control as implicitly learning/enabling 刺杀. It needs to preserve
the learned-skill/toggle state and only request the thrusting attack when
the server has enabled it.

## Client target-selection condition

In `GameOfMir/MirClient/ClMain.pas`, the normal target attack routine
(`AttackTarget`) starts with `CM_HIT`, then selects other attack IDs based
on learned/enabled skills and MP. It selects `CM_LONGHIT` only when
`g_boCanLongHit` is true and `TargetInSwordLongAttackRange(tdir)` is true.

`TargetInSwordLongAttackRange` computes the tile two steps forward in the
current attack direction, checks that either the X or Y displacement is
exactly two, and requires a living actor at that tile.

Source lines: 2566-2581 and 2691-2724.

The original client therefore distinguishes the second-tile thrust target
from the adjacent-tile ordinary melee target. A generic `CM_LONGHIT`
button without target/range validation would not reproduce this flow.

## Server validation and action broadcast

In `GameOfMir/M2Server/ObjBase.pas`, the incoming combat message dispatch
maps `CM_LONGHIT` to `AttackDir(nil, 4, nDir)`. In `AttackDir`, hit mode
4 is broadcast as `RM_LONGHIT` only if the character has the learned
`m_MagicErgumSkill`; otherwise it remains the normal `RM_HIT` fallback.
The server's action broadcast path maps `RM_LONGHIT` to `SM_LONGHIT`.

Sources: lines 8851-8859, 18785-18845, 5320-5385.

## Animation and effect

In `GameOfMir/MirClient/Actor.pas`, `SM_LONGHIT` shares the base
`HA.ActHit` animation frame range with ordinary hit, power hit, wide hit,
fire hit, CRS hit, and twin hit. The distinguishing 刺杀 visual effect is
selected by setting `m_boHitEffect := TRUE`, `m_nMagLight := 2`, and
`m_nHitEffectNumber := 2`.

Source lines: 3318-3357.

Therefore the evidence does **not** support inventing a separate human
attack-frame range for 刺杀. The verified difference is the action message
and hit-effect selection layered on the shared `ActHit` animation.

## Implementation implications for ybmir2

1. Keep `CM_LONGHIT=3019` distinct from `CM_BIGHIT=3016` and
   `CM_POWERHIT=3018`.
2. Model skill activation separately from attack execution. Preserve the
   server-originated `+LNG` / `+ULNG` state markers, or use an explicitly
   documented equivalent adapter after proving its wire path.
3. Only select `CM_LONGHIT` when the skill is enabled and the target is a
   living actor at the second tile in the attack direction. Otherwise retain
   the normal attack selection.
4. On receiving `SM_LONGHIT=19`, use the shared `ActHit` frame sequence
   and the original hit-effect number 2; do not fabricate a separate
   animation frame index.
5. The Legend mobile reference repository's skill icon path
   `UIRes/skillIcon/000046.png` is a useful cross-project lead only. It is
   not evidence for the Delphi WIL file/frame index or the exact icon asset
   to use in ybmir2.
6. None of the above proves the current ybmir2 client has completed the
   skill toggle, target selection, animation effect, or real-server test.
