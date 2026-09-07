# Phase 4 — Combat State Foundation

Milestone report. Warden Dragon → Duality (Forge 1.20.1, GeckoLib 4.8.4).

## Why Phase 4 was the next phase

Determined from coverage, not from the phase list. A read of the repository found that a prior
session had already delivered Phase 1 (`INTEGRATION_GAP_REPORT.md`), Phase 2 (`EXPORT_MAPPING.md`)
and Phase 3's registration path — entity, model, renderer, attributes, renderer binding, the
`geckolib` dependency in `mods.toml`, the generated `warden_dragon.animation.json` and
`WardenDragonTimings` with its 10-test suite. Phases 4 through 7 had no code at all.

Phase 4 is also the largest piece of work that **blocker B1 does not block**. B1 (no
`geo/entity/warden_dragon.geo.json`) stops rendering, and therefore stops every in-game check.
The state machine is server-side and made of integers, so it can be built and verified now, while
anything that needs to be *seen* cannot be.

## What was built

| File | Lines | Status |
|---|---|---|
| `wardendragon/WardenDragonState.java` | 103 | new |
| `wardendragon/WardenDragonMarker.java` | 76 | new |
| `wardendragon/WardenDragonCombat.java` | 311 | new |
| `wardendragon/WardenDragonEntity.java` | 310 | modified (+4 members, +3 overrides) |
| `test/…/WardenDragonCombatTest.java` | 361 | new, 12 tests |

Nothing else in the repository was touched. No Blender file was opened. No asset was created,
renamed or invented, and `warden_dragon.animation.json` is byte-identical.

### The state axis

`WardenDragonState` — IDLE, MOVING, ATTACKING, HIT, RECOVERY, PHASE_TRANSITION, DEAD — is the
brief's list verbatim. It is deliberately a **third** axis, not an extension of either existing one:

- `boss.BossState` (SPAWNING…DEFEATED) is the *encounter* lifecycle, and advances per phase.
- `combat.CombatState` (OBSERVING…RECOVERING) is the AI *decision* cycle.
- `WardenDragonState` is the *body*: what clip owns the animal and what it is committed to.

All three can hold at once — ENGAGED, EXECUTING, ATTACKING — and each answers a different question.
Folding this into either existing enum would have made "the boss is enraged", "the AI is deciding"
and "the left claw is mid-swing" one variable. `canTransitionTo` follows `CombatState`'s existing
shape, so the convention is borrowed rather than reinvented.

### The marker semantics are the asset's, unchanged

`WardenDragonMarker` has exactly six constants — TELEGRAPH, CHARGE, IMPACT, SECONDARY_IMPACT,
RECOVERY, END — because those are the six the `.blend` authored and the six the animation JSON
publishes. Nothing was added and nothing was reinterpreted. The enum exists only so the machine can
*iterate* the vocabulary instead of writing the same six-way `if` chain at every call site, which
is also what stops a caller forgetting that any marker may be `ABSENT`.

Every tick the machine compares against comes from `WardenDragonTimings`. The one number it takes
from its caller is cooldown length, because that is gameplay tuning rather than authored timing —
`beginAttack(clipName, cooldownTicks)` makes the caller state it rather than letting this layer
invent it.

### Commitment rule

Read straight off the marker table:

```
tick 0 ─── TELEGRAPH ─── CHARGE ─────── IMPACT ─── RECOVERY ─────── END
   │ interruptible │      │  committed                │ interruptible │
```

- Interruptible before `CHARGE`; committed from `CHARGE` to `RECOVERY`; interruptible again from
  `RECOVERY` to the last tick.
- A clip with **no** `CHARGE` — every stagger, plus the two pure-recovery clips — is committed from
  its first tick. That is what makes a stagger *absorb* further hits rather than restarting on each
  one, and it is the anti-animation-spam guarantee the brief asked for with no counter needed:
  `WD_HIT_LIGHT` refuses to restart until tick 8 of 16, so a player hitting every tick sees one
  stagger, not sixteen.
- `PHASE_TRANSITION` overrides commitment on the way in and refuses every interruption while it
  runs, because a phase change is a server decision a player must not be able to deny by keeping the
  dragon busy.
- Release happens at `lengthTicks`, not at `END` — the two marker-less one-shots
  (`WD_CHARGE_START`, `WD_STOP_FROM_RUN`) have no `END` to release on, and `END == lengthTicks`
  wherever `END` exists. One rule covers all 35 one-shots.

The three clips with no `IMPACT` and the two with `CHARGE` but no `TELEGRAPH` (EXPORT_MAPPING §12)
are handled by this uniformly rather than special-cased, which is what the whole-table test proves.

### Tick convention

`elapsed` is a **position**: it names the tick the next `tick()` will process. A clip that has just
started sits at 0; a clip at `elapsed == charge` has arrived at its commitment point without having
reported it yet. Windows include their own marker tick, so `isInterruptible()` flips on the same
tick the state does rather than one after it. No authored marker sits on tick 0, so that boundary is
currently unobservable in the asset either way.

### Entity wiring

`WardenDragonEntity` gained four members and three overrides, and nothing else:

- `tick()` — advances the machine once per server tick, server side only, and feeds it real
  horizontal motion so a completed clip releases into IDLE or MOVING correctly.
- `hurt()` — plays a stagger when damage actually lands, subject to the commitment rule. This is
  the first code in the project that calls `triggerAnim`. No light/heavy split: the threshold that
  would choose between `WD_HIT_LIGHT` and `WD_HIT_HEAVY` is a tuning number this phase has no basis
  for.
- `die()` — enters the terminal state and pushes the death clip before `super.die`, so the trigger
  reaches tracking clients while there is still an entity to play it on.
- `getCombat()` — the handle Phases 5 and 7 drive the dragon through instead of fields of their own.

The markers `tick()` returns are read and discarded. That is the honest state of Phase 4: the clock
is correct and the events fire on the authored tick; deciding what an `IMPACT` *does* is Phase 5,
and inventing an effect for it now would be inventing gameplay.

## Verification

Ran `./gradlew compileJava compileTestJava test --offline`, Java 17.0.20 Adoptium.

| | suites | tests | failures | errors | skipped |
|---|---|---|---|---|---|
| Baseline before this phase | 153 | 1123 | 0 | 0 | 19 |
| After this phase | 154 | 1135 | 0 | 0 | 19 |

`BUILD SUCCESSFUL`, exit 0. The delta is exactly the 12 new tests; no existing test changed
behaviour. The 10 tests of `WardenDragonTimingsTest` were preserved untouched and still pass —
including `entityReferencesOnlyRealClips`, which matters because this phase edited the entity's clip
literals, and `noBoneChannelsAreClaimed`, which still holds because the animation file was not
touched.

The 12 new tests, and what each is actually load-bearing for:

| Test | Guards against |
|---|---|
| every one-shot clip runs to completion and fires exactly the markers it carries | deadlock on any of the 35; a marker firing twice, on the wrong tick, or not at all — checked against the generated ticks, not restated ones |
| the eight cycling clips are refused as attacks | a looping clip owning the state and never releasing |
| movement selects between the two locomotion states | movement cancelling an attack |
| interruptible before CHARGE, committed until RECOVERY | the commitment rule, at all 49 ticks of `WD_BITE` |
| a stagger absorbs further hits until its own recovery | stagger spam under repeated damage |
| a cooldown blocks the clip it was set on and no other | one attack's cooldown leaking onto another |
| death is terminal | a dead dragon acting; duplicate death events |
| a phase transition cuts through commitment | a player denying a phase change; and it still releasing cleanly |
| the telegraph window opens at TELEGRAPH and closes at CHARGE | telegraph and countdown queries drifting from the markers |
| cancel releases a wind-up but not a committed swing | a swing being cancelled after it should have landed |
| chaining out of recovery restarts the clock | a chained attack inheriting the previous clip's tick offsets |
| the transition table is closed at DEAD | illegal transitions being silently legal |

### NOT VERIFIED

No Minecraft runtime check of any kind was performed, and none is possible while B1 stands. Marked
explicitly rather than glossed:

- **NOT VERIFIED** — the entity renders. It cannot: there is no `geo/entity/warden_dragon.geo.json`.
- **NOT VERIFIED** — `triggerAnim` reaches the client and plays `WD_HIT_LIGHT` / `WD_HIT_HEAVY`.
  It compiles against GeckoLib 4.8.4; whether the packet round-trips was not observed.
- **NOT VERIFIED** — server tick order in a live world, i.e. that `MOVING_SPEED_SQR` reads real
  motion the way it does in theory.
- **NOT VERIFIED** — the death clip's held frame, and how it looks being cut short (see below).
- **NOT VERIFIED** — anything about damage, hitboxes, VFX or the boss bar, because none exists yet.

## Remaining blockers

- **B1 — no geometry, no texture.** Unchanged and still the critical path. GeckoLib bakes
  `bone.cubes()` only and the Blender source is 76 poly meshes, so this is hand-authoring in
  Blockbench against the 111 existing bone names, not an export setting. Until it exists a spawned
  Warden Dragon cannot be rendered and no runtime verification of any later phase is possible.
- **B2 — entity size undecided.** `EntityType.sized(6, 8)` and the absent `withScale` are two
  independent decisions that both wait on the model. Phase 7 owns them.
- **B3 — boss progression state is not durable.** `BossManager` keeps encounters in an in-memory
  map and despawns on `onEntityLeaveLevel`, so a chunk unload discards phase and participants. The
  intended fix for this boss is entity-level `addAdditionalSaveData` / `readAdditionalSaveData`
  re-registering on load, which fixes it without editing `BossManager`. Phase 7.
- **B4 — Blender VFX are not exportable.** Category A is achievable for zero of the nine systems;
  all of them are B+C (timeline event plus a runtime effect). Phase 6.
- **B5 — no runtime verification.** Downstream of B1. GameTest run configs exist but no gametest is
  registered.
- **New, minor.** `WD_HIT_HEAVY` is 32 ticks and vanilla removes a mob 20 ticks into its death, so
  the held last frame is cut short. Fixing it means overriding death timing, which moves loot and
  progression timing with it — that is Phase 7's death handling, not this phase's.

## Next phase

**Phase 5 — First Combat Slice.** It is now the next unblocked increment, and the state machine it
needs exists. Scope, from the brief: IDLE, WALK, `WD_CLAW_L`, `WD_BITE`, `WD_GROUND_POUND`,
`WD_SONIC_ROAR`, HIT, DEATH end to end — animation → state → timing → damage → cooldown → VFX
trigger. Concretely that means an attack-selection goal that calls `beginAttack`, and an `IMPACT`
handler that hurts entities in a swept volume, both driven off the markers `tick()` already returns
and off the four clips' authored ticks (`WD_BITE` 4/15/25/33/48, `WD_CLAW_L` 4/17/28/38/56,
`WD_GROUND_POUND` 5/27/44/51/59/80, `WD_SONIC_ROAR` 7/27/42/56/73/96).

Damage application is server-side and unit-testable in the same way the state machine was, so
Phase 5 can be verified to the same standard without a client. Phase 6's VFX and Phase 7's boss bar
partly cannot, and Phase 7 additionally needs B2 resolved, which is why they follow rather than
lead. **B1 remains the only thing standing between all of this and something a player can see**, and
it is a modelling task, not a code task.



