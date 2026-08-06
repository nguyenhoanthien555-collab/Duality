# Sprint 35 — Phase 3: Gameplay Balance Fixes (R5, D3)

Both defects were first recorded in `SPRINT_34_REPORT.md` §8 and deferred there pending a design
decision. This document records the decision and the repair for each.

---

## 1. R5 — Element-specific relic damage became generic melee damage

### 1.1 Root cause

`ElementDamageEffectType` answers two different questions from one params bag:

| Path | Question | Element scope consulted? |
|---|---|---|
| `contributeMultiplier` | how much to add to *this element's* skill damage | **yes** — `ElementScope.matches` |
| `collectAttributes` | what passive `ATTACK_DAMAGE` modifier to apply | **no** — only `affects_melee` |

`affects_melee` defaulted to `true` unconditionally, and no content anywhere sets it. So every
element-scoped bonus also emitted an `ATTACK_DAMAGE MULTIPLY_BASE` modifier. A relic advertising
"+15% Darkness Damage" raised damage from a plain sword swing against every target — including
targets with no elemental involvement at all.

This is not a tooltip mismatch. The tooltip read the *same* flag, so it also stayed silent: the line
rendered as "+15% Darkness Damage" with no "(spells only)" qualifier, which was accurate about what
the engine did and inaccurate about what the words mean.

### 1.2 Why an attribute modifier cannot be element-scoped

`ATTACK_DAMAGE` is applied by vanilla to every melee swing. A swing carries no element, so there is
nothing for `ElementScope.matches` to test against at the point the modifier applies. The scope
cannot be enforced later — the modifier is already unconditional by the time damage is computed.

The only honest options are therefore: emit the modifier, or don't.

### 1.3 Fix applied

The default for `affects_melee` is now **scope-dependent** rather than constant:

```java
private static boolean affectsMelee(@Nonnull EffectParams params) {
    return params.getBoolean("affects_melee",
            ElementScope.isUniversal(params.getString("element", "")));
}
```

- `balanced` / `universal` → still contributes melee. This scope genuinely covers everything, so
  the unconditional modifier is truthful.
- `light`, `dark`, `darkness`, or a namespaced element id → contributes **no** melee modifier. The
  bonus reaches that element's skills only.
- Authored content may still set `affects_melee` explicitly in either direction; only the default
  changed.

`collectAttributes` and `describe` both call the one helper, so the tooltip and the applied modifier
cannot disagree. Affected relics now render "(spells only)" automatically.

### 1.4 Blast radius — measured, not estimated

22 `relicDamage(...)` declarations in `ArtifactEffectRegistry`:

| Scope | Count | Melee modifier after fix |
|---|---|---|
| `universal` | 9 | kept |
| `light` | 4 | **removed** |
| `dark` | 4 | **removed** |
| `balanced` | 3 | kept |
| `darkness` | 2 | **removed** |

**10 of 22 lose their melee contribution. 12 keep it by design.**

Legacy artifact path (`EquipmentEffectResolver.convertLegacy` → `DAMAGE_BONUS`) behaves the same
way: `darkness_damage`, `light_damage`, `darkness_damage_epic`, `light_damage_epic` lose melee;
`balanced_damage` keeps it.

### 1.5 Honest limitation — the melee ceiling is NOT lowered

Sprint 34 recorded R5's worst case as **+78% uncapped melee** across 5 relic slots. That ceiling
**survives this fix**, because enough universal/balanced relics exist to fill all five slots:

`0.18` (universal) + `0.15` (universal) + `0.15` (universal) + `0.15` (balanced) + `0.15` (balanced)
= **+78%**.

R5 was a *scope correctness* defect: a bonus that names an element no longer silently applies to
untyped melee. It was never a stacking cap. The uncapped magnitude is **D10** (duplicate-behaviour
stacking is unbounded, `SPRINT_34_REPORT.md` §8), which is a separate defect and was not in Phase 3
scope. It remains open and is the strongest candidate for Sprint 35 Part 2.

---

## 2. D3 — Defense bonus granted armor points instead of defensive scaling

### 2.1 Root cause

```java
register("defense_bonus",        new ArtifactEffect(DEFENSE_BONUS, 0.10, "neutral"));
register("defense_bonus_strong", new ArtifactEffect(DEFENSE_BONUS, 0.15, "neutral"));
```
```java
case DEFENSE_BONUS -> attribute("minecraft:generic.armor", value, "ADDITION", "arm");
```

Percentage-shaped magnitudes (`0.10`, `0.15`) were spent as **flat armor points**. `defense_bonus`
granted **0.1 of one armor point**, against a leather chestplate's 3 and a netherite chestplate's 8
— roughly a fiftieth of the advertised value, across **10 artifact declarations** (6 `defense_bonus`,
4 `defense_bonus_strong`).

### 2.2 Determining the intended design

Sprint 34 stated the fix "differs entirely between the two readings" and required the design
decision first. The decision is not a matter of taste here — the player-facing text already
specifies it, in two independent places that agree:

| Source | Text |
|---|---|
| `patchouli .../items/artifacts.json` | "Warden Heart … **+5% Defense**" |
| `patchouli .../items/artifacts.json` | "Saint's Broken Halo — +5% Light Damage, **+5% Defense**" |
| `patchouli .../items/artifacts.json` | "Warrior's Last Oath — **+5% Defense**, +5% Light Damage" |
| `patchouli .../items/sacred_books.json` | "The Golden Gospel … **+5% Defense**" |

Every description states a **percentage**. None states armor points. Where the same content wants
armor points it says so explicitly and uses a different effect — `armor_toughness` (`2.0`),
and the resonance bonuses which read "+4 Armor" / "+8 Armor".

The Design Bible has no chapter specifying defensive stat mechanics, so the shipped player-facing
text is the governing specification.

### 2.3 Options considered

| | Option | Behaviour | Verdict |
|---|---|---|---|
| **A** | Keep `generic.armor`, rescale values to armor points (`0.10` → e.g. `2.0`) | Flat armor points | **Rejected** |
| **B** | Map to proportional incoming-damage reduction | −10% damage taken | **Chosen** |
| **C** | New dedicated `defense` effect type | −10% damage taken | Rejected as redundant |

**Why A was rejected.** It contradicts four shipped descriptions, and it cannot deliver a stated
percentage even if rescaled: vanilla armor has diminishing returns, its value depends on what armor
the player already wears, and several damage types bypass armor entirely. "+5% Defense" and "+2
Armor" are not the same promise, and the content asks for the former.

**Why C was rejected.** `DamageScaleEffectType` on `DAMAGE_TAKEN` already does exactly this job —
its own javadoc documents scaling incoming damage as the supported drawback direction, and
`saint_halo` already uses a `DAMAGE_TAKEN` trigger in shipped content. A new type would be a second
implementation of an existing verb, against the engine's stated rule that adding content must not
require new engine vocabulary.

### 2.4 Fix applied

```java
case DEFENSE_BONUS -> defense(value);

private static EquipmentEffect defense(double value) {
    return EquipmentEffect.builder(DamageScaleEffectType.ID)
            .trigger(EquipmentTrigger.DAMAGE_TAKEN)
            .param("factor", 1.0 - value)
            .build();
}
```

`defense_bonus` → `factor 0.90` (−10% damage taken). `defense_bonus_strong` → `factor 0.85` (−15%).

Reuses the existing type, trigger, and dispatch path; no new engine vocabulary. `DamageInteraction`
already clamps at zero, and `EquipmentEventBridge.onLivingHurt` already writes the modified amount
back to the event, so no plumbing changed.

The stale `// + armor points` comment on `ArtifactEffectType.DEFENSE_BONUS` was corrected to
`// +% incoming damage reduction`, and the `DAMAGE_BONUS` comment was corrected from
`+% attack damage` to `+% damage for the declared element` to match R5.

### 2.5 Tooltips

`DamageScaleEffectType.describe` reads `factor` against the trigger and already renders an incoming
reduction correctly, styling it as a benefit rather than a drawback because `incoming == (factor >
1.0)` is false. Affected artifacts now render a defensive line where previously they rendered a
near-zero armor line.

### 2.6 Balance note — this is a real power increase

These 10 artifacts previously delivered ~1/50th of their stated defensive value. They now deliver
the full stated value. That is a deliberate buff to bring behaviour in line with published text, not
a neutral refactor.

D10 applies here too: multiple `defense_bonus` artifacts stack multiplicatively via
`DamageInteraction.multiply` with no cap. Three `defense_bonus_strong` would give
`0.85³ ≈ 0.61`, i.e. −39% damage taken. Multiplicative composition means it approaches but never
reaches immunity, so this is bounded in kind, not in magnitude. Recorded for Sprint 35 Part 2
alongside D10.

---

## 3. Files modified

| File | Change |
|---|---|
| `equipment/effect/builtin/ElementDamageEffectType.java` | R5: scope-dependent `affects_melee` default via shared `affectsMelee` helper; javadoc |
| `equipment/EquipmentEffectResolver.java` | D3: `DEFENSE_BONUS` → `damage_scale` on `DAMAGE_TAKEN`; new `defense()`; import |
| `artifact/effect/ArtifactEffectType.java` | Corrected stale `DEFENSE_BONUS` and `DAMAGE_BONUS` comments |

No new classes. No changes to `ArtifactEffectRegistry` content values — both fixes are engine-side,
so authored magnitudes are reinterpreted rather than rewritten.
