# Phase 2.23 — Worldshard (Earth) Implementation Report

**Phase:** 2.23 — Primordial Trident fifth-Aspect implementation
**Date:** 2026-09-11
**Final verdict:** **PASS — delivered.**

---

## 1. Selected Aspect

**Worldshard / Earth** (`duality:earth`, item `duality:earth_trident`, display "Worldshard Trident").

## 2. Why it was next (Phase 2.18 §26)

§26's evidence-based risk order lists, after Emberheart (item 1, Phase 2.19), Stormcall (item 2, Phase 2.21) and Frostveil (item 3, Phase 2.22): "**Worldshard / Earth** — forces an explicit resolution of target knockback-resistance semantics and may justify the first bounded impact capability." Tideborn is explicitly not in the queue. Worldshard is therefore the next unfinished Aspect.

## 3. Relevant design requirements (Phase 2.18 §11)

1. Fantasy: weight, stability, impact, grounded force.
2. Combat identity: deliberate control or stagger through **one readable heavy-hit concept**.
3. Passive type: one stability/weight/impact response, not a permanent immobilization system.
4. Active type: optional; only if approved and bounded — **not required**.
5. Hit interaction: armor, knockback, and boss immunity semantics must be decided before mechanics are selected.
8. Explicit exclusions: no block destruction, no permanent roots, no huge shockwave spam, no unavoidable boss displacement.
9. Shared reuse: normal hit/throw/return, ElementAPI, `POOF` signature, bounded impact VFX, shared sound/tooltip framework.
10. Aspect-specific work: resolve that existing Earth Element behavior grants knockback resistance and attack-speed slow to the afflicted target.

**[V] VERIFIED FROM SOURCE** flag on §11: Earth's affliction *protects the target from knockback*, which conflicts with a displacement fantasy — "that semantic decision precedes implementation."

## 4. Forensic findings

- `EarthBehavior` grants the afflicted target **+0.30 knockback resistance** (flat by design, `EARTH_KNOCKBACK_MODIFIER_UUID`) and **−15% × intensity attack speed** ("Heavy Stagger", `EARTH_ATTACK_SPEED_MODIFIER_UUID`), removed cleanly on element removal. Own UUIDs — no collision with Tideborn's soak modifiers.
- `ElementRegistry` Earth: defaultDuration 100 ticks, `REFRESH`, priority 6, status+elemental, LIGHT alignment.
- `WeaponStacks` provides a **player-side** cooldown API — `ready(Player, key, now, cooldownTicks)` / `stamp(Player, key, now)` — built for the six weapons, never yet used by a trident Aspect (all four used per-target counters). An unstamped wielder reads ready, so the first-ever hit can be heavy.
- `TridentAspectVfx` already routes EARTH → `ParticleTypes.POOF`.
- The item, ID, name, and tagline already existed; only binding, `implemented`, and passive/lore were missing.
- Shared validated hit path: `PrimordialTridentItem` (melee, server/player/alive-gated, one `onHit`) and `TridentStrikeEntity` (projectile, one `onHit` inside the successful-damage branch, FLYING-state-only entity acquisition). No new hooks needed.

**§11.5 resolution (the knockback decision):** Worldshard applies **no knockback, no push, no motion change at all**. The heavy strike is direct `indirectMagic` damage on the single struck target — armor semantics identical to every other trident proc (magic damage type, no penetration), boss immunity respected by `hurt()`'s invulnerability frames, and the Earth affliction's own knockback resistance is left to `EarthBehavior` where it belongs. The "bounded impact capability" of §26 is satisfied by the heavy strike's damage+presentation, not by displacement.

## 5. Implementation performed

### New: `src/main/java/com/ember/duality/trident/EarthTridentAspectBehavior.java`

Final singleton implementing only `onHit` (no `soakKey`, no `onSoakSecond`).

**The passive (every validated hit, melee or thrown):** exactly one attributed canonical Earth application —

```java
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.EARTH, EARTH_INTENSITY, EARTH_DURATION_TICKS,
        owner, EARTH_TRIDENT_ABILITY_ID));
```

`EARTH_INTENSITY = 1`, `EARTH_DURATION_TICKS = 100` (registry default), ability ID `duality:primordial_trident_earth`. `EarthBehavior` owns the stagger/anchor semantics; `ReactionManager` owns reactions (Earth pairs include Fire+Earth → Magma, audited in Phase 2.20).

**The heavy strike (§11.2's one readable heavy-hit concept):**

```java
if (WeaponStacks.ready(owner, HEAVY_COOLDOWN_KEY, now, HEAVY_COOLDOWN_TICKS)) {
    WeaponStacks.stamp(owner, HEAVY_COOLDOWN_KEY, now);
    heavyStrike(owner, target);
}
```

- Wielder-cadence gate: key `duality_earth_heavy`, 100-tick (5 s) cooldown stamped on the **wielder**, not the target. The first validated hit after each grounding lands heavy, on whatever it meets — no per-target bookkeeping, nothing stranded, no sweep.
- `heavyStrike` deals 6.0 `indirectMagic(owner, owner)` direct damage; on a successful `hurt` it sends a `POOF` burst (12 particles, the Earth signature) and `ANVIL_LAND` at 0.4f/1.3f. One body, no area, no knockback, no block, no spawned entity.
- Deterministic — no roll anywhere.

## 6. Identity / differentiation analysis

| Aspect | Gate | State | Numbers |
|---|---|---|---|
| Tideborn (arc) | random 15% | per-target 60t cooldown | 4.0 |
| Emberheart | none | stateless | element only |
| Stormcall (discharge) | random 25% | per-target 40t cooldown | 3.0 |
| Frostveil (shatter) | deterministic 3rd hit | per-target stacks (cap 3, 200t window) | 5.0 |
| **Worldshard (heavy strike)** | **deterministic wielder cadence** | **wielder-side stamp, zero target state** | **6.0** |

Worldshard is mechanically distinct on all three axes: it is the only proc gated on the **wielder's own clock** (vs every other Aspect's target-side state), the only one with **zero per-target state**, and the **heaviest single proc at the slowest cadence** (weight is the identity — 6.0 > arc 4.0 > discharge 3.0 > shatter 5.0 single-hit… shatter is 5.0; heavy is 6.0, strictly heavier). Pinned by tests: `earthDesignConstants` asserts HEAVY_DAMAGE exceeds arc and shatter and HEAVY_COOLDOWN exceeds arc cooldown; `heavyStrikeIsWielderCadenceNotTargetState` forbids `WeaponStacks.stacks/add/clear` in the behavior.

## 7. Files changed

| File | Change |
|---|---|
| `src/main/java/com/ember/duality/trident/EarthTridentAspectBehavior.java` | **new** |
| `src/main/java/com/ember/duality/trident/TridentAspect.java` | EARTH → behavior binding added (4 existing bindings untouched) |
| `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java` | EARTH `implemented=true`; JavaDoc (fifth Aspect; four remaining) |
| `src/main/resources/assets/duality/lang/en_us.json` | 2 lines: `earth_trident.passive`, `earth_trident.lore` |
| `src/test/java/com/ember/duality/trident/EarthTridentAspectBehaviorTest.java` | **new** (8 tests) |
| `src/test/java/com/ember/duality/trident/TridentAspectRegistryTest.java` | count 4→5, EARTH branch, `earthDesignConstants` |
| `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` | JavaDoc, `earthPassiveIsTruthful` |

## 8. Runtime behavior changes

- Worldshard Trident hits now: apply Earth I for 100 ticks (EarthBehavior staggers attacks −15% and anchors the target +0.30 knockback resistance); the first hit per 5-second window lands an extra 6.0 magic damage strike with POOF dust and an anvil thunk.
- The other eight Aspects' runtime behavior is byte-identical (verified §14).
- Frostveil/Stormcall/Tideborn/Emberheart untouched.

## 9. Test coverage

`EarthTridentAspectBehaviorTest` (8): singleton/hit-only/constants; exactly one attributed EARTH application; the ready-then-stamp wielder gate verbatim with exactly one strike; **no per-target WeaponStacks calls** (differentiation invariant); determinism (no RNG tokens in code); heavy strike is indirectMagic + POOF with §11 exclusions enforced on comment-stripped code (no knockback/push/`setDeltaMovement`/explosion/AoE/`setBlock`/`LightningBolt`/`addFreshEntity`/`MobEffects`/attributes); no parallel systems; shared dispatch exactly once; returning collision disabled. `earthPassiveIsTruthful`: must claim Earth, deterministic application, the EarthBehavior-owned stagger, the heavy strike, the grounding cadence, elemental reactions; must not claim knockback/launch/shockwave/area/terrain/chance/random/root/explosion/stack/shatter/arc/discharge.

## 10. Focused test result

`com.ember.duality.trident.*` — **97 tests, 0 failures** (89 from Phase 2.22 + 8 new; one compile fix in-test: missing `assertTrue` import in the registry test — test-only, no production change).

## 11. Full suite result

`./gradlew --no-daemon --console=plain --rerun-tasks test` — **BUILD SUCCESSFUL (1m 41s); 205 suites, 1,512 tests, 0 failures, 0 errors, 19 skipped** (Phase 2.22 baseline 204/1,502 + the new suite (+8) and one test each in registry/presentation (+2)).

## 12. Build result

`./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (23s).

## 13. git diff --check result

**Clean** (exit 0; only pre-existing LF/CRLF warnings on unrelated dirty files).

## 14. Protected-surface verification (SHA-256)

All UNCHANGED: `FireTridentAspectBehavior` (Emberheart), `WaterTridentAspectBehavior` (Tideborn, LOCKED), `LightningTridentAspectBehavior` (Stormcall, vs Phase 2.21 baseline), `IceTridentAspectBehavior` (Frostveil, vs Phase 2.22 baseline `361d46ae…0708`), `PrimordialTridentItem`, `TridentStrikeEntity`, `TridentAspectVfx`, `ModNetwork`, production `primordial_trident.geo.json` and `.animation.json`.

## 15. Unrelated dirty-work verification

No `reset`/`checkout`/`clean`/`stash`/`restore`/commit/push. The extensive pre-existing dirty tree (armor, warden dragon, codex, logs, build.gradle, etc.) is untouched. Phase 2.23 changes are confined to the seven files in §7; the lang diff's other trident lines are pre-existing Phase 2.8–2.22 uncommitted work.

## 16. LIVE-WORLD VERIFICATION status

**Not performed.** No Minecraft client/server was launched, per standing instruction. All claims above are source-contract and suite verified only; nothing was verified in a live world.

## 17. UNVERIFIED items

- The heavy strike's feel (6.0 every 5 s, ANVIL_LAND at 0.4f/1.3f) and the Earth stagger's in-combat read are source-contract verified only.
- Earth reaction pairings (e.g., Fire+Earth → Magma, Phase 2.20's 4.0 direct damage) were not exercised with a Worldshard-specific scenario; the reaction suites ran green in the full suite, but only the application entering the canonical pipeline is pinned here.
- The wielder-stamp's persistence across save/reload relies on `WeaponStacks`' player persistent-data semantics (own coverage exists); no Worldshard-specific persistence case was added.
- Tooltip rendering of the two new lang lines verified by JSON presence + gating logic, not visually.

## 18. DEFERRED items

- No Aspect-specific active (§11.4 permits passive-only; the shared charge/throw/return remains the active).
- No knockback/displacement, shockwave, AoE, block impact, or terrain capability — excluded by §11.8; the "bounded impact capability" of §26 is satisfied by the single-target heavy strike and requires no projectile-impact hook (§11.6: no hook added).
- Boss-displacement semantics — moot by the no-displacement resolution; nothing to implement.

## 19. Final verdict

**PASS.** Worldshard is the fifth fully implemented Aspect: one canonical attributed Earth application per validated hit (EarthBehavior owns stagger/anchor semantics, ReactionManager owns reactions) plus a deterministic wielder-cadence heavy strike — 6.0 direct magic damage on the first hit after each 100-tick grounding, POOF presentation, zero per-target state, and no displacement, area, or world interaction. Focused suite (97 tests), full deterministic suite (205/1,512/0/19), build, `git diff --check`, and all protected-surface hashes are green. Tideborn, Emberheart, Stormcall, Frostveil, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched.
