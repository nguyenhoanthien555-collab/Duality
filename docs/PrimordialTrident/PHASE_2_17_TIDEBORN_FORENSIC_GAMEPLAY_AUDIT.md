# Phase 2.17 — Primordial Trident Water / Tideborn Forensic Gameplay Audit

Phase: **2.17** — Water/Tideborn Forensic Gameplay Audit (CODE-ONLY)
Date: 2026-09-11
Branch: `checkpoint/elemental-monster-phase`
Mode: **no real-time client, no game launch, no runClient/runServer/runGameTestServer.** Every runtime claim below is labeled `[U] UNVERIFIED — LIVE RUNTIME NOT RUN IN THIS PHASE`; everything else is proven from source, shipped JSON, the vanilla official-mapped sources jar, or the test suite.

Evidence labels: **[V]** verified from current source/asset/vanilla-source read this phase · **[T]** pinned by a passing test (suite re-run this phase, 1475/0/19) · **[I]** inferred from evidence, not directly observed · **[D]** documented in a prior phase report, not re-proven here.

---

## 1. Executive Summary

Tideborn (the Water Aspect Primordial Trident) is a **complete, truthful, server-authoritative weapon** whose gameplay is almost exactly what its tooltip promises. Every claim in its tooltip passive and active lines traces to executable code: Soaked stacks (cap 10, 200-tick window, per-wielder), −4% movement / −2% attack speed per stack, drowning DoT from 3 stacks (1.0×(1+stacks/10) magic/s), mainhand disarm from 5 stacks (5%/s), Wet II + fire clear on every validated hit, and the vanilla-parity throw (10-tick charge, 8.0F+enchant impact damage, unconditional loyalty-III homecoming, no-duplication/no-loss lifecycle proven by 12 GameTests). The VFX and SFX wiring is correct, bounded, single-emission (server `sendParticles` only), and Water-specific through the per-Aspect signature table.

**One CASE B defect was found and fixed:** the passive line omitted the implemented **electric arc** (15% chance on a validated hit, 4.0 indirect magic damage, 60-tick read-gate cooldown per target per wielder, ELECTRIC_SPARK + TRIDENT_THUNDER presentation) — significant implemented gameplay, undocumented. The fix is one truthful clause appended to the passive line, plus one assertion locking the omission can't recur. No gameplay code was changed. Two dead-but-harmless data/registration artifacts (the never-rendered `.hint` lang key, the deliberately-retained `trident_reassemble` sound beat) are documented, not deleted — consistent with the Phase 2.9 §22 retention convention.

Unit suite after the change: **1475 tests, 0 failed, 19 skipped** — identical to the Phase 2.14/2.15/2.16 baseline. GameTests were NOT run this phase (launch prohibition); their 12/12 status is the Phase 2.16 result and is labeled [D]/[U].

---

## 2. Scope

Audited: the Water/Tideborn gameplay surface — `WaterTridentAspectBehavior`, `PrimordialTridentItem`, `TridentStrikeEntity`, `TridentAspect(Vfx|Registry|Behavior)`, `PrimordialTridentEvents`, `WeaponStacks` (as consumed), `WaterBehavior` (as consumed), `ModSounds` trident entries, `sounds.json`, `en_us.json` water-trident entries, and all six trident test suites plus `TridentGameTests`.

Out of scope and untouched: the model/geo/animation/presentation pipeline (PRODUCTION LOCKED by Phase 2.16 — not reopened), renderer architecture, first-person/GUI transforms, Warden Dragon, Warden Depths, Armor, Codex, Relics/Artifacts, and all unrelated dirty work. No Minecraft launch of any kind was performed.

---

## 3. Git Safety

- Working tree at phase start: 236 entries (36 M, 1 D, 199 ??) — matching the baseline snapshot; all unrelated dirty work (Warden Dragon, armor, Codex, networking, registries, logs, build.gradle, mods.toml, …) preserved untouched. **[V]**
- No `git reset`, `git clean`, `git checkout`, `git restore`, `git stash`, `git rebase`, `git commit`, `git push` was run this phase. **[V]**
- Full report in §26.

---

## 4. Previous Phase Ground Truth

| Report | Claim about Water/Tideborn gameplay | Current source agrees? |
|---|---|---|
| 2.13 (designer) | No gameplay claims — pure geometry/designer workflow; only accent colors (water 0x3FD8FF) cross the seam. | Yes — `TridentAspectRegistry.WATER.accentColor() == 0x3FD8FF`. **[V/T]** |
| 2.14 §13–19 | Trigger wiring (triggerableAnim verb→clip), impact beat fires unconditionally after hit (intended), VFX/SFX regression clean, lifecycle no-dupe/no-loss, GameTests 12/12 after harness fixes. | Yes — all re-verified in source this phase. **[V]** |
| 2.15 §11 | A4 live verification, GUI transform fix (translation [0,−6,0]), P1/P2/P3/A1–A4 green. The "9+1=10" creative-catch line was later shown by 2.16 to be a miscount (creative catch mints nothing). | Yes — creative no-copy contract confirmed in `TridentStrikeEntity` ctor comment + GameTest. **[V/T]** |
| 2.16 (production swap) | Production geo = verified candidate (SHA c1807d44…), model pipeline PRODUCTION LOCKED. | Not re-verified (out of scope, presentation layer); not contradicted anywhere. **[D]** |

Per the phase rule, current source wins everywhere; no conflict with any historical claim was found in the gameplay layer.

---

## 5. Tideborn Source Map

| Node | File · location |
|---|---|
| Aspect definition | `trident/TridentAspectRegistry.java` — WATER first, `implemented=true`, accent 0x3FD8FF, elementId `duality:water` **[T: TridentAspectRegistryTest]** |
| Behavior binding | `trident/TridentAspect.java` — `behavior()` returns `WaterTridentAspectBehavior.INSTANCE` for WATER, null otherwise **[T]** |
| Behavior surface | `trident/TridentAspectBehavior.java` — `soakKey()`, `onHit(ServerPlayer, LivingEntity)`, `onSoakSecond(ServerLevel, LivingEntity, long)`; all server-only by contract |
| Water implementation | `trident/WaterTridentAspectBehavior.java` — soak/arc/control/DoT/slip, all constants **[T: registry test pins all 9 values]** |
| Item (melee/charge/throw/tooltip) | `trident/PrimordialTridentItem.java` — `hurtEnemy:189`, `onUseTick:165`, `releaseUsing:79`, `inventoryTick:139`, `appendHoverText:216`, `getName:209` |
| Projectile | `trident/TridentStrikeEntity.java` — `tick:157`, `beginReturn:219`, `endStrike:231`, `onHitEntity:257`, `findHitEntity:305`, `getPickupItem:315`, NBT `read/addAdditionalSaveData:361/378` |
| Sweep driver | `trident/PrimordialTridentEvents.java` — `LivingTickEvent`, once/second at `tickCount % 20 == 7`, server-only, gated on soak-key presence |
| Counters/cooldowns | `item/WeaponStacks.java` — per-target/per-wielder counters on Forge persistent data, pruning reads, window refresh at cap |
| Element application | `element/ElementAPI.apply` + `ElementApplication.fromAbility` (intensity 2, 100 ticks, owner, ability `duality:primordial_trident_water`); `element/behavior/WaterBehavior` (fire clear on apply) |
| VFX | `trident/TridentAspectVfx.java` — bounded `sendParticles` vocabulary, per-Aspect Signature (WATER→SPLASH), tinted core mote from accentColor |
| SFX | `registry/ModSounds.java:59–64` + `assets/duality/sounds.json` (six trident entries with subtitles) + vanilla sound events |
| Tooltip | `assets/duality/lang/en_us.json:628–658` (water_trident + shared platform keys) |
| Tests | `src/test/java/com/ember/duality/trident/` (5 suites) + `gametest/TridentGameTests.java` (12 GameTests) |

---

## 6. Actual Gameplay Behavior

Everything below is read from executable code this phase **[V]** unless labeled otherwise.

**Melee (A/B).** `PrimordialTridentItem extends TridentItem` with no attribute override, so vanilla trident melee applies: ATTACK_DAMAGE +8.0 ADDITION (→ 9.0 total with the player's base 1.0) and ATTACK_SPEED −2.9 (→ 1.1) — verified in the official-mapped vanilla sources jar. On a validated melee hit (`hurtEnemy`, server-side, attacker `ServerPlayer`, target alive, aspect implemented), Water applies: Wet II via ElementAPI (intensity 2, 100 ticks, owner-attributed; `WaterBehavior.onApplied` clears fire), one Soaked stack, and a 15% arc roll.

**Hold/charge (A).** `use()` is inherited vanilla: starts using the item (a right-click hold). `onUseTick` plays `TRIDENT_COMMAND` (0.7/1.0) exactly once at the instant the charge crosses `THROW_THRESHOLD_TIME` (10 ticks) and emits one COMMAND mote every 2 ticks at the hand. Riptide rules are vanilla's: a Riptide-enchanted trident can only spin in water/rain.

**Throw (C).** `releaseUsing` is vanilla's with exactly one substitution — the spawned entity is `TridentStrikeEntity`. Charge < 10 → nothing. Throw speed 2.5 + riptide×0.5, inaccuracy 1.0, durability −1. Sounds: composed `TRIDENT_ATTACK` (1.0/1.0) + mechanical `TRIDENT_DETACH` layer (0.5/1.1); the raw vanilla `SoundEvents.TRIDENT_THROW` is deliberately absent **[T: TridentVfxProfileTest]**. Survival: the stack leaves the hand; creative: it is kept and the entity is `CREATIVE_ONLY` **[T: 4 GameTests]**. Riptide spin (push, 20-tick autospin, vanilla riptide sounds) is preserved verbatim.

**Impact on an entity (D).** `onHitEntity` reimplements vanilla (without the Channeling block): 8.0F + enchant damage bonus, `damageSources().trident`, enderman special case, enchant post-hurt effects; on hurt success with a `ServerPlayer` owner: aspect `onHit` (Wet II + soak + arc roll), `emitImpact` (6 particles), `emitFleshImpactAccent` (4 particles), `TRIDENT_HIT` (1.0/1.0) + `TRIDENT_IMPACT` (0.9/1.05), `TRIGGER_IMPACT` animation. Exactly once per throw — `flightOver` is set, and the FLYING→RETURNING transition plus `findHitEntity → null` while RETURNING prevent any second hit.

**Impact on a block (E).** No mod override of `onHitBlock` — vanilla arrow grounding physics apply; no Water-specific block VFX/SFX exists (nothing is claimed either). The trail keeps emitting (2 particles / 2 ticks) for the ≤4 grounded FLYING ticks before `beginReturn`.

**Return (F).** Grounded delay 4 ticks; then, if the owner can receive it, `beginReturn()` → RETURNING state, `TRIGGER_RETURN` animation, `TRIDENT_RETURN` (0.8/1.2). Homing is a hardcoded loyalty-III shape (0.95 damp, 0.05×3 accel, 0.015×3 rise) — **unconditional**, because vanilla's own loyalty block never runs (the entity is built on the `(EntityType, Level)` super, so vanilla's `tridentItem` stays a plain trident: the loyalty byte is 0 and `isChanneling()` is always false). The catch is inherited vanilla `tryPickup`/`playerTouch` — the tooltip's "always returns to your hand" is structurally true **[T: 4 lifecycle GameTests]**.

**Passive engine (H).** `PrimordialTridentEvents` sweeps every living entity once per second (server-only, `tickCount % 20 == 7`), skipping anything without a soak key, and calls `onSoakSecond`, which: (1) removes control modifiers when no wielder's stacks survive the 200-tick window; (2) applies −4% movement / −2% attack speed per stack (strongest wielder's count) as transient `MULTIPLY_BASE` modifiers under stable UUIDs — a steady-state no-op, never additive growth; (3) applies drowning DoT at 3+ stacks: 1.0×(1+stacks/10) magic damage/s with a BUBBLE particle on success; (4) rolls the slippery disarm at 5+ stacks: 5%/s, mainhand only, offhand untouched, guarded player/mob drop paths with exactly one dropped copy **[T: 4 GameTests]**.

**Active/cooldown/resource (I/J/K).** There is no resource meter and no ability activation — the *active* is the throw itself (shared platform line). The only cooldown in the kit is the arc's 60-tick read-gate (§14).

**Arc (undocumented → now documented).** On any validated hit (melee or thrown), if the per-target-per-wielder arc marker is absent and `random < 0.15`: 4.0 indirect magic damage attributed to the wielder, 6 ELECTRIC_SPARK particles, `TRIDENT_THUNDER` (0.5/1.6). Not an AoE, no chain, no stun — a single-target zap. **[V/T: GameTest arcCooldownIsAReadGateNotARefresh]**

**Status effects (L).** No vanilla MobEffect is ever applied. "Soaked" is a `WeaponStacks` counter on Forge persistent data; "Wet" is the element system's Water element (which itself carries no MobEffect — its behavior is fire clear + PASS tick).

**Water/rain interaction (N).** Only through inherited vanilla mechanics: Riptide requires water/rain; nothing else in the kit checks water or rain. The trident does not gain power in water.

---

## 7. Trigger Matrix

| Trigger | Entry point | Condition | Gameplay function | Result | VFX | SFX | Cooldown/resource |
|---|---|---|---|---|---|---|---|
| Melee hit | `PrimordialTridentItem.hurtEnemy:189` | server, attacker ServerPlayer, target alive, aspect implemented | `behavior.onHit` | Wet II + 1 soak + arc roll | 4 signature particles (SPLASH for Water) | arc: TRIDENT_THUNDER | arc 60t read-gate |
| Charge (hold) | `onUseTick:165` | server, player using | presentation only | charge accrues | 1 COMMAND mote / 2t | TRIDENT_COMMAND once at 10t | none |
| Charge release | `releaseUsing:79` | charge ≥ 10; riptide only in water/rain | spawn strike entity / riptide spin | throw | DETACH burst (6) on first entity tick | TRIDENT_ATTACK + TRIDENT_DETACH (throw) / vanilla riptide | durability −1 |
| Flight | `TridentStrikeEntity.tick:157` | entity alive | vanilla physics + trail | flight | 2 TRAIL particles / 2t (calmer when RETURNING) | none | none |
| Entity impact | `onHitEntity:257` | FLYING, hurt succeeded | 8.0+bonus, then aspect onHit | damage + Wet II + soak + arc roll | IMPACT 6 + FLESH_ACCENT 4 + TRIGGER_IMPACT anim | TRIDENT_HIT + TRIDENT_IMPACT | arc 60t read-gate |
| Block impact | (inherited vanilla) | (inherited) | grounding | flight ends ≤4t later | — | — | — |
| Flight over | `tick:162` | grounded > 4t, owner reachable | `beginReturn` | RETURNING | — | TRIDENT_RETURN 0.8/1.2 | — |
| Owner gone | `tick:162/175` | owner null/dead/spectator | `endStrike` | 1 ALLOWED-guarded drop + discard | — | — | — |
| Per-second sweep | `PrimordialTridentEvents` (LivingTickEvent) | server, `tickCount%20==7`, soak key present | `onSoakSecond` | control modifiers, DoT ≥3 stacks, slip roll ≥5 stacks | BUBBLE on DoT success | ITEM_FRAME_REMOVE_ITEM on slip | window 200t |
| Wet apply | element system (`WaterBehavior.onApplied`) | any Water element application | clearFire + wet metadata | burning target stops burning | — | — | 100t Wet |

**Unreachable / dead branches (per §6 of the phase spec):**
1. `TridentAspectVfx.emitReassemble` + `REASSEMBLE_PARTICLES` — no caller (reassembly removed Phase 2.9; retained per §22 retention rule, pinned dead by `TridentVfxProfileTest:207`). **[T]**
2. `ModSounds.TRIDENT_REASSEMBLE` + its `sounds.json` entry + subtitle — no gameplay code plays it (same retention rationale; registration pinned by `SoundRegistryIntegrityTest:67`). **[T]**
3. Lang key `item.duality.primordial_trident.hint` — referenced by no code or test; never rendered. Dead data, redundant with the shared active line ("Charge and hurl…"). **[V]**
4. Vanilla `ThrownTrident` loyalty return/drop block (`i > 0`) — structurally unreachable (loyalty byte always 0); superseded by the entity's own RETURNING state machine. **[V]**
5. Vanilla Channeling block — structurally unreachable (`isChanneling()` reads the untouched plain-`tridentItem`; no LightningBolt can ever spawn) — by design and pinned. **[V/T]**

---

## 8. Gameplay State/Flow

Held (selected) → DORMANT mote every 60t. Charge (≥1t) → COMMAND beat; at 10t the wake sound. Release → entity spawned (survival: hand empties; creative: kept) → FLYING (SPIN anim + trail) → impact (entity: damage + aspect + IMPACT beat; block: grounding) → grounded >4t → RETURNING (homing at loyalty-III shape) → vanilla catch (exactly one stack home) | full inventory: homing continues indefinitely without duplication or drop | owner gone: exactly one drop + discard. In parallel, every soaked target is swept once per second for control/DoT/slip; stacks decay only by the 200-tick window lapse (no stack is ever removed early). **[V; lifecycle branches T: 4 GameTests]**

---

## 9. Tooltip Truth Matrix

Tideborn's rendered lines, classified [V] verified / [P] partially true / [U] undocumented implemented behavior / [F] false / [N] non-gameplay:

| Line | Text | Verdict |
|---|---|---|
| Name | "Tideborn Trident" | **[V]** |
| Tagline | "Primordial Trident · Water Aspect" | **[V]** |
| Passive | "every strike drenches the foe with Soaked" | **[V]** — every *validated* hit (hurt-succeeded) adds a stack |
| Passive | "Stacks slow them" | **[V]** — −4% move / −2% attack speed per stack |
| Passive | "drown them from within" | **[V]** — 1.0×(1+stacks/10) magic/s at 3+ |
| Passive | "can wash the weapon from their grip" | **[V]** — 5%/s mainhand slip at 5+, offhand never |
| Passive | *(was absent)* the electric arc | **[U] → FIXED** — 15%/hit, 4.0 magic, 60t read-gate; now documented ("Struck foes may also be jolted by a crackling electric arc.") |
| Active | "Charge and hurl the trident; it strikes as its own body and always returns to your hand." | **[P→V]** — true; the sole nuance is that an unreachable owner (dead/disconnected mid-flight) gets a dropped copy instead of a handoff, which is vanilla-loyalty behavior and still no loss |
| Lore | flavor quote | **[N]** |
| *(not claimed)* Wet II / fire clear | not in tooltip | **[U] minor, left undocumented** — "drenches" covers it in prose; numbers stay out per the established style |

No false statement exists in the rendered tooltip. **[V]**

---

## 10. VFX Audit

All emissions are server-side `ServerLevel.sendParticles` — no client `addParticle` anywhere in the item, entity, or VFX class (pinned). **[T: TridentVfxProfileTest.vfxIsServerAuthoritativeSingleEmission]**

| Beat | Particle(s) | Count | Trigger | Water-specific? |
|---|---|---|---|---|
| DORMANT | tinted core mote (accentColor dust) | 1 / 60t | held selected stack | tint 0x3FD8FF |
| COMMAND | tinted core mote | 1 / 2t | charging | tint |
| DETACH | core + SPLASH signature | 6 | first entity tick | SPLASH is Water's signature |
| TRAIL | core + SPLASH | 2 / 2t | flight (calmer returning) | SPLASH |
| IMPACT | core + SPLASH | 6 | validated entity hit | SPLASH |
| FLESH accent | signature particle | 4 | entity hit | SPLASH |
| Melee accent | signature particle | 4 | validated melee hit | SPLASH |
| DoT success | BUBBLE | 1 | drown tick that dealt damage | water-flavored vanilla particle |
| Arc | ELECTRIC_SPARK | 6 | arc proc | arc's own identity (electric), intentionally not the water signature |
| REASSEMBLE | (core) | 6 | **dead — no caller** | — |

Every budget is bounded and every cadence throttled (pinned). **[T]** Signature routing is table-driven by aspect id (`WATER → ParticleTypes.SPLASH`), never hardcoded at call sites — the melee accent explicitly routes through `signatureFor(aspect)` with a comment recording the old Water-leak bug. Unknown/null aspects degrade to the WATER signature, never null/crash. **[T]** No emission can obscure the view: max simultaneous per-entity-event is 10 (IMPACT+FLESH), one-shot. No VFX wiring defect found; nothing was changed. **[V]**

---

## 11. SFX Audit

| Beat | Event | Vol/Pitch | Wired at | Registered / subtitle |
|---|---|---|---|---|
| Charge wake | `duality:trident_command` | 0.7/1.0 | `onUseTick` at charge==10 | sounds.json + subtitle ✅ |
| Throw | `duality:trident_attack` + `trident_detach` | 1.0/1.0 + 0.5/1.1 | `releaseUsing` | ✅/✅ |
| Entity impact | vanilla `TRIDENT_HIT` + `duality:trident_impact` | 1.0/1.0 + 0.9/1.05 | `onHitEntity` (own implementation; no `super.onHitEntity`, so HIT plays exactly once) | ✅ |
| Return | `duality:trident_return` | 0.8/1.2 | `beginReturn` | ✅ |
| Arc | vanilla `TRIDENT_THUNDER` | 0.5/1.6 | `waterArc` | — (vanilla, no subtitle needed) |
| Slip | vanilla `ITEM_FRAME_REMOVE_ITEM` | — | `slipMainhand` | — |
| Riptide | vanilla riptide 1/2/3 | 1.0/1.0 | `releaseUsing` | — |
| Reassemble | `duality:trident_reassemble` | — | **dead — no caller** | ✅ registered + subtitle (retained) |

Key non-duplication proofs: the vanilla `TRIDENT_THROW` is replaced by the composed ATTACK event **[T]**; vanilla's own return sound (volume 10) lives inside the loyalty block that is structurally inert (loyalty byte 0), so RETURN plays exactly once **[V]**; `playLocal` uses `playSound(null, …)` — one server-side broadcast, replicated by the engine, never doubled by a client-side twin **[V]**. Block-hit vs entity-hit are distinct (entity-only IMPACT layer; block hits are silent except vanilla grounding). No wrong-ID, no missing registration, no wrong-aspect routing, no spam (one-shots or throttled). **No SFX defect found; nothing changed.**

---

## 12. Server Authority Audit

Every gameplay decision is server-side: `onHit`/`onSoakSecond` are only ever called from server contexts (`hurtEnemy` guarded `!isClientSide && attacker instanceof ServerPlayer`; `TridentStrikeEntity.onHitEntity` inside the server hurt path; the sweep is an explicit `!level.isClientSide` event handler). The client classes (`trident/client/*`) contain zero gameplay calls — grep for hurt/damage/addParticle/playSound/Effect across all five client files returns nothing. **[V]** Particles/sounds are broadcast server-side (single emission). Synched data (STATE, ASPECT_ID) drives only client *animation state*, never damage or effects. The one client-derived behavior — GeckoLib one-shot triggers — is fired server-side (`triggerAnim` in `tick`/`onHitEntity`). **No client-authoritative gameplay found.**

---

## 13. Projectile/Impact Audit

- **Damage:** melee 9.0 (vanilla attributes inherited, verified against the official-mapped vanilla source); throw 8.0F + enchant bonus. No double damage: aspect effects ride the same hurt, once; arc is a separate deliberate hit with its own source. **[V/T]**
- **Duplication/loss:** creative keeps the stack, entity CREATIVE_ONLY, catch mints nothing; survival 1→0→1; owner-gone drops exactly one ALLOWED-guarded copy; full inventory keeps the entity homing without minting or dropping; `getPickupItem` returns `tridentStack.copy()`. All pinned by GameTests. **[T]**
- **Stuck/repeat impact:** `flightOver` set on any hit; `findHitEntity` returns null while RETURNING; grounded-return delay 4 ticks. No repeated-impact path. **[V]**
- **Channeling:** structurally inert (no LightningBolt can ever spawn — by design, pinned). **[V/T]**
- **Loyalty:** the enchant grants no extra return speed — return is unconditional loyalty-III homing. Matches the "always returns" promise; the enchant is simply redundant. **[V]**
- **NBT/unloaded chunks:** stack, state, aspect, flightOver persisted; old REASSEMBLING saves clamp to RETURNING. **[V]**
- **Null assumptions:** owner null-checked throughout (`ownerCanReceiveReturn`, `ownerEntity == null ? this : ownerEntity`); behavior null-checked per aspect; zombie lacking ATTACK_SPEED simply skips the attack slow (null-guarded). **[V]**

---

## 14. Cooldown/Resource Audit

The kit's only cooldown is the arc's: a `WeaponStacks` marker (`duality_water_arc`, 60 ticks, per target per wielder). It is a **read-gate, not a refresh** — hits inside the window do not extend it, so the arc can fire again exactly at lapse; a refresh-gate bug would pin it open forever. This is GameTest-pinned and the code carries a comment explaining the refresh problem it avoids. **[T: arcCooldownIsAReadGateNotARefresh]**

Soak is not a resource: cap 10, window 200 ticks (refreshed even at cap — sustained pressure keeps the counter alive), per-wielder per-target. There is no charge meter, no mana, no active-ability cooldown. No cooldown bypass exists: the arc gate is checked before the roll; the sweep is once-per-second by `tickCount % 20 == 7`. **[V]**

---

## 15. Edge Cases

- **Invulnerability frames:** the arc and the DoT are secondary same-tick hurts and can be swallowed by vanilla i-frames after a primary hit — known, documented in the GameTest comments (the drowning test pre-seeds the arc gate closed for exactly this reason). Vanilla-consistent, not a defect. **[V/T]**
- **Enderman target:** early return skips enchant post-effects and aspect effects (vanilla parity) but the hit sound still plays. **[V]**
- **Burning target:** every validated hit extinguishes the target (WaterBehavior fire clear) — element-system design, water-flavored, intended. **[D/V]**
- **Mob-wielded trident:** no passive (hurtEnemy requires a ServerPlayer attacker). **[V]**
- **Multiple wielders:** stacks are per-wielder; the *strongest* wielder's count drives the control modifiers; all owners lapsing removes them. **[V/T]**
- **Spectator/dead/disconnected owner:** endStrike drops exactly one item (survival). **[T]**
- **Old-save entities:** REASSEMBLING clamp. **[V]**
- **isPickable false:** the flying weapon cannot be attacked out of the air and does not block player clicks. **[V]**

No correctness defect requiring a code fix was found in this section.

---

## 16. Test Coverage Audit

| Suite | What it actually proves |
|---|---|
| `TridentAspectRegistryTest` (5) | Real: registry order, id/item-id/display-key derivation, get() both shapes + rejection, implemented-gating, all nine Water design constants. |
| `TridentGameTests` (12) | Real behavior, real level/entities: soak cap/per-wielder, bounded transient modifiers + expiry, DoT threshold, arc read-gate, mainhand-only disarm with exactly one drop, survival/creative/full-inventory/owner-gone throw lifecycle. **[D: 12/12 as of Phase 2.16; not run this phase]** |
| `TridentVfxProfileTest` (9) | Split honestly: headless-real (signature table, rgb math, budgets) + source-text pins for the bootstrap-blocked wiring (item/entity call forms), with the technique and its rationale documented in the suite javadoc. |
| `TridentPresentationTest` (11) | Lang JSON data (names/taglines/distinctness/renderable keys) + source-pinned gating; now also locks the arc documentation. |
| `TridentWholeThrowTest` (10) | Throw/catch/return wiring (source-pinned) + geo/animation asset structure; the GeckoLib verb→clip registration contract. |
| `TridentAssetIntegrityTest` (~15) | Exported asset structure (geo rig, animations, textures, model JSONs). |

Coverage gaps (documented, not filled — §11 rule against count-padding): the *live* behavior half rests on the 12 GameTests, not re-run this phase; the arc's actual 15% roll and 4.0 damage are exercised only indirectly (the drowning test pins the gate, not the proc) — an acceptable gap for a random proc whose damage path is the same `hurt` the DoT test exercises.

---

## 17. False-Confidence Test Audit

1. `SoundRegistryIntegrityTest:67` lists `trident_reassemble` among registered events — it pins registry↔sounds.json *consistency*, which holds, but a reader might infer the beat is reachable. It is not (Phase 2.9 removed the caller; retention rule §22). Not harmful (it tests exactly what it claims), but noted so the dead registration is never mistaken for live wiring.
2. `TridentVfxProfileTest:149` bounds `REASSEMBLE_PARTICLES` — bounding a dead constant. Harmless and retention-consistent; same note as above.
3. The source-text pin technique (string-matching the item/entity sources) proves *presence of wiring*, not behavior. This is not false confidence here because the suites say so explicitly and the behavior half is covered by GameTests; it would become false confidence only if the GameTests were ever dropped.
4. `TridentPresentationTest.waterPassiveIsTruthful` pre-2.17 was one keyword assertion ("Soaked") — it passed while a whole implemented mechanic (the arc) went undocumented. This was a genuine false-confidence gap in *truthfulness coverage*; fixed this phase by extending the assertion to require the arc mention.

No test was added merely to increase count.

---

## 18. Findings

| # | Finding | Class | Action |
|---|---|---|---|
| F-1 | Water arc (15%/hit, 4.0 indirect magic, 60t read-gate, ELECTRIC_SPARK + TRIDENT_THUNDER) implemented but absent from the tooltip passive | **CASE B** — tooltip incomplete | FIXED: one truthful clause appended to `item.duality.water_trident.passive` + regression assertion |
| F-2 | Lang key `item.duality.primordial_trident.hint` referenced by nothing — dead data, redundant with the shared active line | CASE A (no player-facing effect) | Documented; not deleted (smallest-change rule; retention convention) |
| F-3 | `trident_reassemble` sound + `emitReassemble`/`REASSEMBLE_PARTICLES` retained dead (Phase 2.9 removed the beat; §22 retention rule, pinned by tests) | CASE A — intentional retention | Documented |
| F-4 | Channeling enchant fully inert on the trident (by design — no LightningBolt ever, pinned); Loyalty enchant redundant (return is unconditional loyalty-III) | CASE A — design decisions, tooltip makes no contrary claim | Documented (§24) |
| F-5 | Arc and DoT secondary hurts can be swallowed by vanilla i-frames on the same tick as a primary hit | Vanilla-consistent behavior, documented in tests | Documented (§15) |
| F-6 | Everything else audited — lifecycle, server authority, VFX/SFX wiring, cooldown gate, tooltip truth — **no defect** | CASE A | None |

No CASE C (wiring bug) and no CASE D (missing feature) was found: nothing in the tooltip or design docs promises Tideborn behavior that is absent.

---

## 19. Root Causes

**F-1 (the only fixed finding).**
- **ROOT CAUSE:** Phase 2.8 authored the passive line before the arc shipped (or the arc was added without revisiting the tooltip); the truthfulness test only checked for the word "Soaked", so the gap survived.
- **EVIDENCE:** `WaterTridentAspectBehavior.waterArc` (live code, GameTest-pinned gate) vs the pre-fix lang line (no arc mention) vs the one-keyword test assertion.
- **IMPACT:** Players could not know a meaningful part of the weapon's DPS identity existed — a truthfulness defect in a project whose presentation contract is "the tooltip never lies."
- **MINIMAL FIX:** One clause in one lang value; one assertion in the existing truthfulness test. No code, no numbers, no style change.
- **REGRESSION TEST:** `TridentPresentationTest.waterPassiveIsTruthful` now fails if the arc mention is removed again.

---

## 20. Changes Made

1. `src/main/resources/assets/duality/lang/en_us.json` — `item.duality.water_trident.passive` gains: "Struck foes may also be jolted by a crackling electric arc." (one line, truthful to `waterArc`: 15% proc, 4.0 magic, no AoE/stun claimed).
2. `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` — `waterPassiveIsTruthful` extended with the arc-documentation assertion (+ DisplayName updated).

No gameplay code, no VFX/SFX code, no shared architecture, no assets outside the one lang value were touched. The model/presentation pipeline remains untouched and PRODUCTION LOCKED.

---

## 21. Regression Tests

- Extended: `waterPassiveIsTruthful` (arc mention required).
- Verified still green and load-bearing around the change: `onlyImplementedAspectsAdvertiseAPassive`, `everyRenderedKeyResolves`, `waterDesignConstants` (arc constants), `arcCooldownIsAReadGateNotARefresh` [D — not run this phase], `strikeEntityDrivesTheFlightVocabulary`, `commandAndAttackSoundsAreWired`, `vfxIsServerAuthoritativeSingleEmission`.

---

## 22. Test Results

`./gradlew test` (no launch tasks): **BUILD SUCCESSFUL — 1475 tests, 0 failed, 19 skipped** (aggregated from `build/test-results/test/TEST-*.xml`), identical to the Phase 2.14/2.15/2.16 baseline. The 19 skips are the known bootstrap-seam/jar-conditional skips, not new. GameTests: NOT RUN this phase (launch prohibition) — last known 12/12 (Phase 2.16).

---

## 23. Unverified Claims

All runtime-only claims, labeled **[U] UNVERIFIED — LIVE RUNTIME NOT RUN IN THIS PHASE**:
- In-game audible/visible rendering of every VFX beat and SFX layer (wiring is source/test-proven; the *experience* is not).
- GameTests still passing on the current tree (12/12 as of Phase 2.16; no gameplay code changed since, so risk is nil, but it is not re-proven).
- Tooltip rendering in the live client (the lang key resolves and the gating is source-pinned; the rendered frame was not seen).
- The 15% arc proc rate over a live sample (statistical; the gate and constants are pinned).

---

## 24. Deferred Design Questions

1. **Channeling/Loyalty enchant identity:** the trident ignores Channeling entirely and treats Loyalty as redundant (return is already unconditional). If the design ever wants enchant depth here, that is a design decision, not a bug — the tooltip promises nothing contrary.
2. **Dead reassemble artifacts:** if the retention rule is ever lifted, the candidates for removal are the `.hint` lang key, `TRIDENT_REASSEMBLE` + its sounds.json entry/subtitle, and `emitReassemble`/`REASSEMBLE_PARTICLES` (plus the two test pins that reference them).
3. **Arc numbers in the tooltip:** the current style keeps numbers out of the passive line; if the project ever adopts numeric tooltips, the arc's 15%/4.0/3s are the values to publish.

---

## 25. Production Impact

One lang line changed in a tooltip; zero gameplay, architecture, asset-pipeline, or balance impact. The 1475-test suite is green. GameTest behavior is untouched by construction. Safe for the next dev/live run with no special migration. The model pipeline remains PRODUCTION LOCKED.

---

## 26. Git Safety Report

- Working tree: 236 entries (36 M, 1 D, 199 ??) — same shape as the phase-start snapshot; all unrelated dirty work (Warden Dragon, Warden Depths, armor, Codex, networking, registries, sounds, animations, logs, build.gradle, mods.toml, docs) preserved exactly as found. **[V]**
- Phase 2.17's own modifications: `src/main/resources/assets/duality/lang/en_us.json` (one line — note this file was already dirty `M` at baseline; the pre-existing uncommitted delta is untouched, only the passive line added) and `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` (untracked `??` file — the trident source trees were already untracked before this phase).
- No `git reset`, `git clean`, `git checkout`, `git restore`, `git stash`, `git rebase`, `git commit`, or `git push` was run. No branch change. No launch configuration change. No Curios refmap init needed (no dev launch this phase).

---

## 27. Final Verdict

# PASS

Tideborn's gameplay is implemented, server-authoritative, and truthful. The audit found exactly one defect — the undocumented electric arc — and fixed it with the smallest possible truthful change (one tooltip clause + one test assertion), verified against the full unit suite (1475/0/19). Two dead data artifacts and two enchant-interaction design notes are documented, not acted on. No CASE C wiring bug, no CASE D missing feature, no duplication/loss/authority defect anywhere in the Water surface. Live runtime verification was explicitly waived this phase; all runtime claims are labeled as such.
