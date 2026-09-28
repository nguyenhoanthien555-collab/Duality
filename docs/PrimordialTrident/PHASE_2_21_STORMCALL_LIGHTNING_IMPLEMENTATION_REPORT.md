# Phase 2.21 — Stormcall (Lightning) Implementation Report

**Phase:** 2.21 — Primordial Trident third-Aspect implementation
**Date:** 2026-09-11
**Scope decision:** Self-selected per instruction (no intermediate questions)
**Final verdict:** **PASS — delivered.**

---

## 1. Scope selection and rationale

The Phase 2.18 architecture contract (§26, "Implementation Order") documents the sequence explicitly:

1. ~~Emberheart / Fire~~ (Phase 2.19, done)
2. **Stormcall / Lightning** — "exercises a gated proc identity and differentiation from Tideborn without forcing another stack-control ladder; retain the absolute no-`LightningBolt` invariant."
3. Frostveil / Ice, 4. Worldshard / Earth, 5. Voidreaver / Darkness, 6. Dawnpiercer / Light, 7. Verdant / Nature, 8. Skydancer / Wind

Stormcall was therefore the highest-priority unfinished Aspect by the project's own documented order. It is also the natural next increment: it exercises the second real pattern in the design space — a **chance+cooldown gated proc** (proven by Tideborn's arc) composed with a **minimal canonical element application** (proven by Emberheart) — without requiring the timed soak sweep (`onSoakSecond`), new packets, new assets, or new shared infrastructure.

## 2. Authoritative semantics audited before implementation

| Source | Fact used |
|---|---|
| `ElementRegistry` (Lightning definition) | defaultDuration 80 ticks, maxIntensity 10, `StackingBehavior.REFRESH`, priority 12, offensive+elemental tags, LIGHT alignment |
| `LightningBehavior` | owns periodic shock: every `lightningTickInterval` ticks (config, default 30) deals `lightningDamage` (config, default 2.5) scaled by intensity, as server-side magic damage |
| `ElementApplication` / `ElementAPI` | `fromAbility(...)` + `ElementAPI.apply(...)` is the single canonical mutation path through `ElementManager` (Two-Aura Limit, priority displacement, cancellable event, dirty-sync) |
| `WaterTridentAspectBehavior` | the read-then-add `WeaponStacks` cooldown gate (an add-first gate would REFRESH the window and the proc could never fire twice); the indirect-magic + `ELECTRIC_SPARK` proc presentation; the no-`LightningBolt` rationale |
| `FireTridentAspectBehavior` | the minimal hit-only singleton precedent with stable application constants |
| `TridentAspectVfx` | LIGHTNING is already routed to `ParticleTypes.ELECTRIC_SPARK`; "No LightningBolt, ever" is documented in its class contract |
| `TridentAspectRegistry` / `ModItems` / lang | the lightning item, IDs, name, tagline already existed; only `implemented`, behavior binding, and passive/lore were missing |
| Phase 2.18 §12 (Lightning design space) | "a tightly bounded proc … distinct from Tideborn's incidental arc"; "one tempo/conduction condition with an explicit gate"; `ELECTRIC_SPARK` presentation only; explicit exclusions: never spawn `LightningBolt`, ignite terrain, convert mobs, chain without caps, or duplicate Tideborn's exact arc |

## 3. Exact implementation

### 3.1 New: `src/main/java/com/ember/duality/trident/LightningTridentAspectBehavior.java`

Final singleton implementing **only** `onHit` (no `soakKey`, no `onSoakSecond` — it opts out through the Phase 2.19 CASE B interface defaults).

**The passive (every validated hit, melee or thrown):** exactly one attributed canonical Lightning application —

```java
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.LIGHTNING, LIGHTNING_INTENSITY, LIGHTNING_DURATION_TICKS,
        owner, LIGHTNING_TRIDENT_ABILITY_ID));
```

- `LIGHTNING_INTENSITY = 1`, `LIGHTNING_DURATION_TICKS = 80` (the registry's own default), ability ID `duality:primordial_trident_lightning`.
- `LightningBehavior` owns the periodic shock damage; `ReactionManager` owns any reaction the application publishes. The behavior duplicates neither.

**The discharge (the gated proc identity required by §12):**

```java
if (WeaponStacks.stacks(target, DISCHARGE_COOLDOWN_KEY, owner.getUUID(), now) == 0
        && owner.getRandom().nextFloat() < DISCHARGE_CHANCE) {
    WeaponStacks.add(target, DISCHARGE_COOLDOWN_KEY, owner.getUUID(), now, 1,
            DISCHARGE_COOLDOWN_TICKS);
    staticDischarge(owner, target);
}
```

- 25% chance, per-target per-wielder 40-tick cooldown via `WeaponStacks` (`duality_lightning_discharge`), read-then-add gate copied from Tideborn's arc.
- `staticDischarge` deals 3.0 `indirectMagic(owner, owner)` direct damage; on a successful `hurt` it sends an `ELECTRIC_SPARK` burst (10 particles) and `TRIDENT_THUNDER` at 0.6f/1.2f. **Never a `LightningBolt` entity**, never weather, never world spawns.

### 3.2 Differentiation from Tideborn's arc (design invariant, not coincidence)

| | Tideborn arc | Stormcall discharge |
|---|---|---|
| Chance | 15% | 25% |
| Cooldown | 60 ticks | 40 ticks |
| Damage | 4.0 | 3.0 |
| Sound | TRIDENT_THUNDER 0.5f / 1.6f | TRIDENT_THUNDER 0.6f / 1.2f |
| Identity | incidental arc riding the water | frequent light static jolt |

Faster and more frequent vs slower and heavier — the two Aspects never read as one proc re-skinned. Pinned by test (`lightningDesignConstants` asserts all three numbers differ from Water's).

### 3.3 Modified files

- `TridentAspect.java` — `behavior()` binds LIGHTNING → `LightningTridentAspectBehavior.INSTANCE` (Water and Fire bindings untouched).
- `TridentAspectRegistry.java` — LIGHTNING `implemented=true`; class JavaDoc updated ("second and third gameplay-bearing Aspects", "remaining six entries").
- `en_us.json` — added `item.duality.lightning_trident.passive` ("Storm's Cadence — every successful strike applies Lightning, shocking the foe over time and able to spark elemental reactions. Struck foes may suddenly discharge a jolt of static.") and `.lore`.

### 3.4 Explicitly NOT changed

- `PrimordialTridentItem`, `TridentStrikeEntity`, `WaterTridentAspectBehavior`, `FireTridentAspectBehavior`, `TridentAspectVfx`, `ModNetwork`, production geo/animation — all byte-identical (SHA-256 verified, §6).
- No new soak state, packets, items, textures, models, animations, sounds, or VFX — the shared hit dispatch already invokes `onHit` exactly once per validated server-owned hit (melee and thrown), and LIGHTNING's spark VFX routing already existed.

## 4. Tests

### New: `src/test/java/com/ember/duality/trident/LightningTridentAspectBehaviorTest.java` (7 tests)

Source-contract seam (headless-safe; the technique `FireTridentAspectBehaviorTest` established):

1. Singleton, hit-only, stable constants (intensity/duration/ability ID/discharge numbers).
2. Exactly one attributed `ElementAPI.apply(ElementApplication.fromAbility(...LIGHTNING...))`.
3. The read-then-add cooldown gate, verbatim shape, exactly one discharge call.
4. Discharge is indirect magic + `ELECTRIC_SPARK`; no `EntityTypes.LIGHTNING_BOLT`, no `LightningBolt(`, no `addFreshEntity`, no weather/chain/AABB/ignite.
5. No parallel systems (comment-stripped scan: no `ElementStorage`/`ElementManager`/`ReactionManager`/`ReactionExecutor`/`PersistentData`/attribute control).
6. Shared callers dispatch one server/player/alive-gated callback per hit (melee and projectile).
7. Returning tridents still cannot acquire entity hits.

### Updated

- `TridentAspectRegistryTest` — `implementedCount()` 2→3; Lightning singleton binding, element ID, accent color; new `lightningDesignConstants` pinning all constants and their distinctness from Tideborn's arc; six (not seven) inert Aspects.
- `TridentPresentationTest` — new `lightningPassiveIsTruthful` (must claim Lightning, deterministic application, the discharge, elemental reactions; must not claim chain/bolt/weather/area/nearby/terrain/stack/soak/arc); the generic gating loop now covers Lightning automatically.

### Results

- Focused: `com.ember.duality.trident.*` — **81 tests, 0 failures** (one first-run failure fixed in-test: the parallel-systems scan initially tripped on the JavaDoc's `{@code ReactionManager}` mention; the fix strips comments before scanning, since the contract is about code, not prose — no production change was needed).
- Full deterministic suite (`--rerun-tasks test`): **203 suites, 1,492 tests, 0 failures, 0 errors, 19 skipped** — baseline 202/1,483/0/19 plus the new suite (+7) and one test each in the registry and presentation suites (+2). BUILD SUCCESSFUL in 2m 12s.

## 5. Build and git hygiene

- `./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (31s).
- `git diff --check` — **clean** (only pre-existing LF/CRLF warnings on unrelated dirty files).
- No `git reset`/`clean`/`checkout`/`restore`/`stash`/commit/push performed; the unrelated dirty tree is preserved untouched.

## 6. Protected-surface verification (SHA-256, all UNCHANGED)

| File | Status |
|---|---|
| `FireTridentAspectBehavior.java` | UNCHANGED |
| `WaterTridentAspectBehavior.java` | UNCHANGED |
| `PrimordialTridentItem.java` | UNCHANGED |
| `TridentStrikeEntity.java` | UNCHANGED |
| `TridentAspectVfx.java` | UNCHANGED |
| `ModNetwork.java` | UNCHANGED |
| production `primordial_trident.geo.json` | UNCHANGED |
| production `primordial_trident.animation.json` | UNCHANGED |

## 7. Regression audit

- Tideborn (LOCKED): Water behavior source and constants byte-identical; `waterDesignConstants` and all 81 trident-suite tests green.
- Emberheart: Fire behavior byte-identical; its suite unchanged and green.
- Production model: geo/animation hashes identical; no VFX/SFX/network changes.
- Tooltip truthfulness: only implemented Aspects (now 3) carry passive/lore; the six remaining show unattuned + locked lore — verified generically for all nine.
- File scope: changes confined to the two new files, two trident main-source files, the lang file (two lines), and two test files.

## 8. Remaining unverified items (honest disclosure)

- No in-game/runtime verification was performed (per standing instruction not to launch Minecraft). The discharge's feel (25%/40t/3.0) and the Lightning affliction's interaction with `lightningTickInterval`/`lightningDamage` config values are validated by source contract only.
- The full element/reaction matrix for Lightning (electro_charged, overcharge, magnetize, aurora, void_current) was not re-tested in this phase; those reactions are owned by `ReactionManager` and their suites were part of the green full run, but no Stormcall-specific reaction scenario was exercised beyond the application entering the canonical pipeline.
- Tooltip rendering of the two new lang lines was verified by JSON presence and gating logic, not visually.

## 9. Final verdict

**PASS.** Stormcall is now the third fully implemented Aspect: one canonical attributed Lightning application per validated hit (LightningBehavior owns the periodic shock, ReactionManager owns reactions) plus a tightly bounded 25%/40-tick/3.0 gated static discharge that is distinct from Tideborn's arc and never spawns a `LightningBolt`. Focused suite, full deterministic suite (203/1,492/0/19), build, diff check, and all protected-surface hashes are green. Tideborn, Emberheart, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched.
