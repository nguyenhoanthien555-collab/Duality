# Overnight Forensic Audit Report

**Date:** 2026-09-12 (overnight session)
**Branch:** `checkpoint/elemental-monster-phase` @ `dad33af` (HEAD unchanged — no commits were made; all changes are in the working tree, attributable to this mission)
**Method:** source inspection, static reasoning, headless JUnit tests, full-suite runs, production build. **No Minecraft client or server was launched** (per mission constraint), so nothing below claims in-game verification.

---

## Executive summary

| Category | Count |
|---|---|
| Production code fixes | **4** (1× P1, 1× P2, 2× P3) |
| Documentation-truth fixes | 1 (stale javadoc, accompanies the P2) |
| P4 defects recorded, deliberately not changed | 9 |
| False suspicions raised and disproven during the audit | 3 (documented below — none was a defect) |
| New test classes | 3 (plus 1 existing class extended) |
| New tests | 7 |
| Full suite after fixes | **218 classes / 1608 tests / 0 failures / 0 errors / 19 skipped** (baseline before fixes: 215 / 1601; the 19 skips are the pre-existing `ElementalMonsterCapabilityTest` suite, untouched) |
| Production build | `BUILD SUCCESSFUL` — fresh `build/libs/duality-1.1.0.jar` |
| `git diff --check` | clean (exit 0; only pre-existing autocrlf warnings) |

The user-reported defect — **relics and artifacts leaving their Curios slots into the inventory on relog** — was found, root-caused, fixed, and regression-tested. It is finding P1-1 below.

All pre-existing dirty and untracked work in the tree (Warden Dragon WIP, trident/ tree, gametest/ tree, registry and asset edits) was preserved untouched; every mission change was verified by diff inspection to sit additively on top of it.

---

## P1-1 — Relics/artifacts ejected from Curios slots on relog (user-reported)

**File:** `src/main/java/com/ember/duality/alignment/AlignmentManager.java:389`
**Fixed** + `AlignmentRelogFailOpenTest` (2 tests).

### Root-cause chain

1. Curios persists equipped stacks inside the player's capability NBT. On relog, deserialization runs while the player is still being constructed: `readTag` → per-slot `isItemValid` → `canEquip`. This happens inside `PlayerList#load`, **before** `PlayerLoggedInEvent` fires.
2. Duality gates rare-or-better equipment by alignment stance and elemental ledgers. `AlignmentManager.checkEquip` is the `canEquip` implementation, so it runs during that deserialization window.
3. The stance/dominance caches were wiped on the previous logout (and are only refilled by the login poll, which had not run yet). For a player the engine holds no state for, stance read BALANCE — which suppresses nothing, so that half of the gate already failed open — but the ledgers read as all-zero, so every gated item answered "shortfall."
4. Curios treats a rejected stack as invalid and moves it into the player's inventory. Result: the gear "flew out" of its slots on every relog.

The ledgers are derived from the very worn set being validated, so they *cannot* be known at that moment. The caches are the only footprint of the alignment poll, and on the server the poll is their only writer — their joint absence reliably means "no poll has run," not "the player fails the gate."

### The fix

```java
if (!stanceCache.containsKey(pid) && !dominanceCache.containsKey(pid)) return null;
```

Fail open on the same condition `activeEquipment` and `isActive` already treat as "unknown player = fully active." The login refresh re-enforces both rules moments later with identical numbers, so nothing is permanently bypassed — the fix only removes the invalidation window that existed solely *before* the first poll.

### Why it is safe

- Both caches must be empty. A player who has been polled at least once (whose caches were partially written) is never exempted — the gate still applies with real numbers.
- Seeding paths that legitimately pre-populate caches (e.g. `setClientDominance` in tests) still work because they make the maps non-empty.
- A server restart does not weaken the gate: caches are rebuilt by the first poll after login, and this code path only answers the pre-poll window.

---

## P2-1 — Warden Dragon: stagger left a two-clip sequence half-armed

**File:** `src/main/java/com/ember/duality/wardendragon/WardenDragonEntity.java:653` (`hurt`)
**Fixed** + `WardenDragonStaggerDisarmTest` (2 tests).

### Root cause

The dragon's two-clip skills work as: wind-up clip (arms `pendingFollowUpClip`, captures an `impactAnchor`) → release into locomotion → `consumePendingFollowUp` fires the dive, which reads the wind-up's captured anchor for its dash and impact volume.

Three things could end that sequence early: a phase transition, death, and — the gap — **a stagger**. `hurt` calls `combat.beginHitReaction(CLIP_HIT_LIGHT)`, which succeeds only when the machine is interruptible (pre-CHARGE or post-RECOVERY). When a hit landed while a wind-up was still short of CHARGE, the stagger replaced the wind-up clip — but the armed follow-up and captured anchor survived it. The moment the stagger released into locomotion, `consumePendingFollowUp` fired the dive anyway, at a position recorded *before* the stagger: a dive impact out of nowhere, the exact class of bug the brain's own javadoc warns about.

### The fix

`hurt` now performs the same disarm `enterBossPhase` and `die` already perform:

```java
this.brain.clearPendingFollowUp();
this.impactAnchor = null;
```

Mirrors of the disarm now exist at all three sequence-enders (the regression test counts them). Proven safe in every reachable case because: `beginHitReaction` requires interruptibility, so this never cancels a committed clip; `tickDashMovement` already treats a null anchor as "no dash"; and the anchor's only readers are the dash and anchored volumes of the clip that captured it — the next cast re-captures.

### Accompanying documentation-truth fix

`WardenDragonCombat.java:138` — `beginPhaseTransition`'s javadoc claimed *"Nothing calls this yet; the phase system that owns it is Phase 7"*, false since the phase ladder shipped (three call sites at `WardenDragonEntity` lines 577/584/591). Corrected to describe the real caller and where the disarm lives. No code change.

---

## P3-1 — TridentAspectRegistry NPE on corrupted save data

**File:** `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java:66`
**Fixed** + `TridentAspectRegistryTest.getToleratesNullId`.

The strike entity's synched aspect id is written to NBT as a string and read back unvalidated; `ResourceLocation.tryParse` returns `null` for a malformed string, and `get(null)` was an NPE. Because the read happens in entity deserialization and the lookup in `tick`, a single corrupted entity tag would **crash-loop the entity every tick**. The VFX and behavior layers already tolerate an unknown Aspect; the registry now answers null like any unknown id:

```java
if (idOrItemId == null) { return null; }
```

One guard line at the chokepoint closes the whole class of corruption.

## P3-2 — VoiceManager: stale queued whisper replayed on relogin

**File:** `src/main/java/com/ember/duality/relic/voice/VoiceManager.java:165`
**Fixed** + `VoiceManagerLogoutTest` (2 tests).

A whisper queued before logout survived in the static per-player queue (tick never checks a request's age) and played — potentially hours later — to whoever logged back in on that connection. Added a `PlayerLoggedOutEvent` handler that clears `activeVoice`, `queues`, and `profiles`.

The cooldown map is deliberately **kept**: it is keyed on game time, so it survives relogin coherently, and clearing it would let a player reset voice cooldowns by relogging. The test asserts both the clears and the absence of a cooldown clear.

---

## Dedicated audit: Warden Dragon

Full read of `WardenDragonEntity`, `WardenDragonCombat`, `WardenDragonBrain`, `WardenDragonAttack`, `WardenDragonAttackGoal`, `WardenDragonHitVolume`, `WardenDragonImpact`, client model/renderer. **Result: one real defect (P2-1, fixed), everything else verified sound:**

- **Phase thresholds 66/33/15%** — the ladder in `aiStep`/`enterBossPhase` arms each threshold once; escalation relieves cadence but never per-clip cooldowns (the brain's own invariant, and it holds).
- **Persistence & relog** — combat state is transient by design; clip cooldowns live in the machine and rebuild on load. No cross-session stale state found.
- **Transition locking** — `beginPhaseTransition` only ever runs from the entity's phase ladder with the same disarm contract as death.
- **Death terminality** — `die` performs the disarm; no post-death decision path exists (`mayDecideOrChain` gates on the goal, which stops on death).
- **`nextDecisionAge`** — measured against the machine's own clock (`combat.age()`), single-clock invariant holds; relief is floored at 6 ticks.
- **Duplicate impact prevention** — `WardenDragonImpact` dedups by entity identity per impact window; the through-window invulnerability save/zero/restore is ordered correctly.
- **Hit volume correctness** — `WardenDragonHitVolume` gathers candidates then retests against the live entity (no TOCTOU), the ring volume excludes its inner hole, vertical overlap is inclusive but tight, and the arc folds to the target's center for near-melee so a hugged target can't stand in a dead zone.
- **Attack cancellation** — `isInterruptible()` is exactly pre-CHARGE or post-RECOVERY; the stagger path (P2-1) was the only sequence-ender missing its disarm, now fixed.
- **Target/boss death during attack** — marker dispatch checks `isAlive` on both sides; the goal drops target on death; anchored volumes fall back to the entity position when the anchor is null.
- **Zero-vector safety** — `Vec3.normalize` call sites in impact/dash all guard or cannot see a zero vector (verified individually).

## Dedicated audit: Primordial Trident (9 Aspects)

Full read of `TridentStrikeEntity`, `PrimordialTridentItem`, `PrimordialTridentEvents`, `TridentAspectVfx`, all nine `*TridentAspectBehavior` classes, the registry. **Result: one defect (P3-1, fixed); the protected surfaces were not modified beyond that guard.**

- **Throw order vs. vanilla** — I initially suspected Duality damaged the trident stack *before* the entity copies it, unlike vanilla. Extracted the decompiled vanilla 1.20.1 Forge sources from the gradle cache and verified: vanilla also calls `hurtAndBreak` **before** `new ThrownTrident(...)`. Duality is exact parity, including the creative-mode no-mint behavior. No defect.
- **Loyalty-III homing parity, two-value state clamp, once-per-second soak sweep, null-tolerant VFX** — all verified sound.
- **Tideborn (LOCKED) and the shared lifecycle/networking** — untouched, per protection order.

## Dedicated audit: Worldgen (Warden Depths)

Full read of `WardenDepthsSpawner`, `WardenDepthsCombatTracker`, `WardenDepthsData`, `WardenDepthsBossController`, `WardenDepthsGenerator`, `WardenDepthsPiece`, room/tier registries. **Result: no defects fixed; two P4s recorded** (corrupted-NBT total=0 wedge, bossAlive loaded-entities blind spot — both unreachable via normal writes, see register).

- Structure piece NBT round-trips every field it writes; `byName` fallbacks on room/tier lookups are total (never throw on unknown strings); `recordKill` returns false on a null encounter **without creating an orphan record** (I specifically chased the "orphan record wedges a room out of UNINITIALIZED into an infinite spawn loop" hypothesis — disproven); the boss controller's record bookkeeping cannot double-reward.

## Other subsystems audited clean (no changes needed)

- **Networking** (`ModNetwork`, `C2SCastSkillPacket`, `StateSwitchPacket`): strict versioned channel predicate both sides; both C2S packets are server-authoritative — the client-claimed `chargeTicks` is validated server-side and never trusted. One P4 recorded (no server-side throttle on state-switch sound spam).
- **Reaction engine** (`ReactionManager`, `MagmaReaction`, `PurifyReaction`): reentrancy guarded by a `PROCESSING_ENTITIES` key set; cooldowns freed on death/level-leave so no leak; the chain engine pays its cooldowns through `applyCooldown` like every other path.
- **Static-map lifecycles**: swept every static `Map`/`Set` keyed by player UUID. VoiceManager was the only one whose session state was both unbounded and replayed (P3-2, fixed). RelicWhisper's 17 maps are P4-9 (deliberately not cleared — its `seen*` flags are session-scoped by construction, and clearing would replay one-time whispers).

---

## P4 register (recorded, not changed)

Per mission rules these are documented but untouched — each is either unreachable through normal writes, a bounded cosmetic/economic tradeoff, or a design decision that needs the owner's call:

1. **`WardenDragonCombat.cancel()` has no production callers** — dead API in a protected surface; removal is the owner's call.
2. **`WardenDepthsData` corrupted-NBT wedge** — a hand-corrupted structure tag with `total=0`/`unrewarded` would park a room in UNINITIALIZED forever and re-garrison on every entry. Unreachable via normal writes (the writer never emits those values together).
3. **`WardenDepthsBossController.bossAlive` only sees loaded entities** — re-entering an arena whose boss chunk is unloaded could raise a second boss; bounded (the first despawns with its chunk) and cannot double-reward.
4. **`StateSwitchPacket` has no server-side throttle** — a modified client can spam the sound/sync broadcast. Cosmetic/log noise only; no state corruption.
5. **`DUALITY-ELEMENT-TRACE` logs at INFO on every cast/reaction** — production log noise; should be DEBUG in a shipping build.
6. **`DiscoveryManager` is dormant** — zero event subscribers; the system ships disabled. Wired-but-dormant or forgotten, the owner should decide.
7. **`DualityCapability` Divine Presence double-gate** — the %30 and %20 gates can both apply to the same interaction; likely intended as alternatives, reads as a bug. Protected surface, not touched.
8. **`ProjectileMovementController` per-tick homing rescan** — `findFirst` over all entities every tick while homing; a perf concern, not a correctness defect. No change without profiling (and no profiling without a live game, which this mission forbade).
9. **`RelicWhisper` static maps have no logout cleanup** — 17 maps keyed by player UUID. The `seen*` flags are session-scoped by construction; clearing them would replay one-time whispers, which is worse than the leak. Design decision needed, not a mechanical fix.

---

## False suspicions raised and disproven (recorded for honesty)

1. **"Duality's trident throw damages the stack before the entity copies it, unlike vanilla"** — disproven against decompiled vanilla 1.20.1 Forge sources; order is identical. No defect.
2. **"`recordKill` before the `expectedTotal` guard can create an orphan record that wedges a room into an infinite spawn loop"** — disproven; `WardenDepthsData.recordKill` returns false on a null encounter without writing.
3. **"`cancel()` being uncalled means interrupted attacks leak cooldowns"** — disproven; nothing can reach `cancel()` in production, so nothing leaks through it (which is itself P4-1).

---

## Verification evidence

| Gate | Result |
|---|---|
| Baseline (pre-mission) | 215 classes / 1601 tests / 0 failures / 0 errors / 19 skipped |
| Full suite after fixes (`gradlew cleanTest test`) | **218 classes / 1608 tests / 0 failures / 0 errors / 19 skipped** — delta is exactly the 3 new test classes + 7 new tests |
| Production build (`gradlew build`) | BUILD SUCCESSFUL, fresh `duality-1.1.0.jar` (~15 MB) |
| `git diff --check` | exit 0 (pre-existing autocrlf warnings only) |
| Post-green re-sweep | 0 TODO/FIXME introduced; 0 printStackTrace; 7 empty catches, each previously verified as ignored-parse-fallbacks |
| Final diff inspection | Every mission-touched file verified: clean-before files (`VoiceManager`, `WardenDragonCombat`) show exactly my hunks; pre-dirty files (`AlignmentManager`, `WardenDragonEntity`) carry my hunks additively atop the preserved WIP |
| HEAD | `dad33af`, unchanged — no commits, no reset, no checkout, no clean |

**What was NOT done, by constraint:** no game client or server was launched; `runGameTestServer` was not run (its 3 pre-existing WIP failures are documented in project memory and are product WIP, unrelated to this mission). Every claim above is backed by a headless JUnit run, a compile, or source-level reasoning traceable to the cited file:line.

---

## Complete list of files changed by this mission

**Production (4 files, 5 changes):**
- `src/main/java/com/ember/duality/alignment/AlignmentManager.java` — P1 fail-open guard (+ comment)
- `src/main/java/com/ember/duality/wardendragon/WardenDragonEntity.java` — P2 stagger disarm in `hurt` (+ javadoc updates)
- `src/main/java/com/ember/duality/wardendragon/WardenDragonBrain.java` — javadoc: stagger added to sequence-enders (no code change)
- `src/main/java/com/ember/duality/wardendragon/WardenDragonCombat.java` — javadoc truth fix (no code change)
- `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java` — P3 null guard
- `src/main/java/com/ember/duality/relic/voice/VoiceManager.java` — P3 logout handler (+ imports/annotation)

**Tests (4 files):**
- `src/test/java/com/ember/duality/alignment/AlignmentRelogFailOpenTest.java` — new (2 tests)
- `src/test/java/com/ember/duality/wardendragon/WardenDragonStaggerDisarmTest.java` — new (2 tests)
- `src/test/java/com/ember/duality/relic/VoiceManagerLogoutTest.java` — new (2 tests)
- `src/test/java/com/ember/duality/trident/TridentAspectRegistryTest.java` — extended (+1 test)

**Docs:** this report.
