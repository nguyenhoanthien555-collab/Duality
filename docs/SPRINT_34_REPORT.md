# Sprint 34 — Unified Effect Engine

**Status:** Complete
**Date:** 2026-08-05
**Scope:** D6 (curses made mechanical), D7 (dead profile fields removed)
**Build:** `BUILD SUCCESSFUL` — 0 errors, 13 warnings (all pre-existing deprecation notices)

---

## 1. Root Cause

Two defects shared one origin: **behaviour was declared in one place and enforced in another, or nowhere at all.**

**D6 — curses were fiction.** Eleven artifacts declared a drawback in their tooltip. None was enforced. The tooltip promised a cost the code never charged.

**D7 — dead profile fields.** `ArtifactProfile.stackable` was declared, defaulted, and never written or read. `EquipmentProfile.getConfig()` was a *required* interface method with zero writers and zero readers on both implementations — its javadoc ("Previously unreachable on both profiles; now readable") described a capability nothing used, and every future equipment family would have been forced to stub it.

---

## 2. Architecture Decisions

### The curse text is the mechanic

`CurseEffectParser` parses the authored curse string into typed effects once, at registration, inside `EquipmentEffectResolver.resolve` — the same pass that resolves every other effect. Hand-wiring eleven curses would have created eleven second definitions free to drift from their tooltips. Parsing makes the tooltip the literal source: text and behaviour cannot disagree because there is only one of them.

A clause must lead with a percentage to be mechanical. Narrative curses parse to nothing and are implemented as typed effects on their own profile, keeping the parser a convenience for regular forms rather than a general-purpose language. A percentage naming something unrecognised logs a warning rather than failing silently.

### Dispatch at existing funnels, never a parallel path

- **Resistance curses** are read in `ResistanceManager.calculateMultiplier`, the single funnel every elemental damage path already passes through. Added as a fifth layer inside `rawMultiplier`, so the existing `Math.min(10.0f, Math.max(0.0f, …))` clamp still governs.
- **Healing curses** are read in a new `LivingHealEvent` handler in `EquipmentEventBridge`. It **scales** `event.getAmount()` rather than replacing it, so it composes multiplicatively with the pre-existing soul-corruption heal subscriber at `DualityCapability:475` instead of racing it.

### `EffectStateStore` — new engine vocabulary, not a special case

`saint_halo` reads *"Taking damage reduces Light power"* — a triggered, temporary state, not a static penalty. A cooldown answers *"may this fire yet?"*; nothing answered *"did something happen recently?"*. `EffectStateStore` is the sibling of `EffectCooldownStore` that does, with `MarkStateEffectType` writing and `StateActiveCondition` reading. This buys "after being hit", "after casting", "after killing" for all future content rather than serving one artifact.

Markers are keyed by player and qualified by source item, timed against level game time, and deliberately **not** persisted across logout — transient combat state should not survive a session boundary.

### `EquipmentTrigger` stayed closed

Two constants added — `ELEMENT_RESISTANCE` and `HEALING_RECEIVED` — each paired with a real dispatch site, honouring the enum's own contract that "adding a constant here is an engine-level change and must be paired with a dispatch site."

### Silent effects

Curse-derived effects self-describe through `EquipmentEffectType.describe`, while the curse already renders its own `Curse:` line — so each drawback would have printed twice. The `.silent()` flag on `EquipmentEffect` suppresses the generated line at the rendering site in `EquipmentTooltip`, fixing the duplication structurally rather than per-effect.

---

## 3. Curse Coverage

All 11 declared curses are now mechanical.

| Kind | Count | Artifacts | Mechanism |
|---|---|---|---|
| Elemental resistance | 8 | `shadow_fragment`, `dark_amulet`, `the_isolation`, `holy_emblem`, `sunfire_emblem`, `holy_crest`, `golden_gospel`, `elemental_core` | `CurseEffectParser` → `ElementResistancePenaltyType` → `ResistanceManager` |
| Healing | 1 | `abyssal_crown` | `CurseEffectParser` → `HealingPenaltyEffectType` → `LivingHealEvent` |
| Bespoke | 2 | `saint_halo`, `warrior_oath` | Typed effects declared on the profile |

Scope words resolve by **alignment**, not by single element: `-10% Light Resistance` covers all light-aligned elements. `the_isolation` declares two comma-separated clauses (`-5% Light Res, -5% Dark Res`) and parses to two effects.

---

## 4. Files Changed

**New (7)**
`CurseEffectParser`, `EffectStateStore`, `ElementResistancePenaltyType`, `HealingPenaltyEffectType`, `MarkStateEffectType`, `StateActiveCondition`, `HealthBelowCondition`

**Modified (9)**
`EquipmentTrigger` (2 constants) · `EquipmentEffectEngine` (`resistanceModifier` query; state prune/clear wiring) · `ResistanceManager` (fifth multiplier layer) · `EquipmentEventBridge` (`LivingHealEvent`) · `EquipmentEffectResolver` (one line — curse parse) · `BuiltinEquipmentEffects` (5 registrations) · `ArtifactEffectRegistry` (`saint_halo` rewrite, `warrior_oath`) · `EquipmentEffect` (`silent` flag) · `EquipmentTooltip` (silent guard)

**Dead code removed (3)**
`ArtifactProfile` (`stackable` field, getter, builder field, builder method; `config` field, getter, builder) · `RelicProfile` (same config removal) · `EquipmentProfile` (`getConfig()` interface method, `Map` import)

---

## 5. Compatibility Impact

No save format, packet, or registry-name changes.

One contained breaking change: `EquipmentProfile.getConfig()` was removed from the interface. Only two classes implement `EquipmentProfile`, both updated. Boss, Elite, WorldEvent, Combat, Sound, VFX and UI profiles are unaffected — they carry their own typed `getConfig(String, Class<T>)`, which stays and is genuinely used (`CombatManager:226` reads `elite_id`).

---

## 6. Performance Impact

| Path | Cost |
|---|---|
| `ResistanceManager` | Non-players pay one `instanceof` and return. Wearers pay one pass over their effect list per elemental hit. |
| `LivingHealEvent` | Early-outs on `abs(modifier) < 1e-6`; unaffected players pay one comparison. |
| `EffectStateStore` | `ConcurrentHashMap`; pruned on the existing `onEquipmentPoll` tick (`POLL_INTERVAL = 40`). No new timer. |
| `CurseEffectParser` | Runs once at registration. Zero per-tick regex cost. |

Any `TICK`-triggered mob effect must exceed the 40-tick poll interval or it will visibly flicker. `warrior_oath` uses duration 60.

---

## 7. Compile Result

```
BUILD SUCCESSFUL
0 errors
13 warnings
```

All 13 are the same pre-existing `ResourceLocation(String, String)` deprecation notice across `ArtifactEffectRegistry`, `EquipmentEffectEngine`, and 11 effect-type classes. None was introduced by this sprint's logic; they are a Forge-wide migration item.

---

## 8. Balance Findings — Reported, Not Changed

Per the balance rule, these are recorded for a decision rather than silently altered.

### Invented numbers in this sprint

Two tooltips specify *what* happens but not *how much*. I authored the magnitudes and flag them as unvalidated:

| Artifact | Tooltip | Authored value | Basis |
|---|---|---|---|
| `saint_halo` | "Taking damage reduces Light power" | −15% Light, 100-tick window | None — pure authorship |
| `warrior_oath` | "Cannot retreat below 30% HP" | Slowness IV below 0.30 HP, duration 60 | 0.30 from the text; amplifier and duration invented |

### D3 — `defense_bonus` is off by roughly two orders of magnitude

`ArtifactEffectRegistry:42-43` registers `defense_bonus` at `0.10` and `defense_bonus_strong` at `0.15`. `EquipmentEffectResolver:79` maps `DEFENSE_BONUS` to `minecraft:generic.armor` with operation `ADDITION`. These are percentage-shaped values applied as **flat armor points**: `defense_bonus` grants 0.1 armor, against a leather chestplate's 3 and a netherite chestplate's 8. Used across 10 artifact declarations — 6 of `defense_bonus`, 4 of `defense_bonus_strong`. If the intent is +10% damage reduction, this needs a multiplier path rather than an attribute modifier.

### R5 — relic damage bonuses apply to melee regardless of element

`ElementDamageEffectType.collectAttributes` (line 63) checks only the `affects_melee` flag, never the element scope, then emits an `ATTACK_DAMAGE MULTIPLY_BASE` modifier. A relic advertising "+15% Darkness Damage" therefore also grants +15% melee against every target. With 5 relic slots (`CuriosSetup`, `duality_relic`, `.size(5)`) and the highest available values (0.18 + 0.15 + 0.15 + 0.15 + 0.15), the ceiling is **+78% melee**, uncapped. The modifier slug is `"eledmg_" + element`, so different elements produce distinct modifiers and none collapse.

### D10 — duplicate-behaviour stacking is unbounded

`EquipmentEffectEngine.ACTIVE` is a `Set<ResourceLocation>`, so the *same item id* cannot double-count, but distinct items declaring the same effect stack additively with no cap and no diminishing return.

### Open, previously recorded

Profile-versus-`ModTooltips` text conflicts, and the affinity/alignment-weight drift list.

---

## 9. Next Recommended Step

**Resolve D3.** It is the highest-value item outstanding: 10 artifact declarations currently deliver roughly 1/50th of their apparent defensive value, and unlike the curses this is a live number players already build around. It needs a design decision first — whether `defense_bonus` means armor points or a damage-reduction percentage — because the fix differs entirely between the two readings.

R5 is a close second and is arguably the more severe balance issue, but it is a smaller change: gating `collectAttributes` on the element scope, or setting `affects_melee` false for element-scoped relics.

---

# Future Backlog — Design Only

The following are **not** Sprint 34 deliverables. Nothing below is implemented, and no code, asset, registry, packet, recipe or texture was modified for them.

## Backlog Item A — Aethernox Bow Rework

**Status: PLAN ONLY**

### 1. Infinite Energy Bow
- Remove the requirement for arrows in the player's inventory.
- The bow generates its own Energy Arrow projectile.
- The Infinity enchantment should not be required.

### 2. Charge Time
- Reduce full charge time: **3.5 seconds → 2.0 seconds**.

### 3. Charge Feedback
On reaching full charge:
- Play a short "ting" notification sound.
- Make readiness immediately obvious.

### 4. Charge Visual Effects
Charge should visually build over time:
- Progressive glow
- Light particles
- Energy flowing through the bow
- Stronger effect approaching full charge

### 5. Full Charge Effects
At full charge:
- Light flash
- Particle burst
- Energy ring
- Brighter bow glow

### 6. Projectile Feedback
Fully charged shots should have:
- Stronger trail
- Stronger impact VFX
- Stronger release SFX

### 7. Gameplay Goal
The weapon should feel like it is **accumulating divine energy**, not simply holding right click.

## Backlog Item B — Balance Gauge Restoration

**Status: PLAN ONLY**

The Alignment / Balance system must be restored **end-to-end**. Do not assume only the HUD is broken — verify the entire pipeline.

Audit checklist:
- Player Capability
- Balance Manager
- Alignment calculations
- Save / Load
- Network sync
- HUD rendering
- Gameplay integration
- Element interactions
