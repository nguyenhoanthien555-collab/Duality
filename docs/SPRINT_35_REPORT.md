# Sprint 35 Part 1 — Foundation Stabilization Report

**Scope:** Balance Gauge, World Event engine, Gameplay Balance (R5, D3)
**Date:** 2026-08-05
**Status:** Phases 1–3 code-complete. **Phase 4 validation INCOMPLETE — compile not run (see §10).**

> **Read §10 before treating this sprint as done.** Phase 1 compiled clean before Phases 2 and 3
> were written. The seven files changed in Phases 2 and 3 have **never been compiled**, because the
> tool that runs Gradle has been unavailable for the entire span of that work. Every claim in this
> report about those files rests on static inspection, not on a build. The sprint's own completion
> criterion — *"Build succeeds with no new errors"* — is **not met**.

Supporting records: `SPRINT_35_PHASE_1_BALANCE_GAUGE_AUDIT.md`,
`SPRINT_35_PHASE_2_WORLD_EVENT_AUDIT.md`, `SPRINT_35_PHASE_3_GAMEPLAY_BALANCE.md`.

---

## 1. Balance Gauge Audit Results

**Verdict: partially broken across three independent layers.** Not HUD-only, not sync-only.

| Layer | Verdict |
|---|---|
| Player capability, NBT save/load, serialization | Working |
| Network packets, client sync | Working |
| HUD registration | Working |
| **HUD rendering** | **BROKEN** — Perfect Balance indicator invisible |
| **Alignment transitions** | **BROKEN** — event unreachable |
| **Alignment item counts** | **BROKEN** — wrong values fed to live gameplay |
| Balance Manager | Working, with dead code |
| Commands / debug | Partial — no `/duality balance` exists |

Balance accumulated, persisted and synced correctly the whole time. What failed was the player's
ability to *see* Perfect Balance, the alignment system's ability to *announce* a path change, and the
correctness of item counts three gameplay effects scale from.

Seven suspicions were checked and **ruled out** (client capability population, balance loss on
save/load, loss on death/respawn, negative-balance wire corruption, threshold/zone misalignment,
unconsumed `BalanceStateEvents`). Recorded in Phase 1 §3 so they are not re-investigated.

**One finding was deliberately left alone.** The whole gauge is gated on `hasRelicEquipped()`, whose
only production caller is `TheCallOfGodItem.onEquip` — whose tooltip says *"Unlocks the Duality
Balance & Relic Whispers."* That is the authored contract, not a defect. **Testing implication: the
gauge cannot be validated without equipping The Call of God first.**

---

## 2. Balance Gauge Repairs Applied

| # | Defect | Repair |
|---|---|---|
| 1 | `(int)(0.7 + 0.3·sin x)` truncated a **[0.4, 1.0]** range to 0 on nearly every frame, so the gold centre line never drew | Cast once at the end: `(int)(alpha * (0.7 + 0.3·sin x))` — matching the same file's three already-correct pulses |
| 2 | `setScores` called twice with **identical arguments**, then path compared across the no-op — `AlignmentChanged` was **unreachable** | Capture path before the single write, compare after |
| 3 | Item counts reconstructed as `score / 8`; real weights are 4, 5, 6, 8, 12 | `PlayerAlignmentData` stores the counts `onCuriosPoll` already computed and discarded |
| 4 | Zone thresholds defined twice (server read one copy, HUD the other) | `getBalanceZone()` delegates to `BalanceZone.fromValue` — single definition, values unchanged |
| 5 | Dead code | Deleted `AlignmentMeterRenderer` (registered listener with an **empty body**, invoked every frame to do nothing), `OVERLOAD_DMG_ID`, `isInCombat(UUID)`, unused locals, and a no-op arithmetic branch |

Defect 3 fed live gameplay: corruption cleansing rate, Sacred Ground self-heal, and Sacred Ground
ally radius all scale from those counts. Fixing it **changes live numbers** — a correction, not a
regression, but a visible one.

**`AlignmentChanged` has zero listeners.** Repair 2 makes it fire correctly; nothing consumes it yet.
Flagged rather than filled with a speculative listener.

---

## 3. World Event Audit Results

**Verdict: two independent systems coexist — one active but leaking, one fully implemented but
dead — and on a dedicated server neither loads any content at all.**

Severity roll-up: **5 CRITICAL, 1 HIGH, 2 MEDIUM, 5 LOW.**

The profile system (`WorldEventManager` + `WorldEventProfile` + `WorldEventAPI`) is well-architected:
state machine, trigger evaluation, wave pacing, boss guard, retention sweep and reward wiring are all
correct. It was broken by a small number of faults at its edges.

| ID | Sev | Defect |
|---|---|---|
| WE-1 | CRITICAL | `terminate()` calls `ConcurrentHashMap.remove(null)` — throws NPE for every event without an encounter/presence id, i.e. **all 3 periodic events** + `godlike_arrival` |
| WE-2 | CRITICAL | `onPresenceCreated` creates without starting — event stuck at `PREPARING` **forever**, never ticks, never terminal, never swept. One permanent leak per DANGER+ presence |
| WE-3 | CRITICAL | `tickActiveEvents` has **zero callers** — the entire old runtime system never advances |
| WE-4 | CRITICAL | `WorldEventRegistry.clear()` wipes `RUNTIME_EVENTS`, repopulated only by a `static{}` block that runs **once per JVM** — empty for the rest of the session after the first `/reload` |
| WE-5 | CRITICAL | `ContentReloadListener` was `@Mod.EventBusSubscriber(value = Dist.CLIENT)` on a **server-fired** event — **nothing in `duality/content/**` loads on a dedicated server** (12 registries empty) |
| WE-6 | HIGH | Unguarded `(Mob)` cast on an arbitrary JSON string — `ClassCastException` every tick, and `wavesSpawned++` never runs so the bad wave retries forever |
| WE-8 | MEDIUM | `periodicTickCounter` / `lastTriggerCheck` survive server stop — all periodic events roll on the first tick of the next world loaded |

**Why this was invisible:** single-player runs an integrated server inside the physical client, so
WE-5's `Dist.CLIENT` filter is satisfied and everything loads. **A single-player-only test pass
cannot detect WE-5.** WE-1's periodic events had not been triggered in testing, and
`/duality event start blood_moon` hits the *old* system, bypassing the NPE entirely.

Thirteen further suspicions were checked and found **working** (wave pacing under lag, elite routing
on wave mobs via `onFinalizeSpawn`, boss exclusion, terminal cleanup, reward grants, duration expiry,
`finish()` routing, JSON parsing, periodic trigger logic, event listener wiring, networking). Phase 2 §5.

---

## 4. World Event Repairs Applied

Engine only, per *"Repair only the engine."*

| ID | File | Repair |
|---|---|---|
| WE-1 | `WorldEventManager` | Null-guard both `remove` calls in `terminate()` |
| WE-2 | `WorldEventManager` | `onPresenceCreated` now `start(eventId)`s what it creates, matching both sibling handlers |
| WE-3 | `WorldEventManager` + `DualityWorldEvent` | New `tickRuntimeEvents()` driven from the existing tick handler; `DualityWorldEvent` stores its level key on `start` and returns early in `tick` when the level differs |
| WE-4 | `WorldEventRegistry` | `clear()` clears only `PROFILES`; code-registered events survive |
| WE-5 | `ContentReloadListener` | Removed `value = Dist.CLIENT` and the now-unused import |
| WE-6 | `WorldEventManager` | `isAssignableFrom(type.getBaseClass())` guard before the cast, rejecting loudly with the offending profile named — matching the existing boss-guard idiom |
| WE-8 | `WorldEventManager` | `onServerStop` clears `lastTriggerCheck`, resets `periodicTickCounter`; `WorldEventRegistry.resetRuntimeEvents()` clears static event state |
| WE-11 | `WorldEventManager` | Removed unused `ForgeRegistries` import |

**On WE-3's level guard:** `DualityWorldEvent.tick` takes a level and the driver visits every loaded
level each tick. Without the guard one event would tick once per dimension — counting its duration
down several times faster than real time and applying its effects in dimensions where it is not
running. `reset()` was added alongside `stop()` because `stop()` fires `onEnd`, which sends packets
and particles into a level being torn down.

**Recorded, not repaired** (each a design decision, not a defect): WE-7 `abort()` posts `Ended`
without a matching `Started` — changing that alters the contract every consumer is written against;
WE-9/WE-10 ergonomics in `DebugCommands.java`, a file headed *"REMOVE BEFORE RELEASE"*; WE-12
`terminalTimestamps` unit mixing (arithmetic is correct, the doc comment is wrong); WE-13 dead
`WorldEventContext.state`.

**Dev commands NOT added.** Gated on *"Only after the engine is proven stable"* — which requires a
compile that has not run. The audit also found `force` and `reload` already exist as
`/duality event start` and `/reload`; only `debug` and `stop all` are genuinely missing, and the
existing `/duality event list/start/stop` is sufficient for validation. Deferred deliberately, not
forgotten (§12).

---

## 5. R5 Fix Summary — element damage no longer leaks into melee

`ElementDamageEffectType` answers two questions from one params bag, and only one of them consulted
the element scope:

| Path | Question | Scope consulted? |
|---|---|---|
| `contributeMultiplier` | how much to add to *this element's* skill damage | **yes** |
| `collectAttributes` | what passive `ATTACK_DAMAGE` modifier to apply | **no** — only `affects_melee` |

`affects_melee` defaulted to `true` unconditionally and **no content anywhere sets it**, so every
element-scoped bonus also emitted an `ATTACK_DAMAGE MULTIPLY_BASE` modifier. A relic advertising
"+15% Darkness Damage" raised damage from a plain sword swing against every target, including targets
with no elemental involvement at all. The tooltip read the *same* flag, so it stayed silent too.

**An attribute modifier cannot be element-scoped.** `ATTACK_DAMAGE` applies to every swing; a swing
carries no element for `ElementScope.matches` to test, and the modifier is already unconditional by
the time damage is computed. The only honest options are emit it or don't.

**Fix:** the default is now scope-dependent, via one helper both readers call:

```java
private static boolean affectsMelee(@Nonnull EffectParams params) {
    return params.getBoolean("affects_melee",
            ElementScope.isUniversal(params.getString("element", "")));
}
```

`balanced`/`universal` keep melee (that scope genuinely covers everything). Named elements and
alignments contribute **no** melee modifier. Authored content may still set the flag either way.
`collectAttributes` and `describe` share the helper, so tooltip and modifier cannot disagree —
affected relics now render "(spells only)" automatically.

**Blast radius, measured:** of 22 `relicDamage(...)` declarations — 9 `universal` and 3 `balanced`
keep melee; 4 `light`, 4 `dark` and 2 `darkness` lose it. **10 of 22 lose their melee contribution,
12 keep it by design.** The legacy path behaves identically.

**Honest limitation — the +78% melee ceiling SURVIVES this fix.** Sprint 34 recorded R5's worst case
as +78% uncapped melee across 5 slots. Enough universal/balanced relics exist to fill all five:
`0.18 + 0.15 + 0.15 + 0.15 + 0.15 = 0.78`. R5 was a *scope correctness* defect — a bonus naming an
element no longer silently applies to untyped melee. It was never a stacking cap. The uncapped
magnitude is **D10**, a separate open defect (§11).

---

## 6. D3 Design Decision — defense as damage reduction

Percentage-shaped magnitudes (`0.10`, `0.15`) were spent as **flat armor points**:
`defense_bonus` granted **0.1 of one armor point** against a netherite chestplate's 8 — roughly a
fiftieth of the advertised value, across **10 artifact declarations**.

**Determining intent, as required before implementing.** The Design Bible has no chapter on
defensive stat mechanics, so the shipped player-facing text governs — and it is unanimous across four
independent entries: "Warden Heart … **+5% Defense**", "Saint's Broken Halo — +5% Light Damage,
**+5% Defense**", "Warrior's Last Oath — **+5% Defense**", "The Golden Gospel … **+5% Defense**".
Every one states a **percentage**; none states armor points. Where the same content wants armor
points it says so and uses a different effect — `armor_toughness`, and resonance bonuses reading
"+4 Armor" / "+8 Armor".

| | Option | Behaviour | Verdict |
|---|---|---|---|
| **A** | Keep `generic.armor`, rescale to points (`0.10` → `2.0`) | Flat armor points | **Rejected** |
| **B** | Map to proportional incoming-damage reduction | −10% damage taken | **CHOSEN** |
| **C** | New dedicated `defense` effect type | −10% damage taken | Rejected as redundant |

**A rejected:** contradicts four shipped descriptions, and cannot deliver a stated percentage even
rescaled — vanilla armor has diminishing returns, its value depends on what armor is already worn,
and several damage types bypass armor entirely. "+5% Defense" and "+2 Armor" are different promises.

**C rejected:** `DamageScaleEffectType` on `DAMAGE_TAKEN` already does this job — its javadoc
documents scaling incoming damage, and `saint_halo` already uses a `DAMAGE_TAKEN` trigger in shipped
content. A new type would be a second implementation of an existing verb, against the engine's rule
that adding content must not require new engine vocabulary.

**B applied:** `case DEFENSE_BONUS -> defense(value)`, building `damage_scale` on `DAMAGE_TAKEN` with
`factor = 1.0 - value`. `defense_bonus` → `0.90`; `defense_bonus_strong` → `0.85`. Existing type,
trigger and dispatch path; no new vocabulary, no plumbing changes — `DamageInteraction` already
clamps at zero and `EquipmentEventBridge.onLivingHurt` already writes the modified amount back.
Tooltips render correctly through the existing `describe`, styled as a benefit.

**This is a real power increase, deliberately.** These 10 artifacts previously delivered ~1/50th of
their stated defensive value; they now deliver the full stated value. Bringing behaviour in line with
published text, not a neutral refactor.

---

## 7. Files Modified

**Phase 1 — Balance Gauge (6 files, compiled clean):**

| File | Change |
|---|---|
| `client/hud/BalanceGaugeHudOverlay.java` | Fixed integer truncation of the Perfect Balance pulse |
| `alignment/AlignmentManager.java` | Removed duplicate `setScores`; store real item counts; removed dead `isInCombat` |
| `alignment/PlayerAlignmentData.java` | Item-count fields, writer, getters; removed no-op path arithmetic |
| `capability/PlayerDualityData.java` | `getBalanceZone()` delegates to `BalanceZone.fromValue` |
| `balance/BalanceManager.java` | Removed unused locals and dead `OVERLOAD_DMG_ID` |
| `client/ui/AlignmentMeterRenderer.java` | **Deleted** — dead registered no-op listener |

**Phase 2 — World Events (4 files, NOT compiled):**

| File | Change |
|---|---|
| `worldevent/WorldEventManager.java` | WE-1, WE-2, WE-3 driver, WE-6 guard, WE-8, WE-11 |
| `worldevent/DualityWorldEvent.java` | Level binding on `start`/`tick`; new `reset()` |
| `worldevent/WorldEventRegistry.java` | `clear()` spares `RUNTIME_EVENTS`; new `resetRuntimeEvents()` |
| `content/ContentReloadListener.java` | Removed `Dist.CLIENT` filter and unused import |

**Phase 3 — Gameplay Balance (3 files, NOT compiled):**

| File | Change |
|---|---|
| `equipment/effect/builtin/ElementDamageEffectType.java` | Scope-dependent `affects_melee` default via shared helper; javadoc |
| `equipment/EquipmentEffectResolver.java` | `DEFENSE_BONUS` → `damage_scale` on `DAMAGE_TAKEN`; new `defense()`; import |
| `artifact/effect/ArtifactEffectType.java` | Corrected stale `DEFENSE_BONUS` and `DAMAGE_BONUS` comments |

**Totals:** 13 files modified, 1 deleted, **0 new classes**. No content values rewritten — both
Phase 3 fixes are engine-side, so authored magnitudes are reinterpreted rather than edited.

---

## 8. Compatibility Notes

**Save data: fully compatible.** No NBT keys added, removed or renamed. `PlayerAlignmentData`'s new
item-count fields are runtime-only, recomputed by `onCuriosPoll`. Existing worlds and player files
load unchanged.

**Content/JSON: fully compatible.** No schema changes. `affects_melee` was already a recognised
param — only its *default* changed, and content may still set it explicitly in either direction.
`DEFENSE_BONUS` still accepts the same authored magnitudes; only their interpretation changed.

**API: additive only.** New members are `DualityWorldEvent.reset()`, `getLevelKey()`,
`WorldEventRegistry.resetRuntimeEvents()`, and `PlayerAlignmentData`'s counts. `WorldEventRegistry.clear()`
narrowed its behaviour — this is the WE-4 fix, and its only caller is `ContentReloadListener`.

**Behavioural changes a player will notice** (all intended):
1. 10 relics lose melee damage they should never have had (R5); tooltips now say "(spells only)"
2. 10 artifacts deliver full stated defense instead of ~1/50th (D3)
3. Corruption cleansing and Sacred Ground scale from correct item counts (Phase 1)
4. Perfect Balance centre line is visible (Phase 1)
5. Living World events actually advance instead of freezing after their announcement (WE-3)

**Dedicated servers gain all Duality content** (WE-5) — 12 registries that were silently empty now
populate. Anyone who tuned a dedicated server around the broken state will see it change.

---

## 9. Performance Impact

**Net: negligible, with one small saving.**

| Change | Impact |
|---|---|
| WE-3 tick driver | One `getAllLevels()` walk per server tick, over already-active events only; each does an early-return level compare. Restores intended work that was absent |
| WE-1 null guards | Two reference compares on terminate |
| WE-6 type guard | One `isAssignableFrom` per wave spawn — and it *prevents* an exception thrown every tick for the rest of an event |
| WE-8 / `resetRuntimeEvents` | Shutdown only |
| R5 | **Strictly fewer** attribute modifiers applied (10 relics stop emitting one). Same helper called where a param read already happened |
| D3 | Moves work from attribute application (once per equip) to a `DAMAGE_TAKEN` multiply (per hit). One float multiply on an existing dispatch path already walked for other effects |
| Phase 1 HUD | Same arithmetic, cast moved |
| `AlignmentMeterRenderer` deletion | **Saving** — removes a listener Forge invoked every GUI overlay render, every frame, to execute nothing |

No new allocation per tick, no new collections, no polling loops. `EquipmentEffectResolver` runs once
per profile at registration, never per tick — D3 adds no repeated resolution cost.

---

## 10. Validation Results — INCOMPLETE

**This is the section that prevents declaring Sprint 35 Part 1 complete.**

| Phase | Compile | Basis |
|---|---|---|
| 1 — Balance Gauge | ✅ `BUILD SUCCESSFUL`, 0 errors, 11 warnings (all pre-existing deprecations) | Actually run |
| 2 — World Events | ❌ **Never run** | Static inspection only |
| 3 — R5 / D3 | ❌ **Never run** | Static inspection only |

**Why.** Every attempt to invoke Gradle — via Bash, PowerShell, and a Monitor watcher, more than a
dozen attempts across the whole span of Phases 2 and 3 — was refused by the tooling with:
*"claude-opus-5 is temporarily unavailable, so auto mode cannot determine the safety of Bash right
now."* This is an infrastructure outage in the permission classifier, not a code error and not a
Gradle failure. Read-only operations stayed available throughout, which is why audit and repair could
continue while verification could not.

**What was done instead.** Static verification designed to catch what a compiler would, on all seven
uncompiled files. Every symbol, signature and type path the edits depend on was confirmed against
source:

- `EffectParams.getBoolean(String, boolean)`, `getString(String, String)`, `getDouble(String, double)` — exist with these signatures
- `ElementScope.isUniversal(String)` — exists, `public static boolean`
- `DamageScaleEffectType.ID` — exists; reads its param as `getFloat("factor", 1.0f)`
- **Numeric coercion checked:** `getFloat` returns `n.floatValue()` for any `Number`, so the boxed `Double` written by `defense()` reads back correctly — this was the one real type risk in the D3 fix
- `EquipmentEffect.builder(ResourceLocation) → trigger(...) → param(String, Object) → build()` — chain matches the call exactly; `param` takes `Object`, so autoboxing is fine
- `DualityWorldEvent.reset()` — `public`, so `resetRuntimeEvents()` resolves
- `ServerLifecycleHooks` imported; `tickRuntimeEvents()` defined and called
- WE-1, WE-2, WE-3, WE-4, WE-6, WE-8, WE-11 — each confirmed present at its line

**Two apparent defects were investigated and proved to be display artifacts, not code.** A rendered
view of `WorldEventManager` showed `\ Both ids are nullable` where `//` belonged, and a rendered view
of `ContentReloadListener` showed `import com.ember.duality.the assistant.CodexRegistry;` — a package
name containing a space. Both would have been hard compile errors. Grep against the actual bytes
showed `//` and `com.ember.duality.codex.CodexRegistry` respectively. **No edit was made in either
case.** Worth recording: the rendered context in that session was not byte-faithful, so grep against
the file is the authority.

| Criterion | Status |
|---|---|
| Balance Gauge operational | Repaired, compiled, verified by inspection |
| World Event engine operational | Repaired; **compile owed** |
| R5 fixed | Fixed; **compile owed** |
| D3 fixed | Fixed; **compile owed** |
| Build succeeds with no new errors | **UNVERIFIED** |
| No new classes / architecture rewrites | Verified — 0 new classes, all fixes inside existing types |
| No duplicated logic | Verified — Phase 1 removed a duplicate threshold table; R5's shared helper exists specifically so two readers cannot diverge |
| No dead code introduced | Verified — Phase 1 removed 5 dead items; WE-3 revived 4 dead classes rather than adding any |

**Runtime testing has not occurred either** — no world load, no `/reload`, no dedicated-server start.
Static inspection cannot substitute for that, and this report does not claim it does.

---

## 11. Remaining Risks

**Blocking:**

1. **Seven files are uncompiled.** Highest-likelihood failure points, in order: the `DamageScaleEffectType`
   import in `EquipmentEffectResolver`; `getBaseClass()` availability on `EntityType` in 1.20.1;
   `ServerLifecycleHooks` resolution in `WorldEventManager`. All three were checked by inspection and
   look correct — that is not the same as compiled.

**Gameplay:**

2. **D10 — duplicate-behaviour stacking is uncapped, and it now matters more.** Carried from Sprint
   34 §8 and **still open**. R5 does not lower the +78% melee ceiling (§5). D3 makes defense stack
   multiplicatively with no cap: three `defense_bonus_strong` give `0.85³ ≈ 0.61`, i.e. −39% damage
   taken. Multiplicative composition approaches but never reaches immunity, so it is bounded in kind,
   not in magnitude. **Strongest candidate for Sprint 35 Part 2.**
3. **D3 is a live power increase** — 10 artifacts jump from ~2% to 100% of their stated defensive
   value. Correct per published text, but it lands on players all at once.
4. **Dedicated servers change behaviour substantially** (WE-5). Twelve registries that were empty now
   populate. Bosses, elites, loot, world events and threat all begin working where they previously
   did nothing.

**Architectural:**

5. **The dual-`blood_moon` collision persists.** WE-3 wires the tick driver, so both systems now run.
   `blood_moon` exists as a JSON profile (4800 ticks, 6 zombie waves) **and** as `BloodMoonEvent`
   (7200 ticks, mob empowerment). `/duality event start blood_moon` may start **both**. Flagged for
   Sprint 36 — deleting four content-complete events is a content decision, not an engine repair.
6. **No world event persistence.** All state is in static maps; `onServerStop` aborts everything. A
   restart mid-event loses it silently. Defensible for short events; a 7200-tick Blood Moon less so.
7. **WE-7 `abort()` posts `Ended` with no matching `Started`.** Now more reachable, since WE-2 means
   fewer events sit stuck at `PREPARING`. Consumers written defensively tolerate it.
8. **`AlignmentChanged` has no listeners**; **`CodexManager`'s world-event handlers are log-only
   stubs**; **`WorldEventContext.state` is dead** and returns `INACTIVE` for an `ACTIVE` event.
9. **WE-5 cannot be validated in single-player.** The integrated server satisfies the old
   `Dist.CLIENT` filter, so only a real dedicated-server start proves the fix.

---

## 12. Recommendations Before Sprint 35 Part 2

**Do these first, in order:**

1. **Run `./gradlew compileJava`.** Nothing below matters until this is green. If it fails, fix the
   errors — §10 lists where they are most likely.
2. **Then add the two missing dev commands** — `/duality worldevent debug` and
   `/duality worldevent stop all`. Held back deliberately: the sprint says *"Only after the engine is
   proven stable"*, and adding unverified code to an unverified pile would defeat the instruction.
   `force` and `reload` already exist as `/duality event start` and `/reload`.
3. **Runtime-test the four paths static analysis cannot reach:**
   - Equip The Call of God (§1 — the gauge shows nothing without it), confirm the Perfect Balance line
   - Trigger a periodic event end-to-end — this is WE-1's NPE path, previously never exercised
   - Trigger a DANGER+ presence, confirm the event reaches `ACTIVE` (WE-2)
   - **Start a real dedicated server** and confirm the 12 registries populate (WE-5) — single-player cannot show this
4. **Run `/reload` twice** and confirm `/duality event start blood_moon` still resolves (WE-4).

**Then, for Part 2:**

5. **Fix D10 — cap duplicate-behaviour stacking.** The clearest remaining gameplay defect, and both
   Phase 3 fixes now point at it. Recommended as Part 2's primary target.
6. **Resolve the dual world-event system.** Migrate `BloodMoonEvent`'s empowerment formulas, particle
   patterns and Chronicle text into the profile path, then delete the four old classes.
7. **Add `/duality balance`.** No command reports balance value, zone, break timer or Equinox
   cooldown. It would have shortened the Phase 1 audit considerably.
8. **Implement the `CodexManager` world-event handlers** — wired correctly, currently log-only, so
   Chronicle entries the old system wrote are silently absent from the new path.
9. **Decide the `abort()`/`Ended` contract** (WE-7) and make manager and consumers agree.

**Do not** treat items 5–9 as blocking. Items 1–4 are.

---

## Bottom line

Three of four phases are code-complete and each repair traces to a root cause confirmed in source.
Phase 1 is verified by a real build. **Phases 2 and 3 are not, because the tooling that runs the
build was unavailable for their entire duration** — not because verification was skipped or deemed
unnecessary. Sprint 35 Part 1's completion criteria include *"Build succeeds with no new errors"*,
and that criterion is unmet. The single next action is a compile.
