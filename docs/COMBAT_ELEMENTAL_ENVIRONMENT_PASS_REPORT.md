# DUALITY — Combat, Elemental Foundation & Environment Integration Pass

**Final report.** Mode: full project audit + bug fix + system integration.
Target: `forge-1.20.1-47.4.22-mdk`, branch `checkpoint/elemental-monster-phase`, base commit `206fabb`.

## Evidence legend

Every claim below carries one or more of:

| Tag | Means |
|---|---|
| **SOURCE VERIFIED** | Read in the file it lives in, this pass. |
| **TEST VERIFIED** | A named headless test asserts it, and that test is green. |
| **BUILD VERIFIED** | It compiles and ships in `build/libs/duality-1.1.0.jar`. |
| **RUNTIME VERIFIED** | Observed in a launched game. |

> **Nothing in this pass is RUNTIME VERIFIED. The game was never launched.**
> Every gameplay, visual, audio and feel claim is marked **UNVERIFIED (requires runtime)** and belongs to
> the Section S checklist below. Source inspection tells you what the code says, not what the client draws.

---

# S. RUNTIME TEST PLAN

**Status: NOT EXECUTED — UNVERIFIED (requires runtime).** Compilation and the headless suite succeed, which
is the precondition the spec set for producing this checklist; the checklist itself still needs a launched
client. Items are the spec's own, verbatim.

### AETHERNOX
- [ ] charge bow
- [ ] inspect first-person model
- [ ] inspect third-person model if applicable
- [ ] release
- [ ] verify no downward bend
- [ ] verify texture never changes unexpectedly

*What to expect and why:* the three `aethernox_bow_pulling_*` models now inherit
`duality:item/aethernox_bow` instead of `minecraft:item/bow`, so all four hand transforms come from one
place. If a draw stage still bends, the remaining cause is the transform block in
`assets/duality/models/item/aethernox_bow.json`, not the sprite.

### ELEMENTS
- [ ] stand in lava → expect FIRE, ceiling 5
- [ ] catch fire → expect FIRE, ceiling 3
- [ ] enter water → expect WATER (`standing_in_water` 2 / `submerged` 3)
- [ ] swim → expect WATER, ceiling 2
- [ ] stand in rain → expect WATER, ceiling 1
- [ ] cast Fire spell on mob
- [ ] cast Water spell on mob
- [ ] inspect mob through Jade
- [ ] verify actual elemental state
- [ ] verify level
- [ ] verify duration
- [ ] verify vulnerability

*Note on Jade:* there is **no Jade/TOP/JEI integration in this codebase** (SOURCE VERIFIED — no plugin
class, no `mods.toml` dependency). Elemental state is observable through the mod's own status overlay
(`element/client/status/ElementStatusOverlay`), not through Jade. Treat "inspect mob through Jade" as
inspect via the overlay until an integration is written; that gap is listed in §15.

### CHARMS
- [ ] Basic
- [ ] every intermediate tier (Improved, Advanced, Superior)
- [ ] Masterwork
- [ ] compare damage
- [ ] compare mana
- [ ] compare elemental intensity
- [ ] compare duration
- [ ] compare VFX/SFX
- [ ] verify meaningful progression

*Expected ladder (SOURCE VERIFIED, `item/ElementCharmTier.java`):* intensity `+0/+1/+2/+3/+4`,
duration `×1.00/1.15/1.30/1.45/1.60`, cooldown `×1.00/0.94/0.88/0.82/0.75`,
mana `×1.00/0.96/0.92/0.86/0.80`. **Base damage is deliberately not multiplied by tier** — see §5.

### PARTICLES
- [ ] cast moving-target spells
- [ ] verify no particle ghosts
- [ ] verify particles disappear naturally

### RITUALS
- [ ] stand at center
- [ ] stand near center
- [ ] stand near edge
- [ ] compare damage

*Expected curve (SOURCE VERIFIED, `element/skill/effect/RadialFalloff.java`):* `1.0` at the epicentre
falling to `0.45` at the rim, linear by default, floored rather than zeroed. Configurable under
`elemental_framework.area_falloff`.

### CALL OF GOD
- [ ] test Light state
- [ ] test Dark state
- [ ] verify visual readability

### CURIOS
- [ ] equip every Artifact
- [ ] equip every Relic
- [ ] verify passive effect
- [ ] unequip
- [ ] verify effect disappears

*Known latency to watch for:* up to 40 ticks (2 s) between equip and effect application (§15).

### ITEMS
- [ ] inspect Creative tab
- [ ] test every player-facing Duality item
- [ ] verify purpose
- [ ] verify recipes

### GUIDE
- [ ] open guide
- [ ] verify only one book
- [ ] verify entries
- [ ] verify all documented values match gameplay

*Changed this pass:* the book no longer appears in `minecraft:tools_and_utilities`. Expect exactly one
listing, in the Duality tab, plus the single copy granted on first join.

---

# T. ACCEPTANCE CRITERIA

30 criteria, as written in the spec. `[x]` means satisfied to the strongest evidence class available
without a client; `[~]` means the code path is in place and asserted but the player-visible outcome is
runtime-gated; `[!]` means not satisfied.

| # | Criterion | Status | Evidence |
|---|---|---|---|
| 1 | Aethernox charging no longer bends toward the ground | `[~]` | SOURCE + TEST + BUILD. Pulling models reparented to `duality:item/aethernox_bow`; `AethernoxBowResourceWiringTest` (15 tests) incl. *"Each draw stage inherits the corrected pose instead of declaring its own"*. Pose on screen: **UNVERIFIED (requires runtime)** |
| 2 | Aethernox texture/model identity remains correct | `[x]` | TEST. `AethernoxBowResourceWiringTest`: *"Every draw model resolves to an Aethernox texture, never to the vanilla bow"*, *"The three draw stages are distinct art in the base bow's own palette"*. Zero `.png` bytes written by this pass |
| 3 | Spells actually apply elemental states to targets | `[~]` | SOURCE + TEST + BUILD. 42 of the 43 shipped skills declare `APPLY_ELEMENT` (the exception is `holy_nova.json`, a pure-damage nova); `NineElementsSkillExecutionTest`, `DamageEffectPipelineTest`, `SkillLoaderRobustnessTest` |
| 4 | Elemental states work on players AND mobs | `[~]` | SOURCE + TEST + BUILD. Pipeline is keyed on `LivingEntity`, not `Player`; `ElementalMonsterStateTest`, `MonsterElementIdentityTest`, `ElementStorageBehaviorTest` |
| 5 | Environmental elemental exposure works | `[~]` | SOURCE + TEST + BUILD. `element/environment/` (5 classes, 10 conditions); `EnvironmentalElementSystemTest` (22 tests) |
| 6 | External/mod-compatible elemental application path exists | `[x]` | SOURCE + BUILD. `element/ElementApplication.java` + `compat/ElementCompatManager` — one authoritative `{target, element, intensity, duration, source}` entry point |
| 7 | Elemental intensity and duration are visible | `[~]` | SOURCE + TEST + BUILD. `element/client/status/` (formatter, HUD config, overlay); `ElementStatusFormatterTest`. On-screen readability: **UNVERIFIED (requires runtime)** |
| 8 | Fire increases Water vulnerability | `[x]` | TEST. `ElementPairMatchupTest`, `AuraVulnerabilityTest`, `ElementMatchupArbitrationTest` |
| 9 | Water increases Fire vulnerability | `[x]` | TEST. Same three suites |
| 10 | Other existing elemental reactions remain compatible | `[x]` | TEST. `AllReactionsMatrixTest`, `DualityReactionSemanticsCompleteTest`, `DualityReactionGameplayContractTest`, `ReactionReentrancySafetyTest` — no interaction invented to fill the matrix |
| 11 | Charm tiers have meaningful gameplay differences | `[~]` | SOURCE + TEST + BUILD. `ElementCharmTier` four-axis scaling; `ElementCharmTierTest` |
| 12 | Basic → Masterwork progression is measurable | `[x]` | SOURCE + TEST. Monotonic on all four axes; no sixth tier added |
| 13 | Spell circles correctly reflect tier scaling | `[~]` | SOURCE + TEST + BUILD. `SpellCircleRung` + `SpellCircleDensityBudgetTest`, `SpellCircleLayerTest`, `SpellCircleRungTest`. Rendered result: **UNVERIFIED (requires runtime)** |
| 14 | Particle ghosts are eliminated | `[~]` | SOURCE + TEST + BUILD. `client/vfx/EntityParticleEmitter` re-anchors per tick; `EntityParticleEmitterTest`, `BalanceParticleHandlerTest`. **UNVERIFIED (requires runtime)** |
| 15 | Ritual damage correctly falls off with distance | `[~]` | SOURCE + TEST + BUILD. `RadialFalloff` (pure `multiplier`); `RadialFalloffTest` |
| 16 | Call of God particles are readable and not blinding | `[~]` | SOURCE + BUILD. Emission budget capped in the Light/Dark handlers. Readability is a judgement only a client can make: **UNVERIFIED (requires runtime)** |
| 17 | Artifacts work in Curios slots | `[~]` | SOURCE + TEST + BUILD. `EquipmentEffectResolver` + `EquipmentEventBridge`; `EquipmentEffectResolutionTest` (12 tests) exercises the pure resolver seam |
| 18 | Relics work in Curios slots | `[~]` | SOURCE + TEST + BUILD. Same path, same suite |
| 19 | Artifact crafting progression is coherent | `[x]` | TEST. `LegendaryLadderRecipeWiringTest`: both legendaries share the Artifact Core gate; `EquipmentRecipeEconomyTest`: *"No recipe consumes more copies of a worn artifact than the engine ever pays for"* — the exploit is closed by gating, not by multiplying bonuses |
| 20 | Every player-facing item has a real purpose | `[!]` | SOURCE. Audited item-by-item. Three findings stand unresolved and are **flagged, not deleted**: byte-identical effect clusters, `relic_of_storms` strictly dominated, `duality:the_call_of_god` deliberately unprofiled. See §15 |
| 21 | Recipes form a coherent economy | `[x]` | TEST. `EquipmentRecipeEconomyTest`, `LegendaryLadderRecipeWiringTest`, `PatchouliGuideIntegrityTest` (quantities in prose vs. recipes on disk) |
| 22 | Creative inventory contains correct current content | `[x]` | TEST. `CreativeTabCompletenessTest`: *"Every registered item is reachable in the Creative tab"* |
| 23 | No stale/duplicate player-facing items remain | `[x]` | TEST. `CreativeTabCompletenessTest`: *"No item is listed twice, and the tab icon is itself obtainable from the tab"* |
| 24 | Duality Guide is no longer duplicated | `[x]` | SOURCE + TEST + BUILD. **Fixed this session** — `creative_tab` removed from `book.json`; new regression test *"The book claims no creative tab of its own, so it is listed exactly once"*. Root cause in §9 |
| 25 | Guide accurately describes current mechanics | `[~]` | SOURCE + TEST. `PatchouliGuideIntegrityTest` (10 tests) binds prose to code constants; elite cooldowns re-checked against the three shipped definitions. Six prose-heavy entries remain unchecked (§15) |
| 26 | Existing approved textures remain unchanged | `[x]` | SOURCE + TEST. This pass wrote **zero** image files. All 149 item sprites carry a matching `.png.mcmeta`; `ItemTextureIntegrityTest` validates strip geometry, frame counts and model→sprite resolution |
| 27 | No texture is reused as a lazy placeholder | `[x]` | TEST. `ItemTextureIntegrityTest`: *"No two distinct item sprites draw the same picture"* |
| 28 | No unrelated architecture redesign occurred | `[x]` | SOURCE. No Mixins, no Fabric, no parallel implementation. Two architectural problems were found and **reported rather than redesigned**: profile-ID-keyed VFX/aura maps, and dead registered packets (§15) |
| 29 | Full test suite passes | `[x]` | TEST. `./gradlew clean test --no-daemon` → **BUILD SUCCESSFUL**, 80 classes / **559 tests / 0 failures / 0 errors** / 19 skipped |
| 30 | Build succeeds | `[x]` | BUILD. `./gradlew build --no-daemon` → **BUILD SUCCESSFUL**, `duality-1.1.0.jar` (2,150,131 bytes) + `reobfJar` |
| 31 | Runtime checklist completed or explicitly marked unverified | `[x]` | Section S above, explicitly marked **NOT EXECUTED — UNVERIFIED (requires runtime)** |

**Not complete.** Criterion 20 is unmet by the spec's own standard, and criteria 1, 3–5, 7, 11, 13–18 and
25 are code-complete but runtime-gated. The pass cannot be declared closed from a headless seat.

---

# FINAL REPORT

## 1. Bugs found

Eight defects with a demonstrable wrong behaviour, all fixed (§2). Ordered by when found.

1. **Aethernox draw stages inherited the vanilla bow's pose.** `aethernox_bow_pulling_{0,1,2}.json`
   declared `"parent": "minecraft:item/bow"`, so each draw frame picked up vanilla's
   `thirdperson_righthand` transform while the idle model used the mod's own — the bow snapped to a
   different, downward-tilted orientation the moment the player started charging. The files also carried a
   UTF-8 BOM. **SOURCE VERIFIED.**
2. **Elites were never healed after their stat multipliers.** `EliteManager.applyStatModifiers` raised
   max health and then clamped *downward* only, so an elite spawned at its base health and stood at a
   fraction of its own bar. `MobRarityApplier` already did the right thing one file away.
   **SOURCE + TEST VERIFIED** (`EliteBehaviorWiringTest`).
3. **Void Enderman blink used unchecked `teleportTo`.** `LivingWorldGameplayHandler` moved the mob without
   testing the destination, so the ability could place it inside blocks. **SOURCE + TEST VERIFIED.**
4. **`EliteAbilityEngine.tryExecute` had no `default` branch.** An ability id with no `case` consumed its
   cooldown and did nothing, forever, silently. **SOURCE + TEST VERIFIED.**
5. **`ProjectileLoader` swallowed both enum parses.** `movementType` and `renderType` were
   `catch (Exception ignored) {}` while every other parse failure in the same method logged. A projectile
   authored to home or arc loaded as `NORMAL` and flew straight, with nothing in the log. Latent, not
   live: all 14 shipped definitions are valid. **SOURCE + TEST VERIFIED.**
6. **`SkillLoader` swallowed the `target` parse.** `SkillValidator` covers only `id` and `elementId`, so a
   skill written `"aoe"` instead of `"AREA"` loaded as `SINGLE` — it cast, it damaged, it hit one entity
   instead of a radius. That reads as a balance problem, not a typo. **SOURCE + TEST VERIFIED.**
7. **`SkillLoader.parseEffect` dropped two effect types through `default -> null`.** `SPAWN_ENTITY` is the
   type `SpawnProjectileEffect.getType()` itself reports, but the only spelling the parser accepted was the
   `SPAWN_PROJECTILE` string keyword intercepted before `valueOf` — so an author who read the enum and
   wrote the constant's own name got a skill that cast and launched nothing. `CUSTOM` has no effect class
   at all and vanished the same way. **SOURCE + TEST VERIFIED.**
8. **The Duality Guide was listed twice in the creative menu.** `book.json` declared
   `"creative_tab": "minecraft:tools_and_utilities"`, which makes Patchouli place the book itself, while
   `ModCreativeTab` section 7 lists the same stack in the Duality tab. **SOURCE + TEST VERIFIED.**

Also corrected: **four stale claims** in `mechanics/elites.json` where the guide's stated ability
cooldowns disagreed with the three shipped elite definitions. **TEST VERIFIED.**

One near-miss worth recording: `ElementPersistence` carried the comment *"Forward compatibility warning
log fallback"* describing a warning that was never written, and dropped unreadable afflictions silently.
Not a behaviour bug — a diagnostics hole that made a recurring corruption indistinguishable from an
affliction expiring. Both now log. **SOURCE + BUILD VERIFIED** (logging only; behaviour unchanged).

## 2. Bugs fixed

All eight, immediately on discovery, per the spec's standing instruction.

| # | File | Change |
|---|---|---|
| 1 | `assets/duality/models/item/aethernox_bow_pulling_{0,1,2}.json` | `parent` → `duality:item/aethernox_bow`; BOM stripped. **The wiring, not the texture** — `layer0` untouched |
| 2 | `elite/EliteManager.java:168` | `entity.setHealth(entity.getMaxHealth());` replacing the downward-only clamp |
| 3 | `worldmemory/LivingWorldGameplayHandler.java:272` | `if (defender.randomTeleport(bx, by, bz, false)) { … }` |
| 4 | `elite/EliteAbilityEngine.java` | `default ->` branch, warn-once via `ConcurrentHashMap.newKeySet()` |
| 5 | `element/projectile/loader/ProjectileLoader.java` | Shared `parseEnum(...)` helper that logs the bad value and the valid set; `Locale.ROOT` |
| 6 | `element/skill/loader/SkillLoader.java` | `target` parse logs on `IllegalArgumentException`; `Locale.ROOT` |
| 7 | `element/skill/loader/SkillLoader.java` | `case SPAWN_ENTITY ->` builds the effect; `case CUSTOM ->` warns; `default` retired so a tenth constant is a compile error |
| 8 | `data/duality/patchouli_books/duality_guide/book.json` | `creative_tab` removed; `ModCreativeTab` javadoc updated to match |

`Locale.ROOT` in 5–7 is not incidental: `projectile`, `line` and `linear` all contain `i`, so a
Turkish-locale server's default `toUpperCase()` yields `İ` and rejects valid content.

One documentation-only change, recorded here so the diff is fully accounted for and **not** counted as a
ninth defect: `element/client/ClientElementCache`'s class javadoc described a UUID→`ElementStorage` map
that the class does not have — it is a converting facade that delegates every read and write to
`element/network/ClientElementCache`. Combined with a leftover `ConcurrentHashMap` import, the comment was
misleading enough that I initially read it as an unfed cache and nearly "fixed" a working code path. The
javadoc now states what the class is, why it exists (`ElementAPI` is common code, the live cache is
`@OnlyIn(Dist.CLIENT)`), and exactly where its translation loses information. No behaviour changed; the
stale import is gone. **SOURCE + BUILD VERIFIED.**

## 3. Systems changed

307 tracked files changed under `src/` and `docs/` (+5,662 / −2,012), plus 63 new Java files (24 in
`main`, 39 in `test`) and new resource trees. **BUILD VERIFIED.** By subsystem:

- **Elemental foundation** — `element/ElementApplication` (new, single authoritative pipeline),
  `ElementManager`, `ElementAPI`, `ElementAffliction`, `ElementConfig`, all nine `behavior/*Behavior`
  classes, `persistence/ElementPersistence`, `compat/ElementCompatManager`.
- **Environment** — `element/environment/` (new): `EnvironmentalCondition`, `…Handler`, `…Resolver`,
  `ExposureTracker`, `Reading`.
- **Status UI** — `element/client/status/` (new): formatter, HUD config, overlay.
- **Elemental monsters** — `element/monster/` (new, 6 classes) + `ElementalMonsterCapability`.
- **Skills / projectiles** — both datapack loaders, `ElementSkillExecutor`, `SkillTargetSelector`,
  `DamageEffect`, new `effect/RadialFalloff`.
- **Spell circles** — `SpellCircleController`, `ActiveSpellCircle`, `SpellCircleRenderer`, new
  `SpellCircleRung`.
- **Items / progression** — `ElementCharmTier`, `ElementCharmItem`, `ElementCharmUpgradeRecipe`, new
  `LegendaryStage` + `LegendaryUpgradeRecipe`, `AethernoxBowItem`, `EclipseBlade*`, `WeaponTargeting`.
- **Curios path** — `equipment/EquipmentEffectResolver`, `EquipmentEventBridge`,
  `artifact/effect/ArtifactEffectRegistry`.
- **Elite / rarity** — `EliteManager`, `EliteAbilityEngine`, the five `mob/rarity` classes.
- **VFX** — new `client/vfx/EntityParticleEmitter`, `AuraRenderer`, `BalanceParticleHandler`.
- **Registry / data** — `ModCreativeTab`, `ModRecipeSerializers`, `ModSounds`, `DualityConfig`, loot
  modifiers, 30 new charm model JSONs, Patchouli content.

**Explicitly not changed:** no Mixins, no Fabric, no parallel implementation, no image file, and no
architectural redesign — the two architectural problems found were reported (§15), per the spec's
*"STOP and report it rather than silently redesigning."*

## 4. Environmental element implementation

`element/environment/`, 5 classes. **SOURCE + TEST + BUILD VERIFIED**; in-world behaviour
**UNVERIFIED (requires runtime).**

Ten conditions across exactly the five elements the spec scoped — **FIRE, WATER, ICE, LIGHTNING,
NATURE.** WIND, LIGHT, DARK and EARTH have no ambient presence, and
`EnvironmentalElementSystemTest` asserts that as a contract, so one cannot be added by accident.

| Element | Conditions (ceiling) |
|---|---|
| FIRE | `LAVA` (5), `BURNING` (3) |
| WATER | `SUBMERGED` (3), `SWIMMING` (2), `STANDING_IN_WATER` (2), `RAIN` (1) |
| ICE | `POWDER_SNOW` (3), `FREEZING` (2) |
| LIGHTNING | `LIGHTNING_STRIKE` (4) |
| NATURE | `VEGETATION` (2) |

Design decisions worth stating because they are deliberate, not incidental:

- **Ceilings stop short of the registered `maxIntensity` of 10.** The environment is a floor to stand on,
  never a substitute for casting — a Masterwork Charm's spell must remain the strongest way to put an
  element on something. Asserted: *"No condition can drive an element as high as a spell can."*
- **One aura per element, not per condition.** A swimmer satisfies four Water conditions and receives
  exactly one Water aura at the highest ceiling among them; ties resolve deterministically.
- **Lightning is an event, not a place.** Ambient thunderstorm exposure would put a Lightning aura on
  every outdoor entity simultaneously — a reaction-matrix flood, and not what a player would call being
  struck. `LIGHTNING_STRIKE` is raised from the strike event at its ceiling and can never come from a
  surroundings scan. Asserted.
- **Any exposure at all is level one.** Touching lava is FIRE I, not FIRE 0; each further interval buys
  one level up to the ceiling; the ladder and its inverse agree.
- **Every condition names its own source**, so an aura can be attributed rather than appearing from
  nowhere.

## 5. Charm progression implementation

`item/ElementCharmTier.java` — five tiers, four axes. **SOURCE + TEST + BUILD VERIFIED**; felt
progression **UNVERIFIED (requires runtime).**

| Tier | Intensity | Duration | Cooldown | Mana |
|---|---|---|---|---|
| Basic | +0 | ×1.00 | ×1.00 | ×1.00 |
| Improved | +1 | ×1.15 | ×0.94 | ×0.96 |
| Advanced | +2 | ×1.30 | ×0.88 | ×0.92 |
| Superior | +3 | ×1.45 | ×0.82 | ×0.86 |
| Masterwork | +4 | ×1.60 | ×0.75 | ×0.80 |

Two things this deliberately is not. **No sixth tier** — the spec was explicit that "Elemental Charms+"
is not a separate progression rung, and none was added. **No damage multiplier** — cooldown and mana are
what make Masterwork read as mastery: the same spell, on demand. That is the opposite of
*"simply multiply bonuses"*, and it is why the Section S charm comparison should measure cast frequency
and sustain rather than hit for hit.

Tiers carry translation keys rather than concatenated prefixes, because an adjective-first name is only
correct in some languages. `SpellCircleRung` carries the tier through to the drawn circle so the visual
scales with the same numbers (T13).

## 6. Curios / Artifact / Relic findings

Full equip → effect audit. **SOURCE VERIFIED** throughout; the resolver seam is **TEST VERIFIED**
(`EquipmentEffectResolutionTest`, 12 tests); in-slot behaviour **UNVERIFIED (requires runtime).**

The profile tables are built inside `ArtifactEffectRegistry.onCommonSetup(FMLCommonSetupEvent)` and
cannot be class-loaded outside ModLauncher, so the tables themselves are untestable headlessly — but the
pure resolver they pass through is, and that is where the 12 tests sit.

Findings, none of which invented a power to give an item a purpose:

- **`duality:the_call_of_god` carries no profile** — deliberate, it is the primordial relic driven by its
  own item class.
- **`getPassiveEffect()` / `getPassiveSummary()` have zero callers.** Dead API surface, flagged.
- **Byte-identical effect clusters:** `{shadow_fragment, shadow_band, phantom_mirror}` and
  `{abyssal_memory, abyssal_talisman}` — three items and two items that do exactly the same thing.
- **Rarity/power inversions:** `duality_fragment` LEGENDARY at 0.12; `void_crystal` EPIC at 0.10; MYTHIC
  equals LEGENDARY at 0.15 for three of four.
- **`relic_of_storms` is strictly dominated by `relic_of_lightning`** — no reason to craft it.
- **`balanced_damage` has no rarity-scaled variant**, unlike its siblings.
- **Universal damage stacking reaches roughly +96 %** with a full complement.
- **Duplicate-equip dedup is silent** — equipping two of a kind quietly does nothing rather than saying so.
- **Up to 40 ticks (2 s) equip latency** before an effect applies.
- **`artifact/ArtifactManager` is dead code** — flagged, not deleted.

All of these are behaviour-affecting design problems rather than wiring bugs; fixing any would be a
balance decision, which is yours. They are collected in §15.

## 7. Recipe / economy changes

**TEST VERIFIED** (`EquipmentRecipeEconomyTest`, `LegendaryLadderRecipeWiringTest`).

- The **artifact crafting exploit is closed by gating, not by inflating outputs**: both legendaries sit
  behind the shared Artifact Core gate, which itself sits behind Greater Essence, so neither can skip a
  tier. Asserted as *"Both legendaries share the Artifact Core gate, so neither can skip a progression
  tier."*
- No recipe consumes more copies of a worn artifact than the engine ever pays effects for — the
  double-dip is gone.
- Normalised relics each take two precursors and one Relic Fragment; every craftable relic pays the Relic
  Fragment gate plus at least one mod precursor.
- Both dynamic upgrade recipes name a serializer that is actually registered.
- Every loot modifier on disk is listed in `global_loot_modifiers.json`, and every listing has a file.
- **Outstanding, flagged not changed:** `vial_of_twilight` is the only `count: 2` artifact recipe; the
  three Sacred Books each consume 2 Artifact Cores and `relic_of_harmony` consumes 2 Origin Fragments +
  2 Diamond Blocks without the guide prose stating so (an omission, not an inaccuracy — Patchouli renders
  the grid).

## 8. Creative inventory changes

**TEST VERIFIED** (`CreativeTabCompletenessTest`, 3 tests).

One tab, deliberate ordering, every registered item reachable exactly once, nothing hidden, tab icon
itself obtainable. The Patchouli stack is built by hand and guarded against `Items.AIR` because Patchouli
is `mandatory=false` — without the guard the whole tab fails to populate when the mod is absent, which is
asserted so the guard cannot be dropped. Charm tiers are iterated from `ModItems.allCharmVariants()`, so
a new rung cannot be added to the ladder and left out of the tab. This pass's change: the guide book is
now listed once rather than twice (§9).

## 9. Guide duplication / root cause

**SOURCE + TEST VERIFIED.**

There was never a duplicate *book*. One definition exists — `data/duality/patchouli_books/duality_guide/
book.json` — and the first-join grant is guarded by `hasReceivedGuideBook()`, persisted in NBT as
`tag.putBoolean("guide", …)` and copied across death and dimension change, so a player receives exactly
one copy.

The duplication was in the **creative menu**, and it had two contributors:

1. `book.json` declared `"creative_tab": "minecraft:tools_and_utilities"`. Patchouli places the book
   itself whenever it finds that field.
2. `ModCreativeTab` section 7 lists the same stack in the Duality tab.

Two stacks of one book in two tabs. Note what the *ineffective* fix would have been: removing the
`ModCreativeTab` entry leaves Patchouli's listing untouched and hides the book from the mod's own tab —
strictly worse. The fix is to drop the `creative_tab` declaration, which is optional and buys the book
nothing: it is still granted on first join and still listed in the Duality tab. A regression test now
asserts the field's absence, and `ModCreativeTab`'s javadoc no longer describes a second listing that no
longer exists.

## 10. Guide updates

**TEST VERIFIED** (`PatchouliGuideIntegrityTest`, now 10 tests).

The suite binds prose to code rather than proof-reading it: every category and entry declares its fields
and points at a category that exists; sort positions run `0..n-1` with no gaps or ties; every page
declares a type and no text page is blank; every formatting macro is closed so none renders literally;
every `$(k:…)` names a keybind the mod actually registers; every crafting page points at a shipped
recipe; and where a page states a quantity, it is the quantity the recipe consumes.

Content corrected: **four stale cooldown claims** in `mechanics/elites.json`, re-checked against all five
abilities in the three shipped elite definitions — Ancient Revenant (Necrotic Strike 5 s, Plague Aura
10 s), Blight Husk (Sand Burst 7.5 s), Skeletal Lord (Arrow Volley 6 s, Bone Shield 12.5 s) — and now
asserted per-ability so the prose cannot drift again.

Deliberately left: `necrotic_strike` heals 0.30 where the guide says "a third", and
`crafting_materials.json` p7's omission is literally true. Six prose-heavy entries remain unchecked (§15).

## 11. Tests added / changed

Five new suites this pass, 46 tests. **TEST VERIFIED.**

| Suite | Tests | Covers |
|---|---|---|
| `elite/EliteBehaviorWiringTest` | 8 | Fixes 2–4; ability-id completeness; drop-threshold ordering; player-kill gate; guide/definition cooldown agreement |
| `element/skill/loader/SkillLoaderRobustnessTest` | 10 | Fixes 6–7; **first behavioural test of `SkillLoader`**; all 43 shipped skills round-trip their authored target |
| `element/projectile/loader/ProjectileLoaderRobustnessTest` | 7 | Fix 5; **first test of any kind for the projectile system**; all 14 shipped projectiles round-trip |
| `equipment/EquipmentEffectResolutionTest` | 12 | The Curios equip → effect resolver seam |
| `PatchouliGuideIntegrityTest` | 10 | Guide structure, macros, keybinds, recipe quantities, and fix 8 |

The loader suites are genuinely behavioural, not source scraping: both loaders extend
`SimpleJsonResourceReloadListener` with a `protected apply`, callable as
`X.INSTANCE.apply(files, null, null)` from a test in the same package, so synthetic bad definitions run
through the real parser. `ShippedSkills` is the public fixture that lends that access across packages.

**Section R — all 18 required areas covered:**

| # | Area | Suite(s) |
|---|---|---|
| 1 | Elemental application | `ElementLifecycleTest`, `NineElementsSkillExecutionTest` |
| 2 | Elemental state persistence | `ElementStorageBehaviorTest`, `ElementAfflictionTest` |
| 3 | Elemental intensity | `ElementReapplicationIntensityTest`, `ElementIntensityScalingTest` |
| 4 | Elemental duration | `ElementAfflictionTest`, `ElementLifecycleTest` |
| 5 | Elemental decay | `ElementLifecycleTest` |
| 6–7 | Fire↔Water vulnerability | `ElementPairMatchupTest`, `AuraVulnerabilityTest`, `ElementMatchupArbitrationTest` |
| 8 | Spell → elemental state | `DamageEffectPipelineTest`, `CombatPipelineIntegrationTest` |
| 9 | Charm tier scaling | `ElementCharmTierTest` |
| 10 | Ritual radial falloff | `RadialFalloffTest` |
| 11–12 | Artifact/Relic equip path | `EquipmentEffectResolutionTest`, `EquipmentTooltipIntegrityTest` |
| 13 | Recipe integrity | `EquipmentRecipeEconomyTest`, `LegendaryLadderRecipeWiringTest` |
| 14 | Item registration | `ShippedJsonIntegrityTest`, the five `*ResourceWiringTest` suites |
| 15 | Creative-tab integrity | `CreativeTabCompletenessTest` |
| 16 | Patchouli resource integrity | `PatchouliGuideIntegrityTest` |
| 17 | Aethernox model/property integrity | `AethernoxBowResourceWiringTest` (15 tests) |
| 18 | Particle configuration/lifetime | `EntityParticleEmitterTest`, `BalanceParticleHandlerTest`, `SpellCircleDensityBudgetTest` |

## 12. Test results

```
./gradlew clean test --no-daemon      →  BUILD SUCCESSFUL in 55s
```

**80 test classes / 559 tests / 0 failures / 0 errors / 19 skipped.** **TEST VERIFIED.**

The 19 skips are all in one class, `element/monster/ElementalMonsterCapabilityTest`, and they are
structural rather than pending. `ElementalMonsterCapability`'s static initialiser resolves its token via
`CapabilityManager.get(new CapabilityToken<>() {})`, and `CapabilityToken.getType` is generated by a Forge
class transformer that only runs under a real Forge launch; in a plain JVM it throws from inside a static
initialiser, which poisons the class for the rest of the run. `@BeforeAll` calls `Assumptions.abort` with
that explanation. The token is left as it is on purpose — `DualityCapability` uses the same eager idiom,
so moving it would diverge from the pattern the mod relies on and relocate a runtime-critical lookup that
cannot be re-verified without launching the game. **These 19 assertions will run under Forge and are
UNVERIFIED (requires runtime) today.**

99 compiler warnings, all pre-existing `ResourceLocation(String,String)` deprecation notices (18 in main,
13 in test at last count). The whole codebase uses the two-arg form; matching it is correct.

## 13. Build result

```
./gradlew build --no-daemon           →  BUILD SUCCESSFUL in 21s
```

`build/libs/duality-1.1.0.jar` — 2,150,131 bytes — plus `reobfJar`. **BUILD VERIFIED.**

## 14. Runtime verification status

**NONE. The game was never launched at any point in this pass.**

No claim anywhere in this report is RUNTIME VERIFIED. Specifically **UNVERIFIED (requires runtime)**:

- the Aethernox charging pose in first and third person, and the release frame (§A / T1);
- all environmental exposure in world — lava, fire, water, swimming, rain, powder snow, freezing,
  lightning, vegetation (§B1 / T5);
- the status overlay's on-screen legibility, and whether it leaves real potion effects alone (§D / T7);
- reaction and vulnerability outcomes as felt in combat (§F / T8–T10);
- charm tier progression as felt, and spell-circle tier scaling as drawn (§G, G1 / T11–T13);
- particle ghosting on moving mobs (§H / T14);
- ritual damage at centre versus rim (§I / T15);
- Call of God Light/Dark particle readability (§J / T16);
- every Curios equip → effect → unequip → effect-gone cycle (§K / T17–T18);
- the guide opening with exactly one book (§P / T24);
- and the in-game effect of all eight code fixes in §2.

Section S is the checklist for closing that gap.

## 15. Remaining issues

Nothing here was silently changed. Dead content is flagged rather than deleted, and architectural problems
are reported rather than redesigned, per the spec.

**Balance / design — needs your decision (SOURCE VERIFIED):**
- Byte-identical effect clusters: `{shadow_fragment, shadow_band, phantom_mirror}`,
  `{abyssal_memory, abyssal_talisman}`.
- `relic_of_storms` strictly dominated by `relic_of_lightning`.
- Rarity/power inversions: `duality_fragment` LEGENDARY at 0.12, `void_crystal` EPIC at 0.10, MYTHIC ==
  LEGENDARY at 0.15 for three of four.
- `balanced_damage` has no rarity-scaled variant.
- Universal damage stacking to roughly +96 %.
- `vial_of_twilight` the only `count: 2` artifact recipe.

**Dead code / content — flagged, not deleted (SOURCE VERIFIED):**
- `artifact/ArtifactManager`.
- `getPassiveEffect()` / `getPassiveSummary()` — zero callers.
- `client/vfx/TrailRenderer` — unreachable, and carries a per-frame re-emission bug if it is ever wired up.
- `SyncElementPacket`, `DeltaElementPacket`, `BatchDeltaElementPacket` — registered in `ModNetwork` at
  lines 48, 50 and 52, and constructed nowhere in the codebase. The live client path is
  `ElementSnapshotPacket` → `ClientElementNetworkHandler.handleElementSnapshot`.
- `SkillEffectType.CUSTOM` — datapack-facing vocabulary with no implementation; now logs when used.
- ~13 declared-and-never-read `DualityConfig` values: `bossHpLerpSpeed`, `cameraShakeStrength`,
  `corruptionDecayRate`, `corruptionDmgPerPoint`, `corruptionGainRate`, `holySmiteBonusDmg`,
  `lootFeedDurationTicks`, `maxSparkParticles`, `maxVisibleLoot`, `maxVisibleToasts`,
  `relicVoiceEnabled`, `screenOverlayAlpha`, `toastDurationTicks`.

**Architectural — reported, not redesigned (SOURCE VERIFIED):**
- `VFXRenderer.active` and `AuraRenderer.auras` are keyed by profile ID only, so two entities sharing a
  profile share one visual slot. Fixing this means re-keying by entity, which is a redesign.
- `element/client/ClientElementCache.java:27-31` is a converting facade over the live
  `element/network/ClientElementCache`, and its translation drops `AfflictionSource` (substituting
  `unknown()`) and repeats the remaining duration as the maximum, because the network snapshot carries
  neither. A client therefore cannot attribute an aura, nor draw it as a fraction of its original length.
  Widening `ElementSnapshotPacket` is the fix; that is a protocol change, so it is reported, not made here.
  Two classes share the simple name `ClientElementCache` (store in `element.network`, adapter in
  `element.client`) — the adapter's javadoc was stale enough to read as if it held its own map, and now
  says plainly what it is.
- `EliteAbilityEngine.tryExecute` spends the cooldown before dispatch, so a failed dispatch still costs
  the ability its cycle.
- Up to 40 ticks of Curios equip latency.
- Silent duplicate-equip dedup.

**Integration gaps (SOURCE VERIFIED):**
- **No Jade, TOP or JEI integration exists** — which affects how Section S's "inspect mob through Jade"
  can be performed at all.
- `ElementDefinition.getIcon()` returns null for all nine built-in elements.
- `MobEffectApplyType.describe` hardcodes "on hit".

**Audit coverage not completed:**
- Six prose-heavy guide entries were never line-checked against code:
  `world/bosses_and_encounters`, `world/structures_and_loot`, `mechanics/{chronicle, living_codex,
  relic_voice, voice_framework, world_events}`, `getting_started/{welcome, first_switch}`,
  `items/{aethernox_bow, eclipse_blade, sacred_books}`. Their *structure* is asserted; their *claims* are
  not.
- `ReactionManager` / `ReactionExecutor` / `ReactionStateManager` and `BuiltInSpellCircles` were never
  read directly; reaction behaviour is covered by seven test suites, which is evidence about behaviour but
  not a read of those files.

**Left alone deliberately:** `necrotic_strike`'s 0.30 heal versus the guide's "a third";
`crafting_materials.json` p7's literally-true omission; `DualityCapability`'s redundant nested
double-modulo.
