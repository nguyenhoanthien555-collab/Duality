# Phase 2.22 — Frostveil (Ice) Implementation Report

**Phase:** 2.22 — Primordial Trident fourth-Aspect implementation
**Date:** 2026-09-11
**Scope decision:** Per the Phase 2.18 §26 documented implementation order (Frostveil/Ice is item 3, next after Stormcall)
**Final verdict:** **PASS — delivered.**

---

## 1. Scope selection and rationale

Phase 2.18 §26 names Frostveil/Ice third in the implementation order, after Emberheart (2.19) and Stormcall (2.21). Its §13 design space contract:

- **Fantasy:** brittle setup, cold restraint, a precise shatter moment.
- **Combat identity:** brief setup-and-payoff or bounded control — explicitly **not** "Water with a stronger slow" (named exclusion).
- **Passive type:** one cold/setup condition with a clean expiry.
- **Hit interaction:** the existing Ice Element slow is reusable only once the overlap with Tideborn's movement/attack-speed suppression is resolved.
- **Environmental:** snowflake presentation safe; no block freezing, no water conversion, no permanent freeze, no hard-lock chains.
- **Shared reuse:** ElementAPI, expiry/modifier patterns, normal lifecycle, SNOWFLAKE profile, shared tooltip/tests.

## 2. Authoritative semantics audited before implementation

| Source | Fact used |
|---|---|
| `ElementRegistry` (Ice definition) | defaultDuration 100 ticks, maxIntensity 10, `REFRESH`, priority 8, status+elemental tags, DARK alignment |
| `IceBehavior` | owns the movement slow under its **own stable UUID** (`ICE_SLOW_MODIFIER_UUID`), scaled by intensity from `iceSlowAmount` config; removed cleanly on element removal. Different UUID from Tideborn's soak modifiers, so the two coexist without collision — this resolves §13.5's overlap question: **Frostveil adds no slow of its own; IceBehavior owns restraint entirely.** |
| `WeaponStacks` | per-target/per-wielder stack counters with window expiry (pruned on read, no sweep needed) **and a `clear()` for consuming stacks** — the exact shape a setup-and-payoff proc needs |
| `WaterTridentAspectBehavior` / `FireTridentAspectBehavior` | the canonical application + WeaponStacks patterns; Water's soak sweep is *not* needed because the rime window lapses on its own |
| `TridentAspectVfx` | ICE already routed to `ParticleTypes.SNOWFLAKE` |
| TridentAspectRegistry / ModItems / lang | the ice item, ID, name, tagline already existed; only `implemented`, binding, and passive/lore were missing |

## 3. Exact implementation

### 3.1 New: `src/main/java/com/ember/duality/trident/IceTridentAspectBehavior.java`

Final singleton implementing **only** `onHit` (no `soakKey`, no `onSoakSecond`).

**The passive (every validated hit, melee or thrown):** exactly one attributed canonical Ice application —

```java
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.ICE, ICE_INTENSITY, ICE_DURATION_TICKS,
        owner, ICE_TRIDENT_ABILITY_ID));
```

- `ICE_INTENSITY = 1`, `ICE_DURATION_TICKS = 100` (the registry's own default), ability ID `duality:primordial_trident_ice`.
- `IceBehavior` owns the movement slow; `ReactionManager` owns any reaction the application publishes. The behavior duplicates neither.

**The rime setup and shatter (§13's setup-and-payoff):**

```java
int rime = WeaponStacks.stacks(target, CHILL_KEY, owner.getUUID(), now);
if (rime + 1 >= CHILL_MAX) {
    WeaponStacks.clear(target, CHILL_KEY, owner.getUUID());
    shatter(owner, target);
} else {
    WeaponStacks.add(target, CHILL_KEY, owner.getUUID(), now, CHILL_MAX, CHILL_WINDOW_TICKS);
}
```

- Rime stacks: key `duality_ice_chill`, per-target per-wielder, cap 3, window 200 ticks. **Clean expiry (§13.3):** stop hitting and the count lapses with the window — nothing strands on the target and no timed sweep is required.
- The cadence is **deterministic** — hits 1 and 2 bank rime, hit 3 shatters and the count restarts. No roll anywhere. This is the Aspect's differentiation: Tideborn is control + random arc, Stormcall is a frequent random discharge, Frostveil is a predictable third-hit payoff.
- `shatter` deals 5.0 `indirectMagic(owner, owner)` direct damage; on a successful `hurt` it sends a `SNOWFLAKE` burst (16 particles) and `GLASS_BREAK` at 0.7f/0.8f. **Nothing is spawned, nothing is frozen, no block is touched, no slow is applied** — the shatter is a moment of force, not an entity or a control effect.

### 3.2 Modified files

- `TridentAspect.java` — `behavior()` binds ICE → `IceTridentAspectBehavior.INSTANCE` (Water/Fire/Lightning bindings untouched).
- `TridentAspectRegistry.java` — ICE `implemented=true`; class JavaDoc updated (fourth gameplay-bearing Aspect; five remaining entries architecture-ready).
- `en_us.json` — added `item.duality.ice_trident.passive` ("Rime Edge — every successful strike applies Ice, slowing the foe and able to spark elemental reactions. Every third strike in quick succession shatters the rime for bonus damage.") and `.lore`.

### 3.3 Explicitly NOT changed

- `PrimordialTridentItem`, `TridentStrikeEntity`, `WaterTridentAspectBehavior`, `FireTridentAspectBehavior`, `LightningTridentAspectBehavior`, `TridentAspectVfx`, `ModNetwork`, production geo/animation — all byte-identical (SHA-256 verified, §6).
- No new soak state, packets, items, textures, models, animations, sounds, or VFX routing — the shared hit dispatch already invokes `onHit` exactly once per validated server-owned hit, and ICE→SNOWFLAKE already existed.
- No deferred active was invented; the shared charge/throw/return remains the only active, per the §13.4 allowance ("do not require it if the passive is complete alone").

## 4. Tests

### New: `src/test/java/com/ember/duality/trident/IceTridentAspectBehaviorTest.java` (8 tests)

Source-contract seam (headless-safe):

1. Singleton, hit-only, stable constants (intensity/duration/ability ID/rime cap/window/shatter damage).
2. **Determinism:** no `nextFloat`/`Random`/`CHANCE` anywhere in the behavior's code (comment-stripped) — the shatter fires on the third hit, never on a roll.
3. Exactly one attributed `ElementAPI.apply(ElementApplication.fromAbility(...ICE...))`.
4. The read-gated shatter branch, verbatim shape: at cap−1 the hit clears and shatters; below it banks one stack; exactly one `clear`, one `add`, one `shatter` call.
5. The shatter is indirect magic + `SNOWFLAKE`; no `LightningBolt` forms, no `addFreshEntity`, no `MobEffects`/`AttributeModifier`/`Attributes.`, no block interaction.
6. No parallel systems (comment-stripped scan: no `ElementStorage`/`ElementManager`/`ReactionManager`/`ReactionExecutor`/`PersistentData`/`IceBehavior`).
7. Shared callers dispatch one server/player/alive-gated callback per hit (melee and projectile).
8. Returning tridents still cannot acquire entity hits.

### Updated

- `TridentAspectRegistryTest` — `implementedCount()` 3→4; ICE singleton binding, element ID, accent color; new `iceDesignConstants` pinning all constants; five (not six) inert Aspects.
- `TridentPresentationTest` — new `icePassiveIsTruthful` (must claim Ice, deterministic application, the IceBehavior-owned slow, the third-hit cadence, the shatter, elemental reactions; must not claim freeze/frozen/permanent/root/immobilize/chain/terrain/chance/random/soak/arc/discharge/"stronger slow"); generic gating loop covers Ice automatically.

### Results

- Focused: `com.ember.duality.trident.*` — **89 tests, 0 failures, first try** (81 from Phase 2.21 + 8 new).
- Full deterministic suite (`--rerun-tasks test`): **204 suites, 1,502 tests, 0 failures, 0 errors, 19 skipped** — Phase 2.21 baseline 203/1,492 plus the new suite (+8) and one test each in the registry and presentation suites (+2). BUILD SUCCESSFUL in 1m 12s.

## 5. Build and git hygiene

- `./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (21s).
- `git diff --check` — **clean** (exit 0).
- No `git reset`/`clean`/`checkout`/`restore`/`stash`/commit/push performed; the unrelated dirty tree is preserved untouched.

## 6. Protected-surface verification (SHA-256)

| File | Status |
|---|---|
| `FireTridentAspectBehavior.java` (Emberheart) | UNCHANGED |
| `WaterTridentAspectBehavior.java` (Tideborn, LOCKED) | UNCHANGED |
| `LightningTridentAspectBehavior.java` (Stormcall) | UNCHANGED (Phase 2.21 file, untouched this phase; hash recorded as new baseline: `5af0b6eb…8531`) |
| `PrimordialTridentItem.java` | UNCHANGED |
| `TridentStrikeEntity.java` | UNCHANGED |
| `TridentAspectVfx.java` | UNCHANGED |
| `ModNetwork.java` | UNCHANGED |
| production `primordial_trident.geo.json` | UNCHANGED |
| production `primordial_trident.animation.json` | UNCHANGED |

## 7. Regression audit

- Tideborn (LOCKED), Emberheart, Stormcall: behavior sources byte-identical; all 89 trident-suite tests green.
- Production model: geo/animation hashes identical; no VFX/SFX/network changes.
- Tooltip truthfulness: only implemented Aspects (now 4) carry passive/lore; the five remaining show unattuned + locked lore — verified generically for all nine.
- File scope: changes confined to the two new files, two trident main-source files, the lang file (two lines), and two test files. The lang diff's other trident lines are pre-existing Phase 2.8–2.21 uncommitted work, untouched.

## 8. Remaining unverified items (honest disclosure)

- No in-game/runtime verification was performed (standing instruction not to launch Minecraft). The shatter's feel (5.0 on every third hit, 10-second window) and the interaction with `iceSlowAmount` config are validated by source contract only.
- Ice reaction pairings through `ReactionManager` were not re-tested with a Frostveil-specific scenario; the reaction suites were part of the green full run, but only the application entering the canonical pipeline is pinned here.
- Tooltip rendering of the two new lang lines was verified by JSON presence and gating logic, not visually.
- The rime counter's behavior across save/reload relies on `WeaponStacks` persistent-data semantics, which have their own dedicated suite; no Frostveil-specific persistence scenario was added.

## 9. Deferred items

- No Frostveil-specific active (§13.4 allows the passive to stand alone; the shared charge/throw/return remains the active).
- No freeze/root/immobilize control layer — excluded by design ("not Water with a stronger slow"; IceBehavior's slow is the only restraint).
- No block freezing, water conversion, or terrain effects — excluded by design.
- §13.10's "interaction with frozen/fire states" beyond the canonical pipeline: any Ice+Fire pairing resolution is owned by `ReactionManager`; no Aspect-side special-casing was added.

## 10. Final verdict

**PASS.** Frostveil is now the fourth fully implemented Aspect: one canonical attributed Ice application per validated hit (IceBehavior owns the slow under its own UUID, ReactionManager owns reactions) plus a deterministic setup-and-shatter — two hits bank rime (cap 3, 200-tick clean-expiry window on `WeaponStacks`), the third consumes it for 5.0 direct magic damage with snowflake presentation and no world interaction. Focused suite (89 tests), full deterministic suite (204/1,502/0/19), build, diff check, and all protected-surface hashes are green. Tideborn, Emberheart, Stormcall, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched.
