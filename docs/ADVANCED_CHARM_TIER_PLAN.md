# Advanced Charm Tier — Design Plan

> **SUPERSEDED — 2026-08-16. Do not implement from this document.**
>
> A charm tier ladder shipped, but not the one proposed here. What is in the code now:
>
> | This document proposed | What shipped |
> |---|---|
> | Tier as one integer in NBT, 9 registrations (§3, §17) | One registered item per rung: 9 elements × 5 rungs = 45, which DB17 §4.1 point 3 explicitly permits |
> | Lesser / Standard / Greater / Radiant-Abyssal / Transcendent (§3) | `ElementCharmTier.BASIC / IMPROVED / ADVANCED / SUPERIOR / MASTERWORK` |
> | Higher tiers cost **more** mana, 1.00× → 1.45× (§6) | Higher tiers cost **less**, 1.00× → 0.80×, and the same for cooldown, 1.00× → 0.75× |
> | No cost or cooldown hook exists (§6, §7) | Both exist: `ElementSkillContext.withCharmEfficiency` carries them, `PlayerSkillController` applies the mana one, `ElementSkillExecutor` applies the cooldown one at the single resolution point, both clamped to `(0, 1]` with a one-tick floor |
> | `wind_charm` does not exist (§1) | It does, with a full ladder |
> | Tier IV/V gated on `PlayerProgressionData` milestones and boss kills (§4) | Gated on materials only, through `ElementCharmUpgradeRecipe` |
>
> §1's "current state" table is stale on every row it shares with the table above. The parts of this
> document that still hold are the *principles*, not the numbers: clamp at the funnel rather than at each
> contributor (§7), no per-tier skill JSON (§13), no alignment gating of tier access (§10), reactions stay
> tier-agnostic (§5.3), and no mutual scaling with a future Weapon Mastery (§9). Those were followed.
>
> Everything below is preserved as the original unimplemented proposal, for the reasoning rather than the
> prescriptions.

---

**Status:** DESIGN ONLY — nothing in this document is implemented
**Date:** 2026-08-05
**Depends On:** `DesignBible/17_ELEMENT_CHARM_SYSTEM.md`
**Sprint:** Not scheduled. Task 6 of Sprint 34 was plan-only by instruction.

> No Java, JSON, registry, packet, recipe, texture or asset was created or modified to produce this document. Every "current state" claim below was verified against the codebase; every proposal is explicitly marked as a proposal.

---

## 1. Current State (verified)

Understanding what exists is the precondition for planning what comes next.

| Fact | Evidence |
|---|---|
| 8 Element Charms exist, one skill each | `ModItems:178-193` |
| Charm rarities are `RARE` ×6 and `EPIC` ×2 (Light, Darkness) | `ModItems:178-193` |
| **No `wind_charm` exists**, though WIND is a fully registered element | `ElementIds:23,37`; absent from `ModItems` and from `data/curios/tags/items/duality_element_charm.json` |
| Charms occupy `duality_element_charm`, size 2 (G = slot 0, H = slot 1) | `CuriosSetup`, `ELEMENT_CHARM_SLOT`, `.size(2)` |
| `ElementCharmItem` holds exactly `elementId` + `skillId`, both final | `ElementCharmItem:36-46` |
| **Charms have no tier, level, or upgrade concept whatsoever** | `ElementCharmItem` — no NBT, no level field |
| `ElementCharmItem` deliberately does *not* extend `ArtifactItem`, so no alignment equip restriction applies | `ElementCharmItem` class javadoc |
| Skill stats live in JSON, not on the charm | `data/duality/duality/skills/*.json` |
| Skill JSON already carries `cooldown_ticks`, `mana_cost`, `cast_time_ticks`, `base_damage`, `range`, `radius` | `fireball.json` |
| Mana: max 100.0, regen 0.1/tick (2.0/sec) | `PlayerSkillState:17-18` |
| Mana is consumed as a flat subtraction; **no multiplier hook exists** | `PlayerSkillController:86-92` |
| Cooldown is set from the skill's flat value; **no multiplier hook exists** | `PlayerSkillController:107` |
| `EffectCooldownStore` is a separate system for equipment effects, unrelated to skill cooldowns | `equipment/effect/EffectCooldownStore` |
| Progression tracks counters and milestones, not levels | `PlayerProgressionData:19-32` |
| **Weapon Mastery does not exist anywhere in the codebase** | No match for `mastery` / `weapon_mastery` under `src/main/java` |

### Two gaps this plan must confront

1. **Design Bible 17 §4.2 defines five charm rarity bands** (Common/Uncommon, Rare/Epic, Legendary). Only Rare and Epic are populated. There is no Legendary charm and no low tier.
2. **There is no cost or cooldown scaling hook.** Every mana and cooldown value is read flat from skill JSON and applied directly. Any tier system that modifies cost or cooldown requires a *new* engine hook. This plan must say so plainly rather than assume one exists.

---

## 2. Design Goals

1. **Tier must be data, not a new item per tier.** A `Fire Charm II` should not be a separate registered item. Eight elements × five tiers = 40 registrations is exactly the "endless expansion" Design Bible 17 §8.3 explicitly rejects.
2. **Preserve the two-slot constraint.** Tiers deepen a chosen pair; they never widen the bar. This is the core of DB17 §5.1 "Tactical Restraint".
3. **Tier is a vertical axis; element is horizontal.** Upgrading Fire must never make Water obsolete. Reaction play (DB17 §6) must remain the primary source of depth.
4. **No morality gate.** DB17 §1.1 is explicit that neither alignment is superior. Tier progression must not favour Light or Dark.
5. **Tooltip is the contract.** Following Sprint 34's rule: whatever a tiered charm's tooltip states must be what the engine executes, derived from one source.
6. **Additive to the existing engine.** Reuse `EquipmentEffectType` / `EquipmentTrigger` / `ConditionSpec` vocabulary rather than building a parallel charm-effect system.

---

## 3. Tier Progression (proposal)

Five tiers, named to align with the existing rarity vocabulary already in `EquipmentRarity` rather than inventing a parallel ladder.

| Tier | Name | Rarity band | Intended role |
|---|---|---|---|
| I | Lesser | COMMON / UNCOMMON | Entry skill, weak numbers — currently missing from the game |
| II | Standard | RARE | Where all 6 elemental charms sit today |
| III | Greater | EPIC | Where Light/Darkness charms sit today |
| IV | Radiant / Abyssal | LEGENDARY | First tier granting a *secondary* property, not just bigger numbers |
| V | Transcendent | MYTHIC | Boss-exclusive; one signature modifier per element |

**Critical design point:** tiers I–III should be **numbers only** (damage, radius, cost, cooldown). Only tier IV introduces qualitative change. This keeps the upgrade path legible and prevents every tier from needing bespoke engine work.

**Storage proposal:** a single integer on the charm's NBT, read by `ElementCharmItem`. Not a new item per tier. This keeps 9 registrations (8 existing + wind) instead of 45.

---

## 4. Unlock Requirements (proposal)

Tier gating should hang off `PlayerProgressionData`, which already tracks the right shape of data — counters and milestones — rather than requiring a new level system.

| Tier | Proposed gate | Existing field it could use |
|---|---|---|
| I → II | Craft or loot the base charm | none needed |
| II → III | A milestone for elemental skill usage | `milestones` (Set<String>) |
| III → IV | Boss kills | `getBossKills(bossId)` |
| IV → V | Boss-exclusive drop, not craftable | `bossRelicsObtained` |

**Open decision:** whether progress is per-element (Fire mastery unlocks Fire III) or global (any progress unlocks any element's III). Per-element is more satisfying and better matches the collectible framing of DB17 §4.1, but requires a new per-element counter — `PlayerProgressionData` has no per-element map today. This is a real cost and should be a conscious choice, not discovered mid-implementation.

---

## 5. Balance Philosophy

1. **Sub-linear power, linear cost.** Each tier should add roughly +15–20% effect while material cost roughly doubles. Tier V must not be mandatory to clear content.
2. **Tier IV/V buy *utility*, not raw damage.** A tier V Fire charm should change *how* Fire plays (larger swirl surface, longer affliction) rather than simply hitting harder — otherwise tier collapses into a damage race.
3. **Reactions stay tier-agnostic.** A tier I charm must still trigger every reaction in DB17 §6 at full effect. Reactions are the skill expression; locking them behind tiers would make low-tier play feel broken rather than weak.
4. **Numbers in this document are placeholders.** Following Sprint 34's balance rule, every figure here is authored, unvalidated, and must be playtested before it ships. They exist to make the shape of the curve discussable, not to be copied into JSON.

---

## 6. Mana Scaling

**Blocking constraint, stated plainly:** `PlayerSkillController:86-92` reads `skill.getManaCost()` and subtracts it. There is no multiplier, no modifier list, no hook. **Mana scaling cannot be implemented without a new engine seam.**

Two candidate approaches:

| Approach | Mechanism | Trade-off |
|---|---|---|
| **A — Effective-cost hook** | Introduce a single resolution point that returns the effective mana cost for (player, skill), consulted by `PlayerSkillController` | One new seam; mirrors how `ResistanceManager.calculateMultiplier` became the single funnel for resistance in Sprint 34. Preferred. |
| **B — Per-tier skill JSON** | A separate skill definition per tier, each with its own `mana_cost` | No engine change, but multiplies skill files 5× and re-creates the drift problem Sprint 34 removed. Rejected. |

**Recommendation:** Approach A, and it should be built *before* any tier content, as its own small sprint. Proposed curve — higher tiers cost *more*, so tier is a commitment rather than pure upside:

| Tier | Mana multiplier |
|---|---|
| I | 0.85× |
| II | 1.00× |
| III | 1.15× |
| IV | 1.30× |
| V | 1.45× |

This intentionally inverts the usual "upgrade = strictly better" pattern: a tier V charm hits harder but drains a 100-mana pool faster, which makes the 2-slot pairing decision (DB17 §5.2) meaningfully harder.

---

## 7. Cooldown Scaling

Same constraint: `PlayerSkillController:107` calls `ElementSkillCooldownManager.setCooldown(player, skillId, skill.getCooldownTicks())` with a flat value. No hook exists.

Proposed effective-cooldown resolution point alongside the mana one, ideally in the same sprint so both seams follow one pattern.

| Tier | Cooldown multiplier |
|---|---|
| I | 1.15× |
| II | 1.00× |
| III | 0.92× |
| IV | 0.85× |
| V | 0.78× |

**Floor requirement:** a hard minimum cooldown must be enforced regardless of stacking, or tier V plus any future cooldown-reduction source trends toward zero. Sprint 34's resistance clamp (`Math.min(10.0f, Math.max(0.0f, …))`) is the precedent to follow — clamp at the funnel, not at each contributor.

**Note:** `EffectCooldownStore` is *not* the system to extend here. It governs equipment effect cooldowns and is keyed by player/item/effect-slot. Skill cooldowns are `ElementSkillCooldownManager`. These must stay separate; merging them would couple two unrelated lifetimes.

---

## 8. Upgrade Materials

Materials should reuse the existing economy. The following all exist today in `ModItems` and need no new registration:

`LIGHT_PIECE`, `DARK_PIECE`, `GREATER_ESSENCE`, `RELIC_FRAGMENT`, `SHADOW_FRAGMENT`, `DRAGON_ESSENCE`, `DUALITY_FRAGMENT`, `ORIGIN_FRAGMENT`, `ECLIPSE_FRAGMENT`, `CORRUPTED_ESSENCE`, `BLESSED_ESSENCE`, `SOLAR_ESSENCE`, `CHRONO_FRAGMENT`

Proposed sourcing, chosen to keep tier progression alignment-neutral per DB17 §1.1:

| Upgrade | Proposed cost |
|---|---|
| I → II | Element-appropriate vanilla material + `GREATER_ESSENCE` |
| II → III | `GREATER_ESSENCE` ×2 + one `LIGHT_PIECE` **and** one `DARK_PIECE` |
| III → IV | `DUALITY_FRAGMENT` + `ECLIPSE_FRAGMENT` |
| IV → V | Boss-exclusive material; not craftable |

Requiring **both** a Light and a Dark piece at the II → III step is deliberate: it makes the upgrade path itself express the mod's thesis that neither alignment is superior, and prevents a Light-dominant player from having a cheaper progression than a Dark-dominant one.

**Open question:** whether upgrading consumes the charm in place (preserving NBT) or produces a new stack. In-place is better for a future "charm remembers its history" feature; new-stack is simpler. This affects recipe type choice and should be decided before implementation.

---

## 9. Interaction with Weapon Mastery

**Weapon Mastery does not exist in this codebase.** Grep for `mastery` and `weapon_mastery` under `src/main/java` returns nothing. No levels, no XP, no thresholds.

I will not design against an imaginary system. Two honest positions:

1. **If Weapon Mastery is never built:** charm tiers stand alone, gated by `PlayerProgressionData` as in §4. Nothing in this plan depends on mastery.
2. **If Weapon Mastery is built later:** the correct interaction is that mastery affects *melee and weapon* performance while charm tier affects *skill* performance, and the two should meet in exactly one place — a shared progression currency or milestone set — rather than each scaling the other. Mutual scaling between two progression systems compounds multiplicatively and is the fastest route to an unbalanceable curve.

**Recommendation:** design charm tiers to be complete without mastery. Treat any future mastery interaction as a separate, later decision. Do not add mastery hooks speculatively.

---

## 10. Interaction with Alignment

Alignment currently works through `Dominance`, cached per player in `AlignmentManager`, derived by counting equipped items by affinity. `AlignmentManager` can forbid wearing an item whose affinity opposes the player's Dominance.

Critically, `ElementCharmItem` **deliberately opts out** of that restriction — its class javadoc states it does not extend `ArtifactItem` precisely so a Light-dominant player can use a Dark-aligned charm, per DB17 §1.1.

**This must be preserved at every tier.** A tier V Darkness charm must remain usable by a Light-dominant player. Gating high-tier charms by alignment would directly contradict the Design Bible's central thesis.

**Permitted interaction:** alignment may affect *flavour and reaction synergy*, and may make certain pairings more effective situationally, but must never gate access or make one alignment's tier ladder cheaper.

**Open question:** should equipping a tier IV/V charm contribute `AlignmentWeight` the way artifacts do? Currently charms contribute nothing to Dominance. Making high-tier charms shift alignment is thematically attractive but would mean equipping a strong Darkness charm could lock the player out of Light artifacts — an unpleasant, non-obvious interaction. Default recommendation: **no**, charms stay alignment-neutral in weight.

---

## 11. Interaction with Artifacts

Artifacts and charms are separate slots (`duality_artifact` size 3, `duality_element_charm` size 2) and separate profile families. They already interact through the unified effect engine:

- `ElementDamageEffectType` on `SKILL_DAMAGE` means an artifact's element-scoped damage bonus already boosts charm skills.
- Sprint 34's `ElementResistancePenaltyType` means an artifact curse already weakens the wearer against elements.

**Tier should not add a new interaction path.** A tiered charm's higher base damage flows through the same `SKILL_DAMAGE` funnel that artifacts already contribute to. That is the correct design — one funnel, many contributors.

**Risk to watch:** artifact bonuses are additive fractions with no cap (see Sprint 34 finding D10). A tier V charm's higher base multiplied by uncapped artifact bonuses compounds. The clamp should live at the skill-damage funnel, not on the charm.

---

## 12. Interaction with Relics

Relics occupy `duality_relic`, size **5** — the largest slot group. Sprint 34 found (R5) that `ElementDamageEffectType.collectAttributes` ignores element scope, so every relic damage bonus also becomes a flat melee `ATTACK_DAMAGE MULTIPLY_BASE` modifier, reaching **+78%** with five slots.

**This must be resolved before charm tiers ship.** If it is not, tier V charms will be balanced against a damage baseline that is itself broken, and fixing R5 afterwards would silently nerf every tiered charm's relative value. Sequencing matters here: **fix R5 first, then tune tiers.**

Relics scope by element or `universal`, so they already amplify charm skills correctly through `contributeMultiplier`. No new relic work is required for tiers.

---

## 13. Future Extensibility

The design holds up over years only if these properties are true:

- **Tier is one integer in NBT.** Adding tier VI later is a data change, not 9 new item registrations.
- **Effective-cost and effective-cooldown are single funnels.** Any future source of cost or cooldown modification (a relic, a set bonus, a world event, a difficulty setting) plugs into the same seam. This is the direct lesson of Sprint 34: `ResistanceManager.calculateMultiplier` absorbed a brand-new contributor with one added layer because it was already the only funnel.
- **No per-tier skill JSON.** Skills stay one definition per skill; tier is applied as a modifier. Five copies per skill would recreate exactly the drift Sprint 34 eliminated.
- **Tier IV/V secondary properties are `EquipmentEffectType` instances,** not bespoke charm code — so they are composable with conditions and describable in tooltips by the same machinery.

---

## 14. Risks

| Risk | Severity | Notes |
|---|---|---|
| Balancing tiers against the broken R5 melee baseline | **High** | Must fix R5 first; otherwise all tier tuning is invalidated later |
| Two new engine seams (cost, cooldown) before any content | **Medium** | Real work, and it is engine-level. Must not be shortcut with per-tier JSON |
| Cooldown multiplier stacking toward zero | **Medium** | Needs a hard floor clamped at the funnel |
| Tier collapsing into a pure damage race | **Medium** | Mitigated by making IV/V grant utility, not numbers |
| Per-element progress requires new `PlayerProgressionData` fields | **Medium** | Touches save data; needs a migration story |
| NBT tier on charms interacting with future charm loot generation | **Low** | Loot tables would need to roll a tier |
| Missing `wind_charm` becomes more visible | **Low but embarrassing** | Wind is central to DB17 §7 Swirl play; shipping tiers for 8 elements while Wind has no charm at all would be conspicuous |

---

## 15. Open Questions

These need answers from design before implementation, not during it:

1. **Per-element or global tier progress?** Affects whether `PlayerProgressionData` needs new fields and a save migration.
2. **Does upgrading consume the charm in place or produce a new stack?** Affects recipe type and whether charm history can ever be tracked.
3. **Should tier V be craftable at all,** or strictly boss-exclusive per DB17 §3.2's treatment of Light/Darkness?
4. **Do tiered charms contribute `AlignmentWeight`?** Recommendation is no; needs confirmation.
5. **Is `wind_charm` in scope for the tier sprint, or a prerequisite sprint of its own?** It is a content gap, not a tier problem, and probably should not be bundled.
6. **Should tier I exist,** or should the current RARE charms remain the floor? Adding a weaker tier below existing content risks making early game feel worse than it does today.
7. **Cast time** — should tier scale `cast_time_ticks` as well? It is in the skill JSON but this plan does not propose scaling it, to limit the number of new seams.

---

## 16. Suggested Implementation Order (future sprint)

Deliberately sequenced so every step compiles, ships, and is verifiable on its own. No step depends on a later step.

| Step | Work | Rationale |
|---|---|---|
| **0** | Fix R5 (relic melee scope) | Prerequisite. Tier tuning against a broken baseline is wasted work. |
| **1** | Add `wind_charm` at existing tier | Closes a verified content gap. Zero tier machinery required. Independently shippable. |
| **2** | Build the effective-mana-cost funnel | One seam, no content. Consulted by `PlayerSkillController`. Ships as a no-op returning the flat value. |
| **3** | Build the effective-cooldown funnel + floor clamp | Same pattern as step 2. Ships as a no-op. |
| **4** | Add tier as NBT on `ElementCharmItem`, defaulting to II | Every existing charm reads as tier II. Zero behaviour change. Tooltip shows tier. |
| **5** | Wire tier into the two funnels and into skill damage | First step with visible gameplay effect. Numbers from §6/§7, marked placeholder. |
| **6** | Tier I and III content + upgrade recipes | First player-facing progression. |
| **7** | Tier IV secondary properties as `EquipmentEffectType`s | First qualitative tier. |
| **8** | Tier V boss-exclusive charms | Endgame. Requires boss loot integration. |
| **9** | Playtest and replace every placeholder number | The numbers in this document are authored, not validated. |

Steps 0–4 change no player-visible balance and are safe to land early. The first genuine balance risk appears at step 5.

---

## 17. Explicitly Out of Scope

Per DB17 §8.3 and this plan's goals:

- No expansion of the active slot count beyond 2.
- No per-tier skill JSON duplication.
- No new item registration per tier.
- No alignment gating of tier access.
- No mutual scaling between charm tier and any future Weapon Mastery.
- No reaction gating by tier.
