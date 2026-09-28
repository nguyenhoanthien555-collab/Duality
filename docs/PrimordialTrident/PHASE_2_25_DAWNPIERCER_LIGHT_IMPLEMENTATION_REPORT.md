# Phase 2.25 — Dawnpiercer (Light) Implementation Report

**Phase:** 2.25 — Primordial Trident seventh-Aspect implementation
**Date:** 2026-09-11
**Final verdict:** **PASS — delivered.**

---

## 1. Selected Aspect

**Dawnpiercer / Light** (`duality:light`, item `duality:light_trident`, display "Dawnpiercer Trident").

## 2. Why it was next (Phase 2.18 §26)

§26's evidence-based risk order, after Emberheart (Phase 2.19), Stormcall (2.21), Frostveil (2.22), Worldshard (2.23) and Voidreaver (2.24): "**Dawnpiercer / Light** — requires robust ally/hostile and cleanse semantics before an offensive trident hit can safely use it." Those prerequisites now exist: six implemented Aspects have proven the validated hit path, the canonical element pipeline, and the WeaponStacks state conventions — and the ally/hostile and cleanse semantics this Aspect specifically needs are now decidable from authoritative source (§4).

## 3. Relevant design requirements (Phase 2.18 §15)

1. Fantasy: clarity, cleansing, precise protection, anti-corruption.
2. Combat identity: **selective cleanse/protection or anti-undead/anti-corruption pressure — not universal healing**.
3. Passive type: one **target-aware** purity/protection rule.
4. Active type: optional precise cleanse or radiant impact if target semantics and input are finalized.
5. Hit interaction: **hostile and allied paths must be separated**; applying current Light behavior blindly to a struck player could cleanse the target.
6. Projectile interaction: impact is enough unless a finalized protective interception concept justifies a new hook.
7. Environmental interaction: `END_ROD` presentation only; no world-light placement or dynamic-light dependency.
8. Explicit exclusions: **blanket invulnerability, universal healing, target-validation bypass, indiscriminate cleansing of enemies**.
9. Shared reuse: ElementAPI, effect classification, normal lifecycle, light profile, shared SFX/tooltip framework.
10. Aspect-specific work: friend/foe policy, cleanse scope, anti-corruption/undead rule, caps, target-semantic tests.

**[V] VERIFIED FROM SOURCE** flag on §15: "Existing Light behavior records holy metadata and cleanses negative effects on player targets. It is infrastructure, not a completed offensive trident kit."

## 4. Forensic findings

- `LightBehavior` confirmed exactly as flagged: on application it marks the entity holy (`duality:holy_marked`) and — **on Player targets only** — removes POISON, WITHER, MOVEMENT_SLOWDOWN, BLINDNESS and WEAKNESS; on tick it radiates 1.5 × intensity magic damage **against undead** (`isInvertedHealAndHarm()`) every 30 ticks.
- `ElementRegistry` Light: defaultDuration 100 ticks, `REFRESH`, priority 15, divine+support tags, LIGHT alignment.
- `ElementAPI.hasElement(entity, elementId)` is the canonical public read for a target's afflictions — no reach into `ElementStorage`/`ElementManager` is needed for a corruption gate.
- `TridentAspectVfx` already routes LIGHT → `ParticleTypes.END_ROD`.
- The item, ID, name, and tagline already existed; only binding, `implemented`, and passive/lore were missing.
- Shared validated hit path unchanged (one melee `onHit`, one projectile `onHit` inside the successful-damage branch, FLYING-only entity acquisition).

**Design resolutions (§15.10):**
- **Friend/foe policy (§15.5):** a struck PLAYER receives nothing from the passive — an explicit early return before any read or application. Applying Light to a player would trigger `LightBehavior`'s five-debuff cleanse — cleansing the person you just hit, the design's named trap. The trident's ordinary damage still applies; no target-validation is bypassed (the exclusion is the conservative direction — effects withheld, not extended).
- **Cleanse scope:** zero — no `removeEffect`, no `MobEffects`, nothing cleansed by the Aspect. The player cleanse remains `LightBehavior`'s, and unreachable through this weapon.
- **Anti-undead rule:** left wholly to the element — `LightBehavior`'s periodic undead radiance already owns that pressure; the Aspect adds none (and its passive does not claim it).
- **The Aspect's own identity — anti-corruption pressure (§15.2's alternative):** the verdict. When the struck foe **currently carries the Darkness affliction** (canonical `ElementAPI.hasElement` read), the strike burns brighter: 3.0 direct magic damage with an `END_ROD` flare. The read happens **before** the strike's own Light application so the gate captures the foe's state at the moment of the strike — before this strike's element, or any reaction it publishes, can consume or alter it.

## 5. Implementation performed

### New: `src/main/java/com/ember/duality/trident/LightTridentAspectBehavior.java`

Final singleton implementing only `onHit` (no `soakKey`, no `onSoakSecond`). **Stateless** — no `WeaponStacks`, no RNG.

```java
if (target instanceof Player) {
    return;                                  // friend/foe separation first
}
boolean corrupted = ElementAPI.hasElement(target, ElementIds.DARKNESS);
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.LIGHT, LIGHT_INTENSITY, LIGHT_DURATION_TICKS,
        owner, LIGHT_TRIDENT_ABILITY_ID));
if (corrupted) {
    verdict(owner, target);
}
```

- `LIGHT_INTENSITY = 1`, `LIGHT_DURATION_TICKS = 100` (registry default), ability ID `duality:primordial_trident_light`.
- `verdict` deals 3.0 `indirectMagic(owner, owner)` direct damage; on a successful `hurt`: `END_ROD` flare (8 particles, the Light signature) + `BELL_RESONATE` at 0.5f/1.5f. One body — no cleanse, no heal, no protection, no area, nothing spawned.

Emergent, code-free synergy: a Voidreaver ally (or the same wielder's Voidreaver) branding a foe with Darkness sets up Dawnpiercer's verdict; the corruption gate reads whatever state the canonical pipeline put there.

## 6. Identity / differentiation analysis

| Aspect | Gate | State | Payoff |
|---|---|---|---|
| Tideborn (arc) | random 15% | per-target 60t cooldown | 4.0 spike |
| Emberheart | none | stateless | element only |
| Stormcall (discharge) | random 25% | per-target 40t cooldown | 3.0 spike |
| Frostveil (shatter) | deterministic 3rd hit | per-target stacks, consumed | 5.0 spike + reset |
| Worldshard (heavy) | deterministic wielder 100t cadence | wielder-side stamp | 6.0 spike |
| Voidreaver (tithe) | deterministic ramp | per-target brand, never consumed | 0.5×brand sustained |
| **Dawnpiercer (verdict)** | **what the target is and carries** | **none — a pure state read** | **3.0 conditional spike** |

Dawnpiercer is the only Aspect whose gate is **the target's own category and condition** — non-player, and currently corrupted — rather than any roll, stack ladder, or wielder cadence; the only one with a friend/foe split; and (with Emberheart) one of only two stateless behaviors, distinguished from Emberheart by both the exclusion and the conditional verdict. Pinned by tests: stateless (no `WeaponStacks` at all), deterministic (no RNG tokens), the player-exclusion-first ordering, and the read-before-apply ordering.

## 7. Files changed

| File | Change |
|---|---|
| `src/main/java/com/ember/duality/trident/LightTridentAspectBehavior.java` | **new** |
| `src/main/java/com/ember/duality/trident/TridentAspect.java` | LIGHT → behavior binding added (6 existing bindings untouched) |
| `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java` | LIGHT `implemented=true`; JavaDoc (seventh Aspect; two remaining) |
| `src/main/resources/assets/duality/lang/en_us.json` | 2 lines: `light_trident.passive`, `light_trident.lore` |
| `src/test/java/com/ember/duality/trident/LightTridentAspectBehaviorTest.java` | **new** (8 tests) |
| `src/test/java/com/ember/duality/trident/TridentAspectRegistryTest.java` | count 6→7, LIGHT branch, `lightDesignConstants` |
| `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` | JavaDoc, `lightPassiveIsTruthful` |

## 8. Runtime behavior changes

- Dawnpiercer Trident hits now: apply Light I for 100 ticks to non-player targets (LightBehavior marks holy and radiates 1.5/30t vs undead; ReactionManager may resolve pairings such as Light+Fire → Purify, Phase 2.20's 3.5 direct damage); a struck player receives no passive effect; a strike against a foe currently carrying the Darkness affliction deals an extra 3.0 magic damage with an END_ROD flare and bell resonance.
- The other eight Aspects' runtime behavior is byte-identical (verified §14).

## 9. Test coverage

`LightTridentAspectBehaviorTest` (8): singleton/hit-only/constants; **friend/foe separation as an explicit early return ordered before the corruption read and the application**; exactly one attributed LIGHT application; **corruption read before apply, verdict gated on it, exactly one of each**; verdict is indirectMagic + END_ROD; stateless + deterministic + non-duplicating on comment-stripped code (no `WeaponStacks`, no RNG, no `MobEffects`/`removeEffect`/`heal(`/`setHealth`/`setInvulnerable`/`isInvertedHealAndHarm` — the undead pressure belongs to LightBehavior — no authority/storage/manager tokens, no AoE/blocks/LightningBolt forms); shared dispatch exactly once; returning collision disabled. `lightPassiveIsTruthful`: must claim Light, deterministic monster-scoped application ("monster" — the non-player scope), corruption, bonus damage, elemental reactions; must not claim heal/cleanse/protect/invulnerability/blind/chance/random/area/nearby/stack/brand/arc/shatter/discharge/heavy/undead/smite.

## 10. Focused test result

`com.ember.duality.trident.*` — **113 tests, 0 failures, first try** (105 from Phase 2.24 + 8 new).

## 11. Full suite result

`./gradlew --no-daemon --console=plain --rerun-tasks test` — **BUILD SUCCESSFUL (45s); 207 suites, 1,532 tests, 0 failures, 0 errors, 19 skipped** (Phase 2.24 baseline 206/1,522 + new suite (+8) and one test each in registry/presentation (+2)).

## 12. Build result

`./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (14s).

## 13. git diff --check result

**Clean** (exit 0).

## 14. Protected-surface verification (SHA-256)

All UNCHANGED: `FireTridentAspectBehavior` (Emberheart), `WaterTridentAspectBehavior` (Tideborn, LOCKED), `LightningTridentAspectBehavior` (Stormcall), `IceTridentAspectBehavior` (Frostveil), `EarthTridentAspectBehavior` (Worldshard), `DarknessTridentAspectBehavior` (Voidreaver, vs Phase 2.24 baseline `580ac760…0a21`), `PrimordialTridentItem`, `TridentStrikeEntity`, `TridentAspectVfx`, `ModNetwork`, production `primordial_trident.geo.json` and `.animation.json`.

## 15. Unrelated dirty-work verification

No `reset`/`checkout`/`clean`/`stash`/`restore`/commit/push. The pre-existing dirty tree is untouched. Phase 2.25 changes are confined to the seven files in §7; the lang diff's other trident lines are pre-existing Phase 2.8–2.24 uncommitted work.

## 16. LIVE-WORLD VERIFICATION status

**Not performed.** No Minecraft client/server was launched. All claims are source-contract and suite verified only.

## 17. UNVERIFIED items

- The verdict's feel (3.0 vs corrupted foes, BELL_RESONATE at 0.5f/1.5f) and how often the corruption gate is met in practice (it depends on Darkness sources — Voidreaver, monsters, environmental) are source-contract verified only.
- The interplay ordering when Light is applied to a target already carrying Darkness (whether `ReactionManager` consumes or coexists) was not exercised with a Dawnpiercer-specific scenario; the read-before-apply ordering protects the gate either way, but the runtime outcome of that pairing is ReactionManager's and untested here.
- The player-exclusion's PvP feel (a struck player takes only the trident's ordinary damage) is untested in a live world.
- Tooltip rendering of the two new lang lines verified by JSON presence + gating logic, not visually.

## 18. DEFERRED items

- No Aspect-specific active (§15.4 permits passive-only pending finalized input; the shared charge/throw/return remains the active).
- No selective cleanse/protection implementation for allies — §15.2 allows the anti-corruption identity instead; an ally-benefiting cleanse would require an input/targeting path the design has not finalized.
- No protective projectile interception hook (§15.6: impact is enough).
- No world-light/dynamic-light effects (§15.7 exclusion).

## 19. Final verdict

**PASS.** Dawnpiercer is the seventh fully implemented Aspect: friend/foe separation first (a struck player is cleansed by nothing — the design's named trap avoided by an explicit early return), one canonical attributed Light application per validated non-player hit (LightBehavior owns the holy mark and anti-undead radiance, ReactionManager owns reactions), and the Aspect's own anti-corruption verdict — 3.0 direct magic damage against a foe currently carrying Darkness, read through the canonical API before the strike's own element can interact with it. Stateless, deterministic, nothing duplicated. Focused suite (113 tests), full deterministic suite (207/1,532/0/19), build, `git diff --check`, and all protected-surface hashes are green. Tideborn, Emberheart, Stormcall, Frostveil, Worldshard, Voidreaver, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched.
