# Phase 2.27 — Skydancer (Wind) Implementation Report — Final Aspect

**Phase:** 2.27 — Primordial Trident ninth and final Aspect implementation
**Date:** 2026-09-11
**Final verdict:** **PASS — delivered. All nine Aspects are now wired and truthful.**

---

## 1. Selected Aspect

**Skydancer / Wind** (`duality:wind`, item `duality:wind_trident`, display "Skydancer Trident") — the ninth and final Aspect; §26's queue is now empty.

## 2. Why it was next (Phase 2.18 §26)

§26's evidence-based risk order, closing after Emberheart (2.19), Stormcall (2.21), Frostveil (2.22), Worldshard (2.23), Voidreaver (2.24), Dawnpiercer (2.25) and Verdant (2.26): "**Skydancer / Wind** — owner mobility, server motion, collision/fall safety, and Riptide overlap make it the highest-risk design." It was held for last precisely because those risks demanded the conventions the eight prior Aspects established: the shared validated hit path, the canonical element pipeline, and the uniform friend/foe separation pattern — all now proven, and each of §17's risk areas resolvable from authoritative source (§4) without touching the highest-risk surface (owner movement, §17.4) at all.

## 3. Relevant design requirements (Phase 2.18 §17)

1. Fantasy: flow, spacing, redirection, controlled aerial mobility.
2. Combat identity: one positioning or mobility concept that **complements rather than replaces Riptide**.
3. Passive type: **one bounded spacing/knockback/reposition response**.
4. Active type: optional controlled **owner** movement only after input, collision, fall, and anti-cheat/server authority are designed.
5. Hit interaction: displacement must **respect players, bosses, shields, terrain, and void/fall safety**.
6. Projectile interaction: flight presentation or bounded redirection could fit, but homing/return ownership may not be compromised.
7. Environmental interaction: cloud accents safe; world wind simulation out of scope.
8. Explicit exclusions: **client-authoritative movement, uncontrolled launches, fall/void grief, permanent juggling, Riptide replacement**.
9. Shared reuse: projectile/return state, **server motion APIs**, `CLOUD` profile, lifecycle SFX, tooltip/test architecture.
10. Aspect-specific work: owner-versus-target movement choice, collision/fall policy, Riptide compatibility, authority synchronization, adversarial edge tests.

**[V] VERIFIED FROM SOURCE** flag on §17: "Existing Wind behavior slows non-player targets and excludes players; it does not provide an owner-mobility contract."

## 4. Forensic findings

- `WindBehavior` confirmed exactly as flagged: a transient −10%×intensity movement-speed **catalyst slow on non-player targets only** (players explicitly excluded in its own guard); no owner-mobility contract exists anywhere in the element.
- `ElementRegistry` Wind: **defaultDuration 60 ticks** (the short catalyst aura — its own default, like Lightning's 80, not the 100 most elements use), maxIntensity 10, `REFRESH`, priority 4, utility+elemental tags, NEUTRAL alignment.
- `TridentAspectVfx` already routes WIND → `ParticleTypes.CLOUD` (§17.9's profile).
- The item, ID, name, tagline, accent `0xB8E8E0`, and element binding already existed; only the behavior, binding, `implemented`, and passive/lore were missing.
- **Server motion API audited**: `LivingEntity.knockback(strength, x, z)` is the canonical vanilla call, already used in this codebase by `KnockbackEffect` and the reaction executors. In 1.20.1 it (a) subtracts the target's `KNOCKBACK_RESISTANCE` and no-ops if fully resistant, (b) adds lift **only to grounded entities**, with the lift capped at 0.4 by vanilla itself, and (c) runs server-side with vanilla's own impulse sync. The API therefore owns every safety §17.5 demands — bosses and Earth-branded (knockback-resistant) foes are respected mechanically, not by an Aspect-side duplicate check.
- Shared validated hit path unchanged (one melee `onHit`, one projectile `onHit` inside the successful-damage branch, FLYING-only entity acquisition).

**Design resolutions (§17.10):**
- **Owner-versus-target movement choice:** target. The owner-mobility active (§17.4) is the design's own gated surface — input, collision, fall, and anti-cheat are not designed — so the Aspect expresses flow through the target instead, which §17.3 explicitly names as the passive type. Riptide (the shared charge/throw active) is untouched — complemented, never replaced (§17.2, §17.8).
- **Collision/fall policy:** the gale is gated on `target.onGround()` — nothing airborne, falling, or over a void is ever touched. Combined with the API's own grounded-only capped lift, there is no juggling and no fall/void grief (§17.8). Shields/armor need no special case: `onHit` runs only after the shared weapon's hit already resolved through vanilla validation.
- **Players (§17.5):** a struck player receives nothing from the passive — the uniform early return. WindBehavior already excludes players from its slow (no Light/Nature-style trap), but the Aspect's extra shove is reserved for monsters: players receive only the vanilla knockback every hit already carries. No hidden extra displacement, no PvP juggling concerns.
- **Bounded:** `GALE_STRENGTH = 0.5` — between a vanilla base hit (0.4) and a sprint hit; one shove per validated hit, no stacking (the API halves existing velocity by construction), no state.

## 5. Implementation performed

### New: `src/main/java/com/ember/duality/trident/WindTridentAspectBehavior.java`

Final singleton implementing only `onHit` (no `soakKey`, no `onSoakSecond`). **Stateless** — no `WeaponStacks`, no RNG, no state read.

```java
if (target instanceof Player) {
    return;
}
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.WIND, WIND_INTENSITY, WIND_DURATION_TICKS,
        owner, WIND_TRIDENT_ABILITY_ID));
gale(owner, target);
```

- `WIND_INTENSITY = 1`, `WIND_DURATION_TICKS = 60` (Wind's own registry default — the catalyst aura), ability ID `duality:primordial_trident_wind`.
- `gale`: early return unless `target.onGround()`; then one canonical `target.knockback(GALE_STRENGTH, owner.getX() - target.getX(), owner.getZ() - target.getZ())` — the owner-relative direction that shoves the foe **away from the wielder** (the same convention `KnockbackEffect` established) — with a 6-particle `CLOUD` puff (the Wind signature) and one restrained `PHANTOM_FLAP` at 0.5f/1.2f. No damage instance, no area, no block mutation, no summons, no owner movement.

### Wiring
- `TridentAspect.java`: WIND → `WindTridentAspectBehavior.INSTANCE` binding added — the binding chain is now complete (all nine).
- `TridentAspectRegistry.java`: WIND `implemented=true` (9 of 9); JavaDoc rewritten for completion ("All nine entries now carry real gameplay… every gameplay entry point can rely on `behavior()` never returning `null`").
- `en_us.json`: 2 lines — `wind_trident.passive` ("Skydancer's Gale — every successful strike wreathes a monster in slowing wind, able to spark elemental reactions, and shoves a standing foe away from you. The sky keeps its distance.") and `wind_trident.lore`.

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
| Verdant (regrowth) | friend/foe split only | none | the WIELDER (1.0 sustain) |
| **Skydancer (gale)** | **friend/foe split + ground** | **none** | **the target's POSITION (bounded shove)** |

Skydancer is the only Aspect whose payoff is **displacement** — motion, not damage, sustain, or state — and the only one gated on the target's physical condition (standing on the ground). With Dawnpiercer, Verdant, and Emberheart it shares statelessness, but its unconditional every-hit shove through the canonical knockback API is an axis none of them touches; it adds no damage instance of its own (`target.hurt(` forbidden), no raw motion writing (`setDeltaMovement(` forbidden — vanilla `knockback` is the server motion API), and no state read (`ElementAPI.hasElement` forbidden). Pinned by tests: player-exclusion-first ordering, the onGround gate, the away-from-wielder direction, exactly one knockback call, and the stateless/deterministic forbidden-token set (no `WeaponStacks`, RNG, `Attributes.`/`MOVEMENT_SPEED` — the slow belongs to WindBehavior — no authority/storage/manager tokens, no AoE/blocks/LightningBolt forms).

## 7. Files changed

| File | Change |
|---|---|
| `src/main/java/com/ember/duality/trident/WindTridentAspectBehavior.java` | **new** |
| `src/main/java/com/ember/duality/trident/TridentAspect.java` | WIND → behavior binding added (8 existing bindings untouched) |
| `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java` | WIND `implemented=true`; JavaDoc rewritten for 9/9 completion |
| `src/main/resources/assets/duality/lang/en_us.json` | 2 lines: `wind_trident.passive`, `wind_trident.lore` |
| `src/test/java/com/ember/duality/trident/WindTridentAspectBehaviorTest.java` | **new** (8 tests) |
| `src/test/java/com/ember/duality/trident/TridentAspectRegistryTest.java` | count 8→9, WIND branch, `windDesignConstants`, **`allNineAspectsAreWiredAndTruthful`**, JavaDoc |
| `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` | JavaDoc, `windPassiveIsTruthful` |

## 8. Runtime behavior changes

- Skydancer Trident hits now: apply Wind I for 60 ticks to non-player targets (WindBehavior slows them 10%; the reaction system may resolve a Wind pairing such as Wind + Fire → Firestorm via the application event); a struck player receives no passive effect and no extra displacement; every validated strike against a **standing** monster shoves it away from the wielder with a bounded vanilla-scale knockback (0.5, resistance-respecting, capped lift), with a `CLOUD` puff and phantom-flap gust.
- The other eight Aspects' runtime behavior is byte-identical (verified §14).

## 9. Test coverage

`WindTridentAspectBehaviorTest` (8): singleton/hit-only/constants (including the 60-tick Wind-specific duration); **friend/foe separation as an explicit early return ordered before the element application and the gale call** (no extra hidden push on players); exactly one attributed WIND application; **the gale is grounded-gated, bounded, canonical, and away-from-wielder** — `if (!target.onGround()) return;` present, `target.knockback(GALE_STRENGTH, owner−target direction)` present exactly once, `setDeltaMovement(` forbidden (raw motion writing), `target.hurt(` forbidden (motion, not damage); `CLOUD` + `PHANTOM_FLAP` presentation; stateless + deterministic + non-duplicating on comment-stripped code; shared dispatch exactly once; returning collision disabled. `windPassiveIsTruthful`: must claim wind, deterministic monster-scoped application, slowing, elemental reactions, the shove, the standing gate, and the away-from-you direction; must not claim chance/random/area/nearby/stack/brand/arc/shatter/discharge/heavy/verdict/smite/undead/poison/wither/cleanse/protect/invulnerability/summon/crop/tree/heal/damage/launch/lift/flying/flight/riptide. **`allNineAspectsAreWiredAndTruthful`**: exactly nine registered Aspects, every one `implemented()` and bound to a non-null behavior — the 9/9 completeness proof.

## 10. Focused test result

`com.ember.duality.trident.*` — **14 suites, 142 tests, 0 failures, 0 errors, first try** (Phase 2.26's 131 + the new 8-test suite + 2 registry tests + 1 presentation test).

## 11. Full suite result

`./gradlew --no-daemon --console=plain --rerun-tasks test` — **BUILD SUCCESSFUL (1m 24s); 209 suites, 1,553 tests, 0 failures, 0 errors, 19 skipped** (Phase 2.26 baseline 208/1,542 + 11).

## 12. Build result

`./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (19s).

## 13. git diff --check result

**Clean** (exit 0; only the standing CRLF warnings on the pre-existing dirty tree).

## 14. Protected-surface verification (SHA-256)

All UNCHANGED vs the Phase 2.26 baselines: `WaterTridentAspectBehavior` (Tideborn, LOCKED) `0a2dfa6c…ec829`, `FireTridentAspectBehavior` (Emberheart) `9c15356b…8844`, `LightningTridentAspectBehavior` (Stormcall) `5af0b6eb…8531`, `IceTridentAspectBehavior` (Frostveil) `361d46ae…0708`, `EarthTridentAspectBehavior` (Worldshard) `d34b5db5…a7d5`, `DarknessTridentAspectBehavior` (Voidreaver) `580ac760…0a21`, `LightTridentAspectBehavior` (Dawnpiercer) `7b551d63…0013`, `NatureTridentAspectBehavior` (Verdant) `bf9879b7…e42d2`, `PrimordialTridentItem` `12b26079…16f6`, `TridentStrikeEntity` `038bdfbf…b931`, `TridentAspectVfx` `e7ad6b64…201f`, `ModNetwork` `ff2cd548…38b5`, production `primordial_trident.geo.json` `c1807d44…8fcc` and `.animation.json` `f6f4a7aa…1efd`. Final baseline: `WindTridentAspectBehavior` `8b3c5dc9…64b5`.

## 15. Unrelated dirty-work verification

No `reset`/`checkout`/`clean`/`stash`/`restore`/commit/push. The pre-existing dirty tree is untouched. The whole trident package remains uncommitted pre-existing work (Phases 2.8–2.26); Phase 2.27's delta is confined to the seven files in §7 — the lang diff's other trident lines are the standing uncommitted set.

## 16. 9/9 wiring and truthfulness verification (per the phase instruction)

- **Registry**: `implementedCount() == 9`; every one of the nine entries `implemented()` true and bound to its concrete singleton — proven by the new `allNineAspectsAreWiredAndTruthful` test and the nine `assertSame` branches of `implementationFlagsMatchBehaviors` (the unimplemented fallback branch is now unreachable, retained only as a safety net for any hypothetical tenth Aspect).
- **Truthfulness**: all nine `passive` and `lore` lang entries exist (verified by direct JSON inspection and by `everyRenderedKeyResolves`, which simulates the tooltip's key selection for every aspect in every state); each of the nine passives has a dedicated truth test asserting its real mechanics and forbidding borrowed/excluded claims; the honest dev-state (`unattuned`) line remains in the item source behind the `!implemented()` gate, which is now dead-but-correct — no reachable path renders it.

## 17. LIVE-WORLD VERIFICATION status

**Not performed.** No Minecraft client/server was launched. All claims are source-contract and suite verified only.

## 18. UNVERIFIED items

- The gale's feel (0.5 shove, `PHANTOM_FLAP` at 0.5f/1.2f, the spacing rhythm it creates in melee range) is source-contract verified only.
- The runtime outcome of a Wind application on a target already carrying another element (e.g., Firestorm) is the reaction system's and was not exercised with a Skydancer-specific scenario; the Aspect publishes only the one canonical application.
- Knockback-resistance interplay (bosses, Earth-branded foes shrugging off the gale) relies on the vanilla `knockback` API's documented behavior in the mapped 1.20.1 source; it was not exercised against a live boss.
- The player-exclusion's PvP feel (a struck player receives only the trident's ordinary vanilla knockback) is untested in a live world.
- Tooltip rendering of the two new lang lines verified by JSON presence + gating logic, not visually.

## 19. DEFERRED items

- **Owner-movement active (§17.4)** — the design's own gate (input, collision, fall, anti-cheat, server-authority synchronization are undesigned) is honored; no Aspect-specific active ships. The shared charge/throw/Riptide/always-return remains the active.
- No flight presentation changes or bounded projectile redirection (§17.6: homing/return ownership untouched; impact through the shared validated hit path is enough).
- No world wind simulation or environmental wind effects (§17.7 exclusion).
- Progression/Awakening (LOCKED → AWAKENED → MASTERED, §23) remains future work for the platform, now covering all nine Aspects uniformly.

## 20. Final verdict

**PASS — the nine are complete.** Skydancer is the ninth and final fully implemented Aspect: friend/foe separation first (a struck player is shoved by nothing — only the vanilla knockback every hit already carries), one canonical attributed Wind application per validated non-player hit at Wind's own 60-tick catalyst duration (WindBehavior owns the slow, the reaction system owns reactions), and the Aspect's own identity — the gale: a bounded, ground-gated shove away from the wielder through the canonical vanilla `knockback` server motion API, which owns knockback-resistance and lift safety mechanically. Stateless, deterministic, no damage instance of its own, no owner movement, no Riptide replacement. Focused suite (14 suites/142 tests), full deterministic suite (209/1,553/0/0/19), build, `git diff --check`, the 9/9 wiring-and-truthfulness verification, and all protected-surface hashes are green. Tideborn, Emberheart, Stormcall, Frostveil, Worldshard, Voidreaver, Dawnpiercer, Verdant, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched. Phase 2.18 §26's implementation order is exhausted: **9 of 9 Aspects shipped, wired, and truthful.**
