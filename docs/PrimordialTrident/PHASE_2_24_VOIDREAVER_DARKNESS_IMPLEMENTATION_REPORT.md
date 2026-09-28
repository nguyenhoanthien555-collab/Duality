# Phase 2.24 — Voidreaver (Darkness) Implementation Report

**Phase:** 2.24 — Primordial Trident sixth-Aspect implementation
**Date:** 2026-09-11
**Final verdict:** **PASS — delivered.**

---

## 1. Selected Aspect

**Voidreaver / Darkness** (`duality:darkness`, item `duality:darkness_trident`, display "Voidreaver Trident").

## 2. Why it was next (Phase 2.18 §26)

§26's evidence-based risk order, after Emberheart (Phase 2.19), Stormcall (2.21), Frostveil (2.22) and Worldshard (2.23): "**Voidreaver / Darkness** — builds on established debuff/state conventions after generic cap, boss, and armor-floor rules exist." Those prerequisites are in place: `WeaponStacks` caps/windows (Tideborn/Frostveil), bounded direct-magic procs through `hurt()`'s invulnerability rules (arc/discharge/shatter/heavy strike), and the elemental authority pipeline (five Aspects). Voidreaver is the next unfinished Aspect; Tideborn is explicitly not in the queue.

## 3. Relevant design requirements (Phase 2.18 §16)

1. Fantasy: corruption, erosion, sacrifice, controlled risk/reward.
2. Combat identity: **one bounded mark-and-payoff or armor-pressure concept**.
3. Passive type: one corruption/erosion condition **with caps and expiry**.
4. Active type: optional; cannot execute bosses or create infinite sustain — not required.
5. Hit interaction: existing corrupt metadata, non-player armor shred, and periodic wither damage are **reusable foundations** subject to immunity rules.
6. Projectile interaction: validated impact can place the state; returning flight must remain harmless.
7. Environmental interaction: portal/dark accents only; no block corruption, no persistent damaging zones.
8. Explicit exclusions: **unavoidable boss execution, infinite lifesteal, uncapped armor bypass, permanent corruption, sight-blocking clouds**.
9. Shared reuse: ElementAPI, transient modifier/state patterns, normal lifecycle, `PORTAL` profile, shared tooltip/tests.
10. Aspect-specific work: target categories, armor floor, boss immunity, risk/reward ownership, duration, reload-safe tests.

## 4. Forensic findings

- `DarknessBehavior` already owns the entire corruption kit: the `duality:corrupt_marked` metadata mark, **−15% × intensity armor shred on non-players only** (`DARKNESS_ARMOR_MODIFIER_UUID`, transient, reconciled on change), and **periodic wither damage** (1.0 × intensity per second). All removed cleanly on element removal.
- `ElementRegistry` Darkness: defaultDuration 100 ticks, `REFRESH`, priority 15, corrupt+offensive tags, DARK alignment.
- `WeaponStacks` per-target/per-wielder counters (cap + window, pruned on read, saved with the entity — reload-safe by construction) are the established state convention.
- `TridentAspectVfx` already routes DARKNESS → `ParticleTypes.PORTAL`.
- The item, ID, name, and tagline already existed; only binding, `implemented`, and passive/lore were missing.
- Shared validated hit path unchanged: one server/player/alive-gated `onHit` (melee) and one inside the projectile's successful-damage branch, FLYING-state-only entity acquisition (returning flight harmless).

**Design resolutions (§16.10):**
- **Target categories / armor floor:** untouched — armor shred applies to non-players only and is owned entirely by `DarknessBehavior`; Voidreaver performs no attribute mutation at all.
- **Boss immunity:** every damage path is an ordinary `hurt()` call — invulnerability frames and resistance apply; no execution logic exists anywhere in the behavior.
- **Risk/reward ownership:** the tithe must be *earned and re-earned* — the brand deepens only while the wielder keeps striking and lapses whole with the 200-tick window; sustained engagement is the risk, the rising toll the reward.
- **Permanent corruption:** excluded by the window expiry; nothing persists beyond it.

## 5. Implementation performed

### New: `src/main/java/com/ember/duality/trident/DarknessTridentAspectBehavior.java`

Final singleton implementing only `onHit` (no `soakKey`, no `onSoakSecond`).

**The passive (every validated hit, melee or thrown):** exactly one attributed canonical Darkness application —

```java
ElementAPI.apply(ElementApplication.fromAbility(
        target, ElementIds.DARKNESS, DARKNESS_INTENSITY, DARKNESS_DURATION_TICKS,
        owner, DARKNESS_TRIDENT_ABILITY_ID));
```

`DARKNESS_INTENSITY = 1`, `DARKNESS_DURATION_TICKS = 100` (registry default), ability ID `duality:primordial_trident_darkness`. `DarknessBehavior` owns the corrupt mark, armor shred, and wither tick; `ReactionManager` owns reactions.

**The brand and tithe (§16.2's bounded mark-and-payoff, §16.3's caps and expiry):**

```java
int brand = WeaponStacks.stacks(target, BRAND_KEY, owner.getUUID(), now);
if (brand > 0) {
    erode(owner, target, brand);
}
WeaponStacks.add(target, BRAND_KEY, owner.getUUID(), now, BRAND_MAX, BRAND_WINDOW_TICKS);
```

- Brand: key `duality_darkness_brand`, per-target/per-wielder, **cap 5, window 200 ticks**, deepened by one stack per hit and **never consumed** — it holds at the cap while strikes continue and lapses whole when they stop.
- The tithe: `erode` deals `EROSION_PER_STACK (0.5) × brand` as `indirectMagic(owner, owner)` direct damage — read **before** this hit's stack, so the first strike marks and collects nothing, the second collects 0.5, and the ramp tops out at **2.5 sustained**. On a successful `hurt`: `PORTAL` burst (8 particles, the Darkness signature) + `SOUL_ESCAPE` at 0.6f/0.7f.
- Deterministic — no roll anywhere. No lifesteal, no heal, no execute, no cloud, no area, no block, no spawned entity.

## 6. Identity / differentiation analysis

| Aspect | Gate | State shape | Payoff shape |
|---|---|---|---|
| Tideborn (arc) | random 15% | per-target 60t cooldown | flat 4.0 spike |
| Emberheart | none | stateless | element only |
| Stormcall (discharge) | random 25% | per-target 40t cooldown | flat 3.0 spike |
| Frostveil (shatter) | deterministic 3rd hit | per-target stacks, **consumed at cap** | 5.0 spike + reset |
| Worldshard (heavy) | deterministic wielder 100t cadence | wielder-side stamp, zero target state | flat 6.0 spike |
| **Voidreaver (tithe)** | **deterministic ramp** | per-target brand, **never consumed, capped 5, windowed** | **rising 0.5×brand, sustained 2.5** |

Voidreaver is the only Aspect whose payoff **scales continuously with prior commitment** — a ramp rather than a spike, on state that endures rather than resets. Not a reskin: no RNG (vs Tideborn/Stormcall), no threshold branch or consumption (vs Frostveil — pinned by test: no `WeaponStacks.clear(`, no `brand + 1 >=` branch), no wielder-side state (vs Worldshard — pinned by the per-target `stacks/add` shape). Pinned in `darknessDesignConstants`: brand cap ≠ rime cap, sustained toll ≤ 2.5.

## 7. Files changed

| File | Change |
|---|---|
| `src/main/java/com/ember/duality/trident/DarknessTridentAspectBehavior.java` | **new** |
| `src/main/java/com/ember/duality/trident/TridentAspect.java` | DARKNESS → behavior binding added (5 existing bindings untouched) |
| `src/main/java/com/ember/duality/trident/TridentAspectRegistry.java` | DARKNESS `implemented=true`; JavaDoc (sixth Aspect; three remaining) |
| `src/main/resources/assets/duality/lang/en_us.json` | 2 lines: `darkness_trident.passive`, `darkness_trident.lore` |
| `src/test/java/com/ember/duality/trident/DarknessTridentAspectBehaviorTest.java` | **new** (8 tests) |
| `src/test/java/com/ember/duality/trident/TridentAspectRegistryTest.java` | count 5→6, DARKNESS branch, `darknessDesignConstants` |
| `src/test/java/com/ember/duality/trident/TridentPresentationTest.java` | JavaDoc, `darknessPassiveIsTruthful` |

## 8. Runtime behavior changes

- Voidreaver Trident hits now: apply Darkness I for 100 ticks (DarknessBehavior corrupts, shreds non-player armor −15%, withers 1.0/s); each strike deepens the wielder's brand (cap 5, 200-tick window) and collects 0.5 × current brand stacks as bonus magic damage with portal/soul presentation.
- The other eight Aspects' runtime behavior is byte-identical (verified §14).

## 9. Test coverage

`DarknessTridentAspectBehaviorTest` (8): singleton/hit-only/constants; exactly one attributed DARKNESS application; the read→toll→deepen order verbatim with exactly one of each; **no consumption and no threshold branch** (Frostveil differentiation); toll is scaled indirectMagic with PORTAL presentation; determinism (no RNG tokens in code); §16.8 exclusions + §3 authority on comment-stripped code (no `MobEffects`/wither/armor attributes/`DarknessBehavior`/`heal(`/`kill(`/`setHealth`/LightningBolt forms/AoE/`setBlock`); shared dispatch exactly once; returning collision disabled. `darknessPassiveIsTruthful`: must claim Darkness, deterministic application, corruption, the brand, the *rising* tithe, elemental reactions; must not claim wither/armor/lifesteal/heal/execute/cloud/permanent/chance/shatter/arc/discharge/heavy/root/blind.

## 10. Focused test result

`com.ember.duality.trident.*` — **105 tests, 0 failures, first try** (97 from Phase 2.23 + 8 new).

## 11. Full suite result

`./gradlew --no-daemon --console=plain --rerun-tasks test` — **BUILD SUCCESSFUL (45s); 206 suites, 1,522 tests, 0 failures, 0 errors, 19 skipped** (Phase 2.23 baseline 205/1,512 + new suite (+8) and one test each in registry/presentation (+2)).

## 12. Build result

`./gradlew --no-daemon --console=plain build -x test` — **BUILD SUCCESSFUL** (14s).

## 13. git diff --check result

**Clean** (exit 0).

## 14. Protected-surface verification (SHA-256)

All UNCHANGED: `FireTridentAspectBehavior` (Emberheart), `WaterTridentAspectBehavior` (Tideborn, LOCKED), `LightningTridentAspectBehavior` (Stormcall), `IceTridentAspectBehavior` (Frostveil), `EarthTridentAspectBehavior` (Worldshard, vs Phase 2.23 baseline `d34b5db5…a7d5`), `PrimordialTridentItem`, `TridentStrikeEntity`, `TridentAspectVfx`, `ModNetwork`, production `primordial_trident.geo.json` and `.animation.json`.

## 15. Unrelated dirty-work verification

No `reset`/`checkout`/`clean`/`stash`/`restore`/commit/push. The pre-existing dirty tree is untouched. Phase 2.24 changes are confined to the seven files in §7; the lang diff's other trident lines are pre-existing Phase 2.8–2.23 uncommitted work.

## 16. LIVE-WORLD VERIFICATION status

**Not performed.** No Minecraft client/server was launched. All claims are source-contract and suite verified only.

## 17. UNVERIFIED items

- The tithe's feel (ramp 0→2.5 over 6+ hits, SOUL_ESCAPE at 0.6f/0.7f) and the brand's decay pacing (200-tick window) are source-contract verified only.
- Darkness reaction pairings were not exercised with a Voidreaver-specific scenario; the reaction suites ran green in the full suite, but only the application entering the canonical pipeline is pinned here.
- Brand persistence across save/reload relies on `WeaponStacks` persistent-data semantics (own coverage exists); no Voidreaver-specific reload case was added.
- Tooltip rendering of the two new lang lines verified by JSON presence + gating logic, not visually.

## 18. DEFERRED items

- No Aspect-specific active (§16.4 permits passive-only; the shared charge/throw/return remains the active).
- No sacrifice/self-cost mechanic — §16.1's "sacrifice" fantasy is honored through the re-earned ramp (risk = sustained engagement to keep the brand alive), not an invented self-harm mechanic the design does not document.
- No execution, lifesteal, sustain, sight-blocking cloud, block corruption, or armor interaction — §16.8 exclusions.
- The "armor-pressure concept" alternative of §16.2 — armor shred is wholly owned by `DarknessBehavior`; no Aspect-side shred was added.

## 19. Final verdict

**PASS.** Voidreaver is the sixth fully implemented Aspect: one canonical attributed Darkness application per validated hit (DarknessBehavior owns corrupt/armor/wither, ReactionManager owns reactions) plus a deterministic deepening brand — per-target/per-wielder, capped at 5, 200-tick clean expiry, never consumed — that pays a rising tithe of 0.5 × brand stacks as direct magic damage, sustained at most 2.5 per hit. Focused suite (105 tests), full deterministic suite (206/1,522/0/19), build, `git diff --check`, and all protected-surface hashes are green. Tideborn, Emberheart, Stormcall, Frostveil, Worldshard, the production model, shared lifecycle/networking, and the unrelated dirty tree are untouched.
