# Phase 2.26 — Verdant (Nature) Implementation Report

**Phase:** 2.26 — Primordial Trident eighth-Aspect implementation
**Date:** 2026-09-11
**Final verdict:** **PASS — delivered.**

---

## 1. Selected Aspect

**Verdant / Nature** (`duality:nature`, item `duality:nature_trident`, display "Verdant Trident").

## 2. Why it was next (Phase 2.18 §26)

§26's evidence-based risk order, after Emberheart (Phase 2.19), Stormcall (2.21), Frostveil (2.22), Worldshard (2.23), Voidreaver (2.24) and Dawnpiercer (2.25): "**Verdant / Nature** — player-heal versus non-player-control behavior makes target semantics and support design more divergent." Those prerequisites now exist: the friend/foe separation pattern is proven (Dawnpiercer's player exclusion), the canonical element pipeline and WeaponStacks conventions are established across six Aspects, and the divergent target semantics this Aspect must resolve are decidable from authoritative source (§4).

## 3. Relevant design requirements (Phase 2.18 §14)

1. Fantasy: living persistence, binding growth, measured sustain.
2. Combat identity: one entangle/seed/mark or sustain concept; target semantics explicit.
3. Passive type: one bounded living mark, restraint, or sustain response.
4. Active type: optional; avoid summon systems.
5. Hit interaction: distinguish hostile damage targets from allied/player support before applying existing Nature behavior.
6. Projectile interaction: a validated impact can place the state; autonomous growth scans are unnecessary.
7. Environmental interaction: cosmetic flora particles only; no crop/tree/block growth or terrain grief.
8. Explicit exclusions: unbounded summons, block-growth mutation, **accidental hostile healing**, and multi-system passive bloat.
9. Shared reuse: ElementAPI, namespaced state utilities, normal lifecycle, `HAPPY_VILLAGER` signature, shared tooltip/presentation tests.
10. Aspect-specific work: ally/hostile rules, heal/control choice, boss policy, expiry, and target-correctness tests.

**[V] VERIFIED FROM SOURCE** flag on §14: "Current Nature Element behavior heals player targets and controls non-player targets; executable source does not perform the old class-comment's claimed hostile periodic damage."

## 4. Forensic findings

- `NatureBehavior` confirmed exactly as flagged: on tick it **heals PLAYER targets** (`natureHealAmount` config, default 1.0, scaled by intensity, every `natureTickInterval` ticks, config default 40) and applies a **transient −10%×intensity movement-speed entangle** to non-player targets; the source explicitly states "Nature is normally NON-DAMAGING: no periodic damage to entities/villagers/animals from state alone." The old class-comment's claimed hostile periodic damage does not exist in executable source.
- `ElementRegistry` Nature: defaultDuration 100 ticks, maxIntensity 10, `REFRESH`, priority 3, support+elemental tags, LIGHT alignment.
- `TridentAspectVfx` already routes NATURE → `ParticleTypes.HAPPY_VILLAGER` (§14.9's signature).
- The item, ID, name, tagline, accent `0x5ACB54`, and element binding already existed; only the behavior, binding, `implemented`, and passive/lore were missing.
- Shared validated hit path unchanged (one melee `onHit`, one projectile `onHit` inside the successful-damage branch, FLYING-only entity acquisition).
- A Nature reaction product exists in the reaction system (`BloomCore`), reachable only through the canonical application event — not the Aspect's concern.

**Design resolutions (§14.10):**
- **Friend/foe policy (§14.5 + §14.8's named trap):** a struck PLAYER receives nothing from the passive — an explicit early return before any application. Applying Nature to a player would trigger `NatureBehavior`'s heal — **healing the person you just hit** is the design's named "accidental hostile healing" trap. No sustain is drawn from striking players either: the regrowth answers only monsters. The trident's ordinary damage still applies; no target-validation is bypassed (the exclusion withholds effects, never extends them).
- **Heal/control choice (§14.10):** control stays wholly with the element — `NatureBehavior`'s entangle slow is the restraint the affliction already owns; the Aspect adds no slow, no periodic damage, no growth scan (§14.6). The heal choice is the Aspect's own — and it lands on the **WIELDER**.
- **Boss policy:** unchanged. The entangle is the element's soft control (a transient movement modifier, subject to the element's own refresh/expiry); the regrowth is wielder-side and touches no boss rules.
- **Measured sustain bounded (§14.3):** the regrowth is 1.0 health per validated monster hit, and only what is missing — the guard stops at full health, so the payoff is bounded by the wielder's wounds and the rate they land hits. No stacks, no expiry needed, no state.

## 5. Implementation performed

### New: `src/main/java/com/ember/duality/trident/NatureTridentAspectBehavior.java`

Final singleton implementing only `onHit` (no `soakKey`, no `onSoakSecond`). **Stateless** — no `WeaponStacks`, no RNG, no state read.

```java
if (target instanceof Player) {
    return;
}
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.NATURE, NATURE_INTENSITY, NATURE_DURATION_TICKS,
        owner, NATURE_TRIDENT_ABILITY_ID));
regrowth(owner);
```

- `NATURE_INTENSITY = 1`, `NATURE_DURATION_TICKS = 100` (registry default), ability ID `duality:primordial_trident_nature`.
- `regrowth`: early return at full health, then `owner.heal(REGROWTH_HEAL)` (1.0f) with a 6-particle `HAPPY_VILLAGER` bloom on the wielder (the Nature signature, §14.9) and one restrained `AZALEA_LEAVES_PLACE` at 0.5f/1.4f. One body — no target heal, no damage instance, no area, nothing spawned, nothing grown in the world (§14.7).

### Wiring
- `TridentAspect.java`: NATURE → `NatureTridentAspectBehavior.INSTANCE` binding added (7 existing bindings untouched).
- `TridentAspectRegistry.java`: NATURE `implemented=true` (8 of 9); JavaDoc updated ("second through eighth… the remaining entry is architecture-ready only" — Wind alone remains).
- `en_us.json`: 2 lines — `nature_trident.passive` ("Living Regrowth — every successful strike entangles a monster with Nature, able to spark elemental reactions, and returns a sliver of health to you. Only your wounds set the limit.") and `nature_trident.lore`.

## 6. Identity / differentiation analysis

| Aspect | Gate | State | Payoff lands on |
|---|---|---|---|
| Tideborn (arc) | random 15% | per-target 60t cooldown | target (4.0 spike) |
| Emberheart | none | stateless | target (element only) |
| Stormcall (discharge) | random 25% | per-target 40t cooldown | target (3.0 spike) |
| Frostveil (shatter) | deterministic 3rd hit | per-target stacks, consumed | target (5.0 spike) |
| Worldshard (heavy) | deterministic wielder 100t cadence | wielder-side stamp | target (6.0 spike) |
| Voidreaver (tithe) | deterministic ramp | per-target brand, never consumed | target (0.5×brand) |
| Dawnpiercer (verdict) | target category + carried state | none — state read | target (3.0 conditional) |
| **Verdant (regrowth)** | **friend/foe split only** | **none** | **the WIELDER (1.0 sustain)** |

Verdant is the only Aspect whose payoff lands on the **owner** rather than the target — measured sustain rather than pressure. Its gate is the friend/foe split alone (no roll, no stack ladder, no wielder cadence, and no target-state read — the last is what separates it from Dawnpiercer, the other stateless player-excluding Aspect); and it adds **no damage instance of its own** (no `hurt(` call), unlike every proc-bearing Aspect. Pinned by tests: stateless (no `WeaponStacks` at all), deterministic (no RNG tokens), no state read (no `ElementAPI.hasElement`), `owner.heal(` only — `target.heal(` and `target.hurt(` both forbidden — and the player-exclusion-first ordering before both the application and the regrowth call.

## 7. Files changed

| File | Change |
|---|---|
| `src/main/java/com/ember/duality/trident/NatureTridentAspectBehavior.java` | **new** |
| `src/main/java/com/ember/duality/trident/TridentAspect.java` | NATURE → behavior binding added |
| `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java` | NATURE `implemented=true`; JavaDoc |
| `src/main/resources/assets/duality/lang/en_us.json` | 2 lines: `nature_trident.passive`, `nature_trident.lore` |
| `src/test/java/com/ember/duality/trident/NatureTridentAspectBehaviorTest.java` | **new** (8 tests) |
| `src/test/java/com/ember/duality/trident/TridentAspectRegistryTest.java` | count 7→8, NATURE branch, `natureDesignConstants` |
| `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` | JavaDoc, `naturePassiveIsTruthful` |

## 8. Runtime behavior changes

- Verdant Trident hits now: apply Nature I for 100 ticks to non-player targets (NatureBehavior entangles them with a −10% movement modifier and heals nothing — Nature is non-damaging by design; the reaction system may resolve a Nature pairing such as Bloom via the application event); a struck player receives no passive effect and grants the wielder no sustain; every validated monster strike returns 1.0 health to the wielder while wounded, with a `HAPPY_VILLAGER` bloom and azalea-leaf sound.
- The other eight Aspects' runtime behavior is byte-identical (verified §14).

## 9. Test coverage

`NatureTridentAspectBehaviorTest` (8): singleton/hit-only/constants; **friend/foe separation as an explicit early return ordered before the element application** (the heal-your-enemy trap) **and before the regrowth call** (no sustain from striking players); exactly one attributed NATURE application; **the regrowth heals the WIELDER only** — full-health early-return guard present, `target.heal(` forbidden, `target.hurt(` forbidden (no damage instance — not a reskinned verdict/arc/shatter); `HAPPY_VILLAGER` + `AZALEA_LEAVES_PLACE` presentation; stateless + deterministic + non-duplicating on comment-stripped code (no `WeaponStacks`, no RNG, no `ElementAPI.hasElement` — no state read, no `MobEffects`/`removeEffect`/`setHealth`/`setInvulnerable`/`Attributes.`/`AttributeModifier`/`MOVEMENT_SPEED` — the entangle belongs to NatureBehavior — no authority/storage/manager tokens, no AoE/blocks/LightningBolt forms/summons); shared dispatch exactly once; returning collision disabled. `naturePassiveIsTruthful`: must claim Nature, deterministic monster-scoped application, entangle, elemental reactions, wielder-directed health, and the wounds-set-the-limit cap; must not claim chance/random/area/nearby/stack/brand/arc/shatter/discharge/heavy/verdict/smite/undead/poison/wither/cleanse/protect/invulnerability/summon/crop/tree/bonus damage/target healing.

## 10. Focused test result

`com.ember.duality.trident.*` — **13 suites, 131 tests, 0 failures, 0 errors, first try** (Phase 2.25's 121 + the new 8-test suite + 1 each in registry and presentation).

## 11. Full suite result

`./gradlew --no-daemon --console=plain --rerun-tasks test` — **BUILD SUCCESSFUL (1m 27s); 208 suites, 1,542 tests, 0 failures, 0 errors, 19 skipped** (Phase 2.25 baseline 207/1,532 + 8 new suite tests + 1 registry + 1 presentation = +10).

## 12. Build result

`./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (22s).

## 13. git diff --check result

**Clean** (exit 0; only the standing CRLF warnings on the pre-existing dirty tree).

## 14. Protected-surface verification (SHA-256)

All UNCHANGED vs the Phase 2.25 baselines: `WaterTridentAspectBehavior` (Tideborn, LOCKED) `0a2dfa6c…ec829`, `FireTridentAspectBehavior` (Emberheart) `9c15356b…8844`, `LightningTridentAspectBehavior` (Stormcall) `5af0b6eb…8531`, `IceTridentAspectBehavior` (Frostveil) `361d46ae…0708`, `EarthTridentAspectBehavior` (Worldshard) `d34b5db5…a7d5`, `DarknessTridentAspectBehavior` (Voidreaver) `580ac760…0a21`, `LightTridentAspectBehavior` (Dawnpiercer) `7b551d63…0013`, `PrimordialTridentItem` `12b26079…16f6`, `TridentStrikeEntity` `038bdfbf…b931`, `TridentAspectVfx` `e7ad6b64…201f`, `ModNetwork` `ff2cd548…38b5`, production `primordial_trident.geo.json` `c1807d44…8fcc` and `.animation.json` `f6f4a7aa…1efd`. New baseline captured for the next phase: `NatureTridentAspectBehavior` `bf9879b7…e42d2`.

## 15. Unrelated dirty-work verification

No `reset`/`checkout`/`clean`/`stash`/`restore`/commit/push. The pre-existing dirty tree is untouched. The whole trident package remains uncommitted pre-existing work (Phases 2.8–2.25); Phase 2.26's delta is confined to the seven files in §7 — the lang diff's other trident lines are the standing uncommitted set.

## 16. LIVE-WORLD VERIFICATION status

**Not performed.** No Minecraft client/server was launched. All claims are source-contract and suite verified only.

## 17. UNVERIFIED items

- The regrowth's feel (1.0 per hit, `AZALEA_LEAVES_PLACE` at 0.5f/1.4f) and its effective sustain rate in real combat are source-contract verified only.
- The runtime outcome of a Nature application on a target already carrying another element (e.g., a Bloom reaction) is the reaction system's and was not exercised with a Verdant-specific scenario; the Aspect publishes only the one canonical application.
- The player-exclusion's PvP feel (a struck player takes only the trident's ordinary damage, grants no sustain) is untested in a live world.
- Tooltip rendering of the two new lang lines verified by JSON presence + gating logic, not visually.

## 18. DEFERRED items

- No Aspect-specific active (§14.4 permits passive-only pending finalized input; the shared charge/throw/return remains the active).
- No seed/mark concept — §14.2 allows the sustain identity; a seed state would require new WeaponStacks state the design has not finalized.
- No ally-support path (healing/benefiting players other than the wielder) — §14.10's "ally/hostile rules" are satisfied conservatively by exclusion; an ally-benefiting expression would require an input/targeting path the design has not finalized.
- No environmental flora beyond the cosmetic `HAPPY_VILLAGER` signature (§14.7 exclusion — no crop/tree/block growth).

## 19. Final verdict

**PASS.** Verdant is the eighth fully implemented Aspect: friend/foe separation first (a struck player is healed by nothing — `NatureBehavior`'s player heal is the design's named accidental-hostile-healing trap, avoided by an explicit early return), one canonical attributed Nature application per validated non-player hit (NatureBehavior owns the entangle restraint, the reaction system owns reactions), and the Aspect's own measured sustain — 1.0 health returned to the **wielder** per validated monster strike, only what is missing, the only Aspect whose payoff lands on the owner. Stateless, deterministic, nothing duplicated, no damage instance of its own. Focused suite (13 suites/131 tests), full deterministic suite (208/1,542/0/0/19), build, `git diff --check`, and all protected-surface hashes are green. Tideborn, Emberheart, Stormcall, Frostveil, Worldshard, Voidreaver, Dawnpiercer, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched. Only **Skydancer / Wind** remains.
