# Duality Armor Overhaul — Implementation Plan

**Status:** Phases 1-5 implemented. Phase 6 is half done: the test suite is green, the in-game
checklist in §13 has NOT been run. Per-phase status is marked at each phase below.
**Date:** 2026-08-19 · **Branch:** `checkpoint/elemental-monster-phase`

**Decisions taken before planning** (the three forks that changed the design):

1. An alignment-inactive Relic/Artifact **stops counting entirely** — no alignment weight, no dominance
   item-count, no HUD score contribution.
2. The Balance-incompatibility rule **suppresses effects only**; it does **not** block equipping.
   `Affinity.isBlockedBy`, both `canEquip` overrides and the pinned rejection messages stay as they are.
3. The Vanilla→Duality restat takes the **Strong** table (Netherite Duality at 27 armor / 5.0 toughness /
   1024 chest durability, against Celestial's 29).

---

## Context

Three defects sit in the armor and equipment layer. They are planned together because two of them touch the
same tooltip and the same alignment plumbing.

**Alignment-incompatible relics keep working.** `AlignmentManager.validateEquipment` is the authoritative
gate, but it is only consulted at *equip* time — from `ArtifactItem.canEquip:33`, `RelicItem.canEquip:32`
and `AlignmentValidator.onCurioChange:59`. Nothing re-evaluates it while an item is worn, so a player who
equips a Balance relic while Balanced and then walks their alignment to Light keeps every effect. Worse,
`Affinity.isBlockedBy` never blocks `BALANCED` under any dominance, so the exact case reported is
unreachable even at equip time. The one place that does react — `AlignmentValidator.rejectAndReturn:87` —
does the forbidden thing: `player.getInventory().add(...)`, else `player.drop(...)`, then
`handler.getStacks().setStackInSlot(i, ItemStack.EMPTY)`.

**The Vanilla→Duality sets do not pay for their material cost.** A full Layer-1 set costs 24 material
blocks (216 ingots/diamonds — nine times the vanilla set), yet the durability advantage over vanilla
*shrinks* as that cost *grows*: ×1.86 Gilded, ×1.33 Iron, ×1.15 Diamond, ×1.14 Netherite.

**The armor has no visual identity.** Measured off the 92 shipped layer PNGs, not eyeballed: the helmet head
region is **512/512 pixels opaque on all eleven tiers**, the torso region **384/384 on all eleven**, the arm
region **256/256 on all eleven**. Those are flood-filled rectangles — no silhouette shaping exists anywhere
on the ladder, and the head/torso/arm masks of Gilded and Eclipse are byte-identical. The 44 item icons
collapse to **four distinct silhouettes in total**, one per piece, shared by every tier: Eclipse's helmet
icon is pixel-identically shaped to Gilded's (mask `6d29d9c044`, 98 px). Each icon shares only **1–4 of its
8–14 colours** with the worn plate of the same tier, so the inventory picture and the on-body picture are
demonstrably not the same design.

Intended outcome: an equipped Duality set legible as its class and tier from normal gameplay distance,
matching its own inventory icon, with numbers that make 24 blocks feel spent rather than wasted — without
Mixins, GeckoLib, custom armor models, or any change to the rendering architecture.

---

## 1. Current armor architecture

| Concern | Where it lives | Notes |
|---|---|---|
| Stat table | `armor/DualityArmorTier.java` | 11-constant enum implementing `ArmorMaterial` directly; 16-arg constructor. Sole authority for every number. |
| Item class | `armor/DualityArmorItem.java` | `extends ArmorItem`. Not an `ICurioItem`, no `canEquip` — armour is *always* equippable by design. |
| Registration | `registry/ModItems.java:340-376` | `for (DualityArmorTier tier : DualityArmorTier.values())` × `for (ArmorItem.Type type : ...)` → 44 `ITEMS.register(armorItemName(tier, type), …)`. |
| Worn-set logic | `armor/DualityArmorSets.java` | `ARMOR_SLOTS = {HEAD, CHEST, LEGS, FEET}`; `tierOf`, `wornPieces`, `fullSetTier`, `damageBonus`/`resistanceBonus` (a quarter per worn piece), `stateOf`. |
| Passive payload | `armor/DualityArmorPassives.java` | 13-component record + `NONE`, `scaled(double)`. |
| Passive runtime | `armor/DualityArmorEvents.java` | `onPlayerTick` (server, Phase.END) → `fullSetTier` → attributes, night vision, regen, Eclipse pulse. `onLivingDamage` at `EventPriority.LOW` → damage reduction, Eclipse Ward, melee-only lifesteal. |
| Alignment identity | `armor/ArmorAlignment.java` | NONE/LIGHT/NEUTRAL/DARK/RESONANT — deliberately a *separate* vocabulary from `Affinity`. |
| Ward constants | `armor/EclipseWard.java` | Quoted on the Eclipse tooltip. |
| Recipes | `data/duality/recipes/*.json` | Layer 1 `["GAG","GGG","GGG"]` = 8 blocks per piece, 24 per set, previous rung as centre. Netherite rung is `smithing_transform`. Eclipse consumes `#duality:heavy_<piece>s`. |
| Localisation | `assets/duality/lang/en_us.json:439-474` | 36 `armor.duality.*` keys. |

**Fixtures that read this as source text** (because `DualityArmorTier` cannot be class-loaded in a unit-test
JVM — its constants evaluate `SoundEvents.ARMOR_EQUIP_GOLD`):

- `test/.../armor/ArmorTierSource.java` — parses the enum. `ARGUMENT_COUNT = 16`, `LADDER` order, 13-component
  passives assertion, 4-space enum-constant indentation baked into its `HEADER` regex, `declaredHeavyPenalty()`.
- `test/.../armor/DualityArmorLadderTest.java` (586 lines) — ladder monotonicity, recipe shape, block cost,
  tag contents, model/sprite presence, lang coverage with no orphans.
- `test/.../armor/ArmorAlignmentBehaviourTest.java` (483 lines) — vocabulary separation, Heavy penalty,
  `versatilityIsNotStrength`, `sustainIsModest`, Eclipse behaviour.
- `test/.../ItemTextureIntegrityTest.java` (420 lines) — sprite uniqueness, strip validity, static-vs-animated
  form per tier, icon↔plate correspondence, `assertEquals(11, knownTiers.size())`.

**No GeckoLib.** `build.gradle`'s only third-party dependency is Curios `5.4.2+1.20.1`; access transformers
are commented out. No Mixins. No custom `HumanoidModel`, no `IClientItemExtensions` armor-model override, no
render layer of its own.

---

## 2. Current stat table

`BASE_DURABILITY = {11, 16, 15, 13}` (helmet/chest/legs/boots); real durability = base × multiplier.

| tier | H | C | L | B | total | tough | kbRes | durMult | ench | chest dur |
|---|---|---|---|---|---|---|---|---|---|---|
| gilded | 2 | 6 | 4 | 2 | 14 | 0.5 | 0.00 | 13 | 22 | 208 |
| reinforced_iron | 3 | 7 | 6 | 3 | 19 | 1.0 | 0.00 | 20 | 12 | 320 |
| reinforced_diamond | 3 | 9 | 7 | 3 | 22 | 2.5 | 0.00 | 38 | 12 | 608 |
| reinforced_netherite | 4 | 9 | 7 | 4 | 24 | 3.5 | 0.10 | 42 | 15 | 672 |
| celestial | 5 | 10 | 7 | 5 | 27 | 5.0 | 0.15 | 48 | 18 | 768 |
| equilibrium | 5 | 10 | 7 | 5 | 27 | 4.5 | 0.10 | 48 | 18 | 768 |
| unholy | 5 | 10 | 7 | 5 | 27 | 5.0 | 0.15 | 48 | 18 | 768 |
| heavy_celestial | 6 | 12 | 8 | 6 | 32 | 8.0 | 0.30 | 56 | 15 | 896 |
| heavy_equilibrium | 6 | 12 | 8 | 6 | 32 | 7.0 | 0.25 | 56 | 15 | 896 |
| heavy_unholy | 6 | 12 | 8 | 6 | 32 | 8.0 | 0.30 | 56 | 15 | 896 |
| eclipse | 12 | 24 | 16 | 12 | 64 | 14.0 | 0.40 | 72 | 20 | 1152 |

Vanilla reference — gold 2/5/3/1 = 11, tough 0, ×7 (chest 112); iron 2/6/5/2 = 15, tough 0, ×15 (240);
diamond 3/8/6/3 = 20, tough 2, ×33 (528); netherite 3/8/6/3 = 20, tough 3, kb 0.10, ×37 (592).

**The diagnosis, quantified.** Cost is a flat 24 blocks at every Layer-1 rung; the return collapses.

| rung | cost | armor vs vanilla | toughness | chest durability |
|---|---|---|---|---|
| gilded | 24 gold_block | 14 vs 11 (+3) | 0.5 vs 0 | 208 vs 112 (**×1.86**) |
| reinforced_iron | 24 iron_block | 19 vs 15 (+4) | 1.0 vs 0 | 320 vs 240 (**×1.33**) |
| reinforced_diamond | 24 diamond_block | 22 vs 20 (+2) | 2.5 vs 2 | 608 vs 528 (**×1.15**) |
| reinforced_netherite | smithing on the above | 24 vs 20 (+4) | 3.5 vs 3 | 672 vs 592 (**×1.14**) |

216 diamonds for +2 armor, +0.5 toughness and 15% more durability is the complaint, exactly.

---

## 3. Proposed stat table

Each rung designed on its own terms — not one multiplier applied eleven times. Changed cells in **bold**.

| tier | H | C | L | B | total | tough | kbRes | durMult | ench |
|---|---|---|---|---|---|---|---|---|---|
| gilded | **3** | **7** | **5** | **3** | **18** | **1.0** | 0.00 | **20** | 22 |
| reinforced_iron | 3 | **8** | 6 | 3 | **20** | **2.0** | 0.00 | **33** | 12 |
| reinforced_diamond | **4** | **10** | 7 | **4** | **25** | **3.5** | 0.00 | **52** | **14** |
| reinforced_netherite | **5** | **10** | 7 | **5** | **27** | **5.0** | 0.10 | **64** | **17** |
| celestial | 5 | **11** | **8** | 5 | **29** | **6.5** | 0.15 | **78** | 18 |
| equilibrium | 5 | **11** | **8** | 5 | **29** | **6.0** | 0.10 | **78** | 18 |
| unholy | 5 | **11** | **8** | 5 | **29** | **6.5** | 0.15 | **78** | 18 |
| heavy_celestial | 6 | 12 | 8 | 6 | 32 | **10.0** | 0.30 | **96** | 15 |
| heavy_equilibrium | 6 | 12 | 8 | 6 | 32 | **9.0** | 0.25 | **96** | 15 |
| heavy_unholy | 6 | 12 | 8 | 6 | 32 | **10.0** | 0.30 | **96** | 15 |
| eclipse | 12 | 24 | 16 | 12 | 64 | **16.0** | 0.40 | **128** | 20 |

Resulting real durability (helmet / chest / legs / boots):

| tier | durability | chest vs vanilla | absolute chest gain |
|---|---|---|---|
| gilded | 220 / **320** / 300 / 260 | ×2.86 over gold | **+208** |
| reinforced_iron | 363 / **528** / 495 / 429 | ×2.20 over iron | **+288** |
| reinforced_diamond | 572 / **832** / 780 / 676 | ×1.58 over diamond | **+304** |
| reinforced_netherite | 704 / **1024** / 960 / 832 | ×1.73 over netherite | **+432** |
| celestial / equilibrium / unholy | 858 / 1248 / 1170 / 1014 | — | — |
| heavy_* | 1056 / 1536 / 1440 / 1248 | — | — |
| eclipse | 1408 / **2048** / 1920 / 1664 | ×3.46 over netherite | — |

### Per-tier reasoning

- **Gilded** — the only rung that replaces a *worse-than-iron* material, so it gets the biggest identity
  jump: 18 armor beats vanilla iron's 15 while staying under Duality Iron's 20, and 320 chest durability
  (×2.86 gold) makes gold worth forging for the first time. Toughness 1.0 gives it a floor gold never had.
  Stays COMMON, `ArmorAlignment.NONE`, static, empty passives (pinned by `gildedBeatsTheGoldItReplaces`).
- **Reinforced Iron** — lands exactly on vanilla-diamond durability (528 chest) and vanilla-diamond armor
  (20 total) with 2.0 toughness. A deliberate legible landmark: "iron blocks buy you diamond-grade plate."
- **Reinforced Diamond** — first rung to break the vanilla ceiling: 25 total armor, 3.5 toughness, 832 chest.
  The +304 absolute gain is the largest so far, which is the point — the ladder's *absolute* return now grows
  with cost even though the ratio against an ever-stronger vanilla baseline cannot.
- **Reinforced Netherite** — 27 armor / 5.0 toughness / 1024 chest, keeping `fireResistant` and kbRes 0.10.
  +432 durability over vanilla netherite is the biggest single gain on the Layer-1 ladder, matching the fact
  that it costs a full Diamond Duality set *plus* four netherite ingots.
- **Celestial / Equilibrium / Unholy** — nudged to 29 / 78 so they still out-armor Netherite Duality, but the
  gap is deliberately small: their value is the passive suite, not raw plate. Toughness split preserved
  (6.5 specialists, 6.0 Equilibrium) so `versatilityIsNotStrength` still holds.
- **Heavy variants** — defense untouched at 32 (pinned); toughness jumps to 10.0 / 9.0 and durability to 96.
  Toughness is where Heavy should read, and it is uncapped by vanilla, so this is the honest lever for
  "visibly heavier" without inflating armor points.
- **Eclipse** — defense untouched at 12/24/16/12 = 64 (pinned twice); toughness 16.0 and ×128 (2048 chest).

### Deliberately unchanged

- **Knockback resistance** — the whole column. Not requested, not checked by `compare()`, and raising the
  Layer-1 values would collide awkwardly with Equilibrium's 0.10.
- **All `DualityArmorPassives` values** — the restat is defensive stats only. No ability is added or removed.
- **`BASE_DURABILITY`** — the per-slot shape stays; only multipliers move.
- **Eclipse defense and `heavy_celestial` total** — pinned by `DualityArmorLadderTest`; left alone.

**Verified against every existing assertion.** Per-slot columns are non-decreasing along every chain
(helmet 3,3,4,5,5,6,12; chest 7,8,10,10,11,12,24; legs 5,6,7,7,8,8,16; boots 3,3,4,5,5,6,12). Totals strictly
increase 18 < 20 < 25 < 27 < 29 < 32 < 64. Toughness and durability multiplier strictly increase along all
three specialization chains. `equilibrium.toughness 6.0 < celestial 6.5` and `kbRes 0.10 < 0.15`;
`heavy_equilibrium 9.0 < heavy_celestial 10.0` and `0.25 < 0.30`. **`DualityArmorLadderTest` and
`ArmorAlignmentBehaviourTest` need no assertion edits for this restat** — only additive new tests (§10).

Note on the cap: `CombatRules.getDamageAfterAbsorb` clamps `armor - damage/f` (with `f = 2 + toughness/4`),
not `armor` itself, so armor above 20 keeps the term pinned at the 20 cap against larger hits — 25 armor at
3.5 toughness holds the cap up to roughly a 15-damage blow. This is why `DualityArmorTier`'s class javadoc
already forbids lowering the high defence values, and the new table honours that.

---

## 4. Current visual / model architecture

Vanilla `HumanoidArmorLayer`, and nothing else. The path is derived by vanilla from
`DualityArmorTier.getName()` (`"duality:<id>"`) split on `':'` → `duality:textures/models/armor/<id>_layer_N.png`.
`DualityArmorItem.getArmorTexture` overrides that with a per-frame path for animated tiers; it returns `null`
for static tiers and for any non-null `type` (dyeable overlays, which Duality has none of).

**Slot → model-part mapping** (`HumanoidArmorLayer.setPartVisibility`), which decides what a file's regions
can even mean:

| slot | model | parts made visible | layer file |
|---|---|---|---|
| HEAD | outer | `head` + `hat` | `_layer_1` |
| CHEST | outer | `body` + both arms | `_layer_1` |
| FEET | outer | both legs | `_layer_1` |
| LEGS | **inner** | `body` + both legs | `_layer_2` |

`usesInnerModel(slot)` is true only for LEGS. **Consequence: helmet, chestplate and boots all render from the
same `_layer_1` file, separated only by UV region.** "Each piece its own texture file" is not expressible in
this architecture; per-piece design means per-region authoring. And because boots use the layer-1 legs box
while leggings use the layer-2 legs box *at the same time*, the boot region must stay confined to the ankle
rows and sole or it will paint over the greaves.

**64×32 UV partition** (both layers share the sheet layout; regions are the vanilla player-model nets):

| region | rect | rect px | net px actually drawn | layer 1 = | layer 2 = |
|---|---|---|---|---|---|
| head box | x0–31, y0–15 | 512 | 384 | helmet skull/face | unused |
| hat box | x32–63, y0–15 | 512 | 384 | helmet outer shell (crest/visor/horns) | unused |
| legs box | x0–15, y16–31 | 256 | 224 | **boots** | greaves |
| body box | x16–39, y16–31 | 384 | 352 | chest cuirass | belt / tassets |
| arms box | x40–55, y16–31 | 256 | 224 | pauldrons + sleeves | unused |
| spare | x56–63, y16–31 | 128 | 0 | unused | unused |

**Animation** is a texture-path cycle — `FRAME_TICKS = 8`, `FRAME_COUNT = 6` in `DualityArmorItem`. Armor layer
textures are standalone rather than atlas sprites, so `.png.mcmeta` has no effect on them; swapping the path
per frame is the only mechanism Forge offers here. Item icons animate the ordinary way (16×96 strip + mcmeta,
`frametime: 4`).

### Measured state of the shipped assets

All 92 worn files are 64×32 RGBA. Opaque-pixel counts per region (frame 0 for animated tiers):

| tier | L1 head | L1 hat | L1 legs (boots) | L1 body | L1 arms | L2 body | L2 legs | palette L1/L2 |
|---|---|---|---|---|---|---|---|---|
| gilded | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 7 / 6 |
| reinforced_iron | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 7 / 6 |
| reinforced_diamond | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 7 / 6 |
| reinforced_netherite | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 7 / 6 |
| celestial | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 19 / 13 |
| equilibrium | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 20 / 14 |
| unholy | **512** | 0 | 96 | **384** | **256** | 144 | 208 | 20 / 14 |
| heavy_celestial | **512** | **512** | 128 | **384** | **256** | 192 | 208 | 22 / 14 |
| heavy_equilibrium | **512** | **512** | 128 | **384** | **256** | 192 | 208 | 23 / 15 |
| heavy_unholy | **512** | **512** | 128 | **384** | **256** | 192 | 208 | 23 / 15 |
| eclipse | **512** | **512** | 128 | **384** | **256** | 192 | 208 | 23 / 15 |

Rect sizes for reference: head 512, hat 512, legs 256, body 384, arms 256.

What this says:

1. **Head, body and arm regions are 100% opaque on every tier.** The head net only *draws* 384 of those 512
   pixels, so ~128 px are painted in areas the game never samples — the signature of a flood fill, not art.
   There is no visor, no brow, no crest, no gorget, no pauldron edge anywhere on the ladder.
2. **The masks are identical across tiers.** Gilded and Eclipse differ only in the hat shell and 32 boot
   pixels. `everyItemSpriteIsItsOwnPicture` passes today purely because the *colours* differ.
3. **The hat box is the one thing authored deliberately** — empty on the seven lower tiers, filled on the four
   top tiers. It is the only real silhouette differentiator that exists, and it is also 100% filled.
4. **The layer-1 legs box is authored correctly** (96 px ≈ 16-wide × 5 rows + the 4×4 sole), confined to
   ankle-and-sole so it does not cover the greaves. **This must not be broken.**
5. **Layer-2 head, hat, arms and both spare regions are empty on all eleven tiers.** A good invariant, and
   worth asserting so it stays true.

Item icons — frame-0 alpha-mask hashes across the 44 sprites:

| piece | distinct silhouettes | shared mask | px |
|---|---|---|---|
| helmet | **1 of 11** | `6d29d9c044` | 98 |
| chestplate | **1 of 11** | `dfefb5e08e` | 133 |
| leggings | **1 of 11** | `6e52285f93` | 126 |
| boots | **1 of 11** | `c38682e56a` | 122 |

Piece-to-piece differentiation exists; tier-to-tier does not. And icon↔worn palette overlap is 1–4 colours out
of the icon's 8–14 — the direct, file-level proof that the inventory design and the equipped design are not
the same design.

### Architecture conclusion

The redesign ships as **higher-craft 64×32 layer sheets plus redrawn 16×16/16×96 icons**, inside the existing
`HumanoidArmorLayer` + `getArmorTexture` system. No new framework, no Mixin, no GeckoLib, no custom model, no
new render layer, no change to how textures are registered or resolved. Everything the user asked for is
achievable by authoring the regions the architecture already exposes — which is exactly what has never been
done here.

---

## 5. Proposed visual design language per set

Each set gets: a palette (ordered dark→light, with accents), a silhouette lever (what the hat box does), and a
motif that must be recognisable at both 16 px and body scale. Palettes are 7 colours for the four static tiers
(matching their current 7-colour budget) and 14–20 for the animated Duality tiers.

| set | fantasy | core palette | accents | silhouette lever (hat box) | signature motif |
|---|---|---|---|---|---|
| **Gilded** | ornate reinforced magical adventurer | `#1A1208` `#2B1D0E` `#4A3218` `#8A6A2C` `#C9A144` `#E8CC7A` `#FFF3C4` | — | low open circlet with a browband and two short side-plates | gold filigree scrollwork over oiled-leather brigandine |
| **Iron Duality** | practical armored knight | `#15171A` `#2E3338` `#4C545C` `#6E7880` `#9AA5AE` `#C6D0D8` `#EDF2F5` | — | T-slot barbute — narrow eye slot, no ornament | riveted plate; every rivet row is a real pixel row |
| **Diamond Duality** | powerful arcane warrior | `#0E1416` `#1B2A2E` `#2E4A50` `#4A7078` | crystal `#3FD8D0` `#7FF0E8` `#CFFFFB` | faceted crested casque — angular crest running front-to-back | crystal inlays down the sternum and spine; shard knuckles and greave spurs |
| **Netherite Duality** | heavy endgame warrior | `#0B0A0C` `#1C191E` `#2E2930` `#453D46` | ember `#8A2B12` `#D4571F` `#F09A3E` | blunt slab helm with two short forward-swept brow horns | thick slab plate with ember seams glowing in every joint gap |
| **Celestial** | light / holy mage-knight | `#3A2E18` `#9C7F3F` `#C9B37E` `#E4D9BC` `#F6F1E2` | glow `#FFF6C8` `#FFFFFF` | open-faced circlet with a **halo ring** arcing behind the skull | feathered pauldrons, radiant sigil on the breast, robe tail over the greaves |
| **Equilibrium** | balanced arcane battle-mage | `#211E2B` `#4A4560` `#7C7691` `#B9B4C6` `#E8E6EE` | light `#FFF2CF` / dark `#7A3FA0` | **twin crest fins**, one pale one violet, split exactly on the centre line | deliberate mirror asymmetry — one feathered shoulder, one barbed; scale/pendulum on the chest |
| **Unholy** | dark corrupted warrior | `#0C0A10` `#1E1626` `#33223C` `#4E2F4E` | blood `#7E1226` `#B8213A`, necrotic `#C05CD8` | **backswept horns** and a single sunken eye slit | asymmetric barbed spaulder, ribbed cuirass, tattered mantle over the greaves |
| **Heavy Celestial** | siege-priest | Celestial + `#8E8672` iron | glow `#FFF6C8` `#FFFFFF` | **closed great-helm** with a tall halo crown | layered lamellar over the torso, full cuisses, sabatons instead of boots |
| **Heavy Equilibrium** | warded arbiter | Equilibrium + `#5A5568` iron | `#FFF2CF` / `#7A3FA0` | **closed symmetric helm**, both crest fins full height | double-layer breastplate, the scale motif enlarged and centred |
| **Heavy Unholy** | bone-clad reaver | Unholy + bone `#C8BFA6` | `#B8213A` `#C05CD8` | **horned great-helm**, horns full length and curling back | spined spaulders, ribcage cuirass, bone-plated cuisses |
| **Eclipse** | final tier | void `#07060A` `#141020` `#2A1F3C` | corona `#FFFFFF` `#FFF3C0` `#FFC24A`, rift `#6B3FA0` | **crowned helm with an eclipse ring** — dark disc, corona flare, spiked crown | vertical light/dark split down the whole set; winged spaulders (one feathered, one barbed); corona rift down the sternum |

Two rules that make the ladder read as a ladder: **ornament density** climbs monotonically (Gilded filigree →
Iron none → Diamond inlay → Netherite seams → specialization sigils → Heavy layering → Eclipse crown), and
**silhouette closure** climbs monotonically (open circlet → visored → crested → horned → open+halo →
finned → horned → closed great-helm → closed → closed+horns → crowned). Light/Balance/Darkness are separated
by hue *and* by shape: Light is feathered and open, Darkness is barbed and closed, Balance is mirrored.

Anti-bulk rule: only the four Heavy/Eclipse tiers may fill the hat box beyond 60% of its net; the seven lower
tiers keep the player silhouette readable, per the requirement not to obscure the body unless the tier is
intentionally Heavy.

---

## 6. Per-piece design direction

Not four copies of one texture concept. Each piece owns specific UV regions, and each region has its own job.

### Helmet — layer 1, head box + hat box

- **head box** (x0–31, y0–15): the skull that sits flush on the head cube. Faces in the vanilla net order —
  top (8,0), bottom (16,0), right (0,8), front (8,8), left (16,8), back (24,8). This is where the *face*
  lives: brow line, eye slot or open face, cheek plates, chin/gorget top, nape.
- **hat box** (x32–63, y0–15): the 0.5-inflated outer shell. This is the **only** place a helmet can project
  a silhouette — crests, visor brims, horns, halo rings, crowns. Currently empty on seven tiers; every tier
  must use it.
- The 128 px of each box that the net never samples must be **transparent**, not filled. That single change is
  what turns a flood fill into a helmet.

### Chestplate — layer 1, body box + arms box

- **body box** (x16–39, y16–31): front (20,20) 8×12, back (32,20) 8×12, right (16,20) 4×12, left (28,20) 4×12,
  top (20,16) 8×4, bottom (28,16) 8×4. Front carries the breastplate, gorget and the set's chest sigil; the
  **top face is the shoulder line** and must not be the same colour block as the front, or the set reads flat
  from above; the back carries a spine motif so the set is legible from behind.
- **arms box** (x40–55, y16–31): one 4×12×4 sleeve, mirrored to both arms. The **top 4 rows are the pauldron**
  — this is the second silhouette lever after the hat box, and where feathered / barbed / lamellar / winged
  shoulder identity is expressed. Lower rows are the upper-arm sleeve and cuff.
- Because the arms box is mirrored, deliberate left/right asymmetry (Equilibrium, Unholy, Eclipse) must be
  expressed by *front-vs-back* face differences within the sleeve, not by left-vs-right — the architecture
  mirrors the UV and cannot do otherwise without a custom model, which is out of scope.

### Leggings — layer 2, body box + legs box

- **body box** on layer 2 (currently 144–192 px): belt, waist and tassets only. Must stay a belt-and-hip
  shape, not a second torso, because it renders *under* the chestplate on the inner model.
- **legs box** on layer 2 (currently 208 px): the greaves — thigh, knee and shin. Knee is the readable
  landmark: a distinct knee plate per set (rounded gold, plain steel, faceted crystal, slab, feathered,
  split-tone, clawed, layered, heavy, bone, banded).

### Boots — layer 1, legs box

- **legs box** on layer 1, **confined to the bottom rows and sole faces**. Current 96 px (7 tiers) / 128 px
  (4 tiers) is correct and must be preserved as an upper bound: anything taller paints over the leggings'
  greaves, because both render simultaneously.
- Differentiation therefore happens in cuff shape, sole thickness and ankle ornament — gold cuff, riveted
  ankle, crystal heel spur, ember-seamed slab, winged heel, split-tone, claw, sabaton, heavy sabaton, spurred
  bone sabaton, corona-glow sabaton.

### Item icons — 44 sprites, one silhouette each

Each icon must be a **distinct alpha silhouette per tier per piece** (today: one silhouette per piece, shared
by eleven tiers), and must be drawn from the *same palette* as its worn plate. Concrete per-tier silhouettes:

| piece | Gilded | Iron | Diamond | Netherite | Celestial | Equilibrium | Unholy | H·Celestial | H·Equilibrium | H·Unholy | Eclipse |
|---|---|---|---|---|---|---|---|---|---|---|---|
| helmet | open circlet | T-visor barbute | crested casque | horned slab | haloed circlet | twin-fin split | backswept horns | great-helm + halo crown | closed twin-fin | horned great-helm | crowned eclipse ring |
| chestplate | trimmed brigandine | riveted cuirass | inlaid cuirass | seamed slab | feathered mantle | mirrored + scale | barbed asymmetric | lamellar great-cuirass | double-layer symmetric | ribcage cuirass | winged corona cuirass |
| leggings | belted tassets | plain greaves | crystal-banded | ember slab | robe-tailed | split-tone | tattered mantle | full cuisses | heavy symmetric | bone-plated | banded void/light |
| boots | gold-cuffed | riveted ankle | crystal-heeled | slab boots | winged heel | split-tone | clawed | sabatons | heavy sabatons | spurred bone | corona-glow sabatons |

---

## 7. Exact asset / file matrix

All paths under `src/main/resources/assets/duality/`. **Every file listed already exists** — this is a rewrite
of content, not an addition of files. No new registration, no new model JSON, no new lang key for armour.

### Worn layers — `textures/models/armor/`

| set | helmet | chestplate | leggings | boots | files | animation |
|---|---|---|---|---|---|---|
| gilded | `gilded_layer_1.png` head+hat | `gilded_layer_1.png` body+arms | `gilded_layer_2.png` body+legs | `gilded_layer_1.png` legs | 2 | static |
| reinforced_iron | `reinforced_iron_layer_1.png` head+hat | same file, body+arms | `reinforced_iron_layer_2.png` | same L1, legs | 2 | static |
| reinforced_diamond | `reinforced_diamond_layer_1.png` head+hat | same file, body+arms | `reinforced_diamond_layer_2.png` | same L1, legs | 2 | static |
| reinforced_netherite | `reinforced_netherite_layer_1.png` head+hat | same file, body+arms | `reinforced_netherite_layer_2.png` | same L1, legs | 2 | static |
| celestial | `celestial_layer_1_{0..5}.png` head+hat | same files, body+arms | `celestial_layer_2_{0..5}.png` | same L1 files, legs | 12 | 6 frames, 8 ticks |
| equilibrium | `equilibrium_layer_1_{0..5}.png` | same, body+arms | `equilibrium_layer_2_{0..5}.png` | same, legs | 12 | 6 frames |
| unholy | `unholy_layer_1_{0..5}.png` | same, body+arms | `unholy_layer_2_{0..5}.png` | same, legs | 12 | 6 frames |
| heavy_celestial | `heavy_celestial_layer_1_{0..5}.png` | same, body+arms | `heavy_celestial_layer_2_{0..5}.png` | same, legs | 12 | 6 frames |
| heavy_equilibrium | `heavy_equilibrium_layer_1_{0..5}.png` | same, body+arms | `heavy_equilibrium_layer_2_{0..5}.png` | same, legs | 12 | 6 frames |
| heavy_unholy | `heavy_unholy_layer_1_{0..5}.png` | same, body+arms | `heavy_unholy_layer_2_{0..5}.png` | same, legs | 12 | 6 frames |
| eclipse | `eclipse_layer_1_{0..5}.png` | same, body+arms | `eclipse_layer_2_{0..5}.png` | same, legs | 12 | 6 frames |

**92 files total** (4 static × 2 + 7 animated × 12). All stay 64×32 RGBA. Frame count stays 6 and
`FRAME_TICKS` stays 8 — `ItemTextureIntegrityTest.ARMOR_FRAME_COUNT` and `DualityArmorItem.FRAME_COUNT` both
pin 6, and `animationFlagsMatchTheShippedLayers` couples `isAnimated()` to which form ships.

### Item icons — `textures/item/`

| set | files | size | mcmeta |
|---|---|---|---|
| gilded, reinforced_iron, reinforced_diamond, reinforced_netherite | `<id>_{helmet,chestplate,leggings,boots}.png` | 16×16 | **none** (asserted absent) |
| celestial, equilibrium, unholy, heavy_celestial, heavy_equilibrium, heavy_unholy, eclipse | `<id>_{helmet,chestplate,leggings,boots}.png` | 16×96, 6 frames | `<same>.png.mcmeta`, `{"animation":{"frametime":4,"interpolate":true,"frames":[0,1,2,3,4,5]}}` |

**44 sprites + 28 mcmeta.** Counts and per-tier form are fixed by `wornArmourShipsExactlyOneFormPerTier` and
`everyItemSpriteAnimates` — the redesign must not change which tiers animate.

### Models and localisation

| kind | path | change |
|---|---|---|
| item models | `models/item/<id>_{helmet,chestplate,leggings,boots}.json` (44) | **none** — all stay `{"parent":"item/generated","textures":{"layer0":"duality:item/<id>"}}` |
| armour lang | `lang/en_us.json` `armor.duality.*` (36 keys) | **none** — no tooltip line is added or removed by the visual or stat work |
| tooltip lang | `lang/en_us.json` `tooltip.duality.*` (24 keys) | **+1 key** for §8: `tooltip.duality.alignment.incompatible` |

### Pixel budgets — the authorable spec

Targets the new tests enforce, so "make it prettier" is not an implementation step. Ranges, not exact counts,
except where an existing invariant is being preserved.

| region | today (all tiers) | target | rule |
|---|---|---|---|
| L1 head box | 512 / 512 | **300–390** | the 128 never-sampled px must be transparent; unique mask per tier |
| L1 hat box | 0 (×7), 512 (×4) | **60–240** lower seven, **240–384** Heavy/Eclipse | non-zero on all 11; unique per tier; only Heavy/Eclipse exceed 60% of the 384 net |
| L1 body box | 384 / 384 | **300–352** | top face distinct from front; unique per tier |
| L1 arms box | 256 / 256 | **170–224** | top 4 rows are the pauldron; unique per tier |
| L1 legs box (boots) | 96 (×7), 128 (×4) | **80–140**, rows y≥21 + sole only | **preserve** — never covers greaves |
| L2 body box | 144 (×7), 192 (×4) | **120–256** | belt/tassets shape, not a torso; unique per tier |
| L2 legs box | 208 / 208 | **170–224** | distinct knee plate; unique per tier |
| L2 head / hat / arms, both spare boxes | 0 | **exactly 0** | **preserve** |
| worn palette | 7 (×4), 19–23 (×7) | 7 static, 14–20 animated | as §5 |
| icon frame-0 alpha mask | 1 distinct per piece | **11 distinct per piece** | per-tier silhouette |
| icon ↔ worn shared colours | 1–4 of 8–14 | **≥ 60% of icon colours** | the icon ≡ equipped requirement, made checkable |

---

## 8. Alignment incompatibility architecture

### Root cause

Two distinct defects. (a) `validateEquipment` is an equip-time gate only; no path re-evaluates it while worn.
(b) `Affinity.isBlockedBy` returns false for `BALANCED` under every dominance, so the reported Balance case
cannot trigger at all. Separately, `AlignmentValidator.rejectAndReturn` implements the forbidden remedy.

### The model: Equipped ≠ Active

An item's ItemStack never moves. `CuriosPoller` already scans every slot once per 40 ticks and hands the
result to exactly three consumers, in this order:

```
AlignmentManager.onCuriosPoll(player, equipped)      // CuriosPoller.java:40
EquipmentEffectEngine.onEquipmentPoll(player, equipped)  // :41
ResonanceManager.onCuriosPoll(player, equipped)      // :42
```

The whole fix is to make `AlignmentManager` publish an **active subset**, and feed *that* to the two
downstream consumers. Both already deactivate correctly when an id disappears from their input, so the
suppression, the attribute-modifier removal and the automatic restoration all come for free.

### Changes, file by file

**`alignment/Affinity.java`** — add one method; `isBlockedBy` untouched (decision 2).

```java
/** Whether this affinity's effects are suppressed under the given dominance while still worn. */
public boolean isSuppressedBy(@Nonnull AlignmentManager.Dominance dominance) {
    return switch (this) {
        case LIGHT    -> dominance == AlignmentManager.Dominance.DARK;
        case DARK     -> dominance == AlignmentManager.Dominance.LIGHT;
        case BALANCED -> dominance != AlignmentManager.Dominance.BALANCED;
        case NEUTRAL  -> false;
    };
}
```

`BALANCED` is the new rule and the reported case: a Balance relic goes inert the moment dominance is Light or
Dark. No `Affinity` constant is added (`ArmorAlignmentBehaviourTest` forbids that).

**`alignment/AlignmentManager.java`** — `onCuriosPoll` becomes two passes over the same set (decision 1: an
inactive item contributes nothing).

1. **Pass 1** — the existing counting loop over `equipped`, producing a *provisional* dominance. Extract the
   loop body into a private `Dominance dominanceOf(Set<ResourceLocation>)` so it is written once.
2. **Filter** — `active` = ids where `affinityOf(id).isSuppressedBy(provisional)` is false. Unmanaged and
   `NEUTRAL` ids are always active (`affinityOf` already returns `NEUTRAL` for them).
3. **Pass 2** — recompute dominance, `light`/`dark`/`balance` scores, `scoreEffDiff` and `setItemCounts` from
   `active` only. Store `activeEquipment.put(pid, active)`, `dominanceCache.put(pid, finalDom)`, then the
   existing `setScores` / `AlignmentChanged` / `ModNetwork.syncAlignment` tail unchanged.
4. Add `public static Set<ResourceLocation> activeEquipment(UUID)` and
   `public static boolean isActive(UUID, ResourceLocation)`.

**Two passes are provably sufficient.** Suppression only ever removes items that *oppose* the provisional
dominance, and removing them strengthens it: if provisional is LIGHT then Dark and Balanced items drop out,
leaving `lightItems > 0 = darkItems` and `lightItems - 0 > 0`, so pass 2 also yields LIGHT. Symmetric for
DARK. If provisional is BALANCED nothing is suppressed at all, so pass 2 equals pass 1. A third pass can
never differ — asserted in §10 rather than left as a claim. This is also why activity is keyed on
**dominance only** and not on the full `validateEquipment`: the rarity thresholds read scores that are
themselves derived from equipped weights, so a continuous rarity re-check would let every RARE+ item satisfy
its own requirement.

**`CuriosPoller.java`** — one seam, three lines:

```java
feed("alignment", () -> AlignmentManager.onCuriosPoll(player, equipped));
Set<ResourceLocation> active = AlignmentManager.activeEquipment(player.getUUID());
feed("equipment", () -> EquipmentEffectEngine.onEquipmentPoll(player, active));
feed("resonance", () -> ResonanceManager.onCuriosPoll(player, active));
```

`activeEquipment` returns `equipped` as its fallback when no entry exists, so a thrown alignment pass
fails **open** to today's behaviour rather than silently disabling every relic.

**`alignment/AlignmentValidator.java`** — delete the ejection. `onCurioChange` keeps its flavour message (it
is player feedback and its substrings are pinned by `AlignmentGatingAndSyncTest`), but `rejectAndReturn`
loses the `getInventory().add` / `player.drop` / `setStackInSlot(EMPTY)` block and becomes a notify-only
`notifyIncompatible(player, message)` followed by `AlignmentManager.refreshImmediate(player)`. The stack stays
where it is; it is simply inactive from that tick.

**`alignment/AlignmentManager.refreshImmediate`** — currently calls only `onCuriosPoll`, so on an equip change
the engine and resonance lag by up to 40 ticks. Route it through a new
`CuriosPoller.refresh(ServerPlayer)` that runs the same three-consumer sequence, so activation and
deactivation are immediate. No recursion: `CuriosPoller.refresh` calls into `AlignmentManager.onCuriosPoll`,
not back into `refreshImmediate`.

**`client/tooltip/ModTooltips.java`** — append to `appendAlignmentAdvice`, after the existing `✓/✗` line:

```java
if (profile.affinity().isSuppressedBy(dom)) {
    tip.add(Component.translatable("tooltip.duality.alignment.incompatible")
            .withStyle(ChatFormatting.RED));
}
```

Added *only* when incompatible. `dom` is already in scope. This is the one new translatable key —
`tooltip.duality.*` is the right namespace (24 existing keys, e.g. `tooltip.duality.alignment.light`), and
`armor.duality.*` is not, because `localisationCoversTheLadder` forbids orphans there. The four pre-existing
`Component.literal` lines in this method are left alone under the minimal-changes rule.

**`lang/en_us.json`** — one key:

```json
"tooltip.duality.alignment.incompatible": "Your current alignment is incompatible with this item, so it will lose its effects."
```

The client's dominance is fed by `SyncAlignmentPacket` → `setClientDominance`, and `onCuriosPoll` sends the
**final** (pass-2) dominance, so the tooltip and the server agree.

### What "inactive" resolves to, mechanically

| requirement | mechanism |
|---|---|
| no attribute modifiers | id leaves `EquipmentEffectEngine.ACTIVE` → `removePassives(player, id)` runs on the same poll |
| no passive effects | `reconcilePassives` is not called for it |
| no triggered / combat effects | `dispatch` and `dispatchDamage` early-return on ids absent from `ACTIVE` |
| no stat bonuses in queries | `multiplierFor`, `skillDamageBonus`, `resistanceModifier` read the same `ACTIVE` set |
| no resonance bonuses | absent from `ResonanceManager`'s input → `ResonanceProfile.matches` fails → `ResonanceDeactivated` → `ResonanceBonuses.onDeactivated` removes the attribute modifiers and the permanent `MobEffects.REGENERATION` |
| no alignment effects | pass 2 excludes it from weight, item-count, score and `EffectiveDiff` |
| never ejected / dropped / moved | the only code that did so is removed; nothing else writes to a Curios slot |
| restored on switching back | it reappears in `active` → `reconcilePassives` re-adds, resonance re-activates |

---

## 9. All effect paths that must be gated

Full audit — the request explicitly warned against assuming one entry point.

| # | path | verdict | reason |
|---|---|---|---|
| 1 | `EquipmentEffectEngine.onEquipmentPoll` → `ACTIVE` map | **GATED** (via the poller seam) | the primary choke point; controls attribute modifiers, trigger dispatch and query contributions at once |
| 2 | `EquipmentEffectEngine.dispatch` / `dispatchDamage` / `multiplierFor` | **GATED** (downstream of 1) | all early-return on an absent `ACTIVE` entry |
| 3 | `EquipmentEffectEngine.skillDamageBonus` / `resistanceModifier` | **GATED** for Curios; armour part untouched | the `DualityArmorSets` addends sit deliberately outside `multiplierFor`; armour is not alignment-gated |
| 4 | `EquipmentEffectEngine.removePassives` | already correct | runs for every id dropped from `previous` — the restoration path needs no new code |
| 5 | `ResonanceManager.onCuriosPoll` → `ResonanceEvents` → `ResonanceBonuses` | **GATED** (via the poller seam) | a fully independent second effect path: 5 sets, real attribute modifiers, and a permanent Regeneration. `onDeactivated:96` already removes both |
| 6 | `AlignmentManager.onCuriosPoll` weight / dominance / score accumulation | **GATED** (pass 2) | decision 1; two-pass fixed point avoids the feedback loop |
| 7 | `AlignmentValidator.onCurioChange` → `rejectAndReturn` | **CHANGED** | stops ejecting/dropping; notify + refresh only |
| 8 | `ModTooltips.appendAlignmentAdvice` | **CHANGED** | new warning line, translatable, incompatible-only |
| 9 | `ArtifactItem.canEquip` / `RelicItem.canEquip` | **UNCHANGED** | decision 2 — equip rules stay exactly as they are |
| 10 | `AlignmentManager.validateEquipment` | **UNCHANGED** | pinned message substrings `"soul rejects the darkness"` and `"Requires at least 8 Light Alignment"` in `AlignmentGatingAndSyncTest` |
| 11 | `TheCallOfGodItem.onEquip/onUnequip` → `setRelicEquipped` capability | **NOT GATED** — documented | the item has no registered `EquipmentProfile`, so `affinityOf` is `NEUTRAL` and it can never be suppressed. It is also `canUnequip → false` and `DropRule.ALWAYS_KEEP`. Its consumers (BalanceManager, DualityCapability, EclipseBladeEvents/Item, KeybindHandler, StateSwitchPacket, RelicWhisper, the two HUD overlays) are therefore out of scope |
| 12 | `ElementCharmItem` | **NOT GATED** — by design | Design Bible 17 §1.1: charms carry no alignment restriction. Its own javadoc states it deliberately does not extend `ArtifactItem` |
| 13 | `ArtifactEffectRegistry` / `ArtifactEffect` / `ArtifactEffectType` | **NOT GATED** — no runtime path | `grep` confirms `ArtifactEffectType` appears only inside `artifact/effect/`; the class builds `EquipmentProfile`s at `FMLCommonSetupEvent` and never applies anything itself |
| 14 | `ArtifactManager` | **NOT TOUCHED** — vestigial | `grep -rn "ArtifactManager\."` returns no callers |
| 15 | `AlignmentValidator.check(itemId, data)` + its 13-entry `requirements` map | **NOT TOUCHED** — dead | `grep -rn "AlignmentValidator\."` returns no callers; only the `@SubscribeEvent` handler is live |
| 16 | `DualityArmorEvents` / `DualityArmorSets` | **NOT GATED** — by design | armour is always equippable and always active; `ArmorAlignment` is a separate vocabulary from `Affinity` and `ArmorAlignmentBehaviourTest` enforces that separation |

---

## 10. Test strategy

### New — `test/.../armor/ArmorSilhouetteTest.java`

Decodes the shipped PNGs (zlib IDAT + all five scanline filters, no new dependency — the same technique the
existing texture test uses) and asserts the §7 budget table:

- `everyRegionIsShapedNotFilled` — no region is 100% opaque; L1 head ≤ 390, body ≤ 352, arms ≤ 224.
- `everyTierHasItsOwnSilhouette` — per-region opaque-mask SHA-1 is unique across the 11 tiers, for each of
  L1 head, hat, body, arms, legs and L2 body, legs. This is the assertion that fails loudly today.
- `everyTierUsesTheHatBox` — hat-box count > 0 on all 11; ≤ 60% of the 384 net on the seven lower tiers.
- `bootsNeverCoverTheGreaves` — L1 legs box ≤ 140 px and confined to rows y ≥ 21 plus the sole faces.
- `theInnerModelStaysEmptyWhereItIsNeverDrawn` — L2 head, hat, arms and both spare boxes are exactly 0.
- `palettesMatchTheDesignLanguage` — 7 colours on the four static tiers, 14–20 on the seven animated.
- `animationFramesShareASilhouette` — within one animated tier, all six frames have the same alpha mask per
  region (animation is a shimmer, not a shape change).

### New — `test/.../ItemIconIdentityTest.java` (or extend `ItemTextureIntegrityTest`)

- `everyTierHasItsOwnIconSilhouette` — frame-0 alpha mask unique per (piece, tier). Today all 11 collapse to
  one hash per piece; this is the direct test for the failure measured in §4.
- `iconAndWornPlateShareADesign` — ≥ 60% of an icon's frame-0 colours appear in its tier's worn palette. The
  checkable proxy for "inventory appearance and equipped appearance are the same design".
- Existing `everyItemSpriteIsItsOwnPicture`, `everyItemSpriteIsAValidStrip`, `everyItemSpriteAnimates`,
  `staticArmorIcons`, `wornArmourShipsExactlyOneFormPerTier` and `assertEquals(11, knownTiers.size())` must
  all still pass unmodified.

### New — `test/.../armor/ArmorCostJustificationTest.java`

Reads the tier table through `ArmorTierSource`, so it disagrees with the file the moment the file changes:

- `everyUpgradeBeatsTheVanillaItReplaces` — per-slot ≥ vanilla + 1; total ≥ vanilla total + 5; toughness ≥
  vanilla + 1.0; durability multiplier ≥ 1.5 × vanilla's.
- `absoluteDurabilityGainGrowsWithMaterialCost` — chest-durability gain over the vanilla counterpart is
  strictly increasing along gilded → iron → diamond → netherite (+208, +288, +304, +432). Deliberately stated
  as an *absolute* gain: the ratio cannot be monotone against an ever-stronger vanilla baseline, and asserting
  a monotone ratio would be a false claim.
- `vanillaUpgradesStayUnderTheSpecializationTiers` — every Layer-1 total < `celestial.totalDefense()`, every
  Layer-1 toughness < `celestial.toughness()`, every Layer-1 durability multiplier <
  `celestial.durabilityMultiplier()`.
- The full 44-cell matrix: for each of the 11 tiers × 4 pieces, assert the parsed defence value and the
  derived `BASE_DURABILITY[slot] × multiplier` against the §3 table.

### New — `test/.../alignment/AlignmentActivationTest.java`

Pure-Java, no ModLauncher — `AlignmentManager`'s static caches are reachable via `setClientDominance`,
`get(pid)` and the new `activeEquipment`. Covers the six required regressions plus convergence:

| test | asserts |
|---|---|
| `compatibleItemIsActive` | a Light profile under LIGHT dominance is in `activeEquipment` |
| `incompatibleItemStaysInCurios` | the poll never writes to a Curios handler; the scanned set is unchanged across a poll |
| `incompatibleItemHasZeroGameplayEffect` | the id is absent from `activeEquipment`, hence from the set handed to the engine and resonance |
| `switchingBackRestoresTheEffect` | LIGHT → BALANCED returns a Balance id to `activeEquipment` |
| `nothingIsEverDroppedOrEjected` | `AlignmentValidator` source contains none of `getInventory().add`, `player.drop`, `setStackInSlot` |
| `tooltipWarnsOnlyWhenIncompatible` | `Affinity.isSuppressedBy` truth table across all 4 affinities × 3 dominances (12 cases), which is exactly the tooltip's condition |
| `balancedItemIsSuppressedOffBalance` | the reported case: BALANCED affinity is suppressed under LIGHT *and* under DARK, active under BALANCED |
| `activationReachesAFixedPointInTwoPasses` | running the filter a third time changes neither the active set nor the dominance, for a matrix of mixed loadouts |
| `suppressionDoesNotChangeEquipRules` | `Affinity.isBlockedBy` still returns false for BALANCED under every dominance (decision 2) |

### Existing tests that must keep passing unmodified

`DualityArmorLadderTest` (all of it — verified in §3 that the new numbers satisfy `compare()` and every pinned
value), `ArmorAlignmentBehaviourTest` (all of it, including `versatilityIsNotStrength`, which the 6.5/6.0 and
10.0/9.0 toughness split preserves), `ItemTextureIntegrityTest`, `AlignmentGatingAndSyncTest`,
`EquipmentTooltipIntegrityTest`.

Run with `./gradlew test`.

---

## 11. Regression risks

| # | risk | severity | mitigation |
|---|---|---|---|
| 1 | `ArmorTierSource` parses `DualityArmorTier` positionally; a reordered or added constructor argument silently shifts every stat | **high** | the restat changes only *values*. `ARGUMENT_COUNT` stays 16, argument order and the 13-component passives record stay identical, and enum constants stay at exactly 4-space indentation (`HEADER` regex depends on it) |
| 2 | Excluding inactive items from dominance could oscillate at 40-tick period | **high** | proven convergent in two passes (§8) *and* asserted by `activationReachesAFixedPointInTwoPasses` |
| 3 | A continuous *rarity* re-check would let every RARE+ item satisfy its own score requirement | **high** | avoided by design: activity keys on dominance only; `validateEquipment` is untouched |
| 4 | Existing HUD / `EffectiveDiff` numbers change for mixed loadouts (decision 1) | medium | intended and stated; `AlignmentGatingAndSyncTest` drives `setScores`/`setItemCounts` directly and is unaffected |
| 5 | An exception in the alignment pass could disable every relic at once | medium | `activeEquipment` falls back to `equipped` — fails open to today's behaviour, and `CuriosPoller.feed` still isolates each consumer |
| 6 | Removing `rejectAndReturn`'s body while its message substrings are pinned | medium | the message stays; only the stack manipulation goes |
| 7 | Boots region growing past the ankle rows would paint over leggings | medium | `bootsNeverCoverTheGreaves` caps it at 140 px and rows y ≥ 21 |
| 8 | Arms UV is mirrored, so left/right asymmetry cannot be authored | medium | §6 states this explicitly: asymmetry is expressed front-vs-back within the sleeve; no custom model is introduced |
| 9 | `everyItemSpriteIsItsOwnPicture` hashes the resting frame — all 44 redesigned icons must still differ in frame 0 | medium | per-tier silhouettes make this strictly easier than today, where only colour separates them |
| 10 | Changing which tiers animate would break `animationFlagsMatchTheShippedLayers` and `staticArmorIcons` | medium | the static/animated split and the 6-frame count are frozen |
| 11 | `localisationCoversTheLadder` forbids orphan `armor.duality.*` keys | low | the new key is `tooltip.duality.*`, and no `armor.duality.*` key is added or removed |
| 12 | `refreshImmediate` now driving three consumers could re-enter | low | `CuriosPoller.refresh` calls `onCuriosPoll`, never `refreshImmediate` |
| 13 | 92 + 44 PNGs is a large mechanical surface; a single wrong-size file breaks the texture tests | low | `ArmorSilhouetteTest` and the icon tests assert dimensions and per-region budgets on every file, so a mistake fails in CI rather than in game |

---

## 12. Implementation phases

Ordered so each phase is independently testable and independently revertable.

**Phase 1 — Alignment activation (code only, no assets).** — **DONE**
`Affinity.isSuppressedBy` → `AlignmentManager` two-pass + `activeEquipment`/`isActive` →
`CuriosPoller.refresh` seam → `AlignmentValidator` ejection removal → `ModTooltips` warning + the one lang
key. Then `AlignmentActivationTest`. Nothing in the armor package is touched.

**Phase 2 — Stat restat (one file).** — **DONE**
Edit the 11 constants in `DualityArmorTier.java` to the §3 table. Add
`ArmorCostJustificationTest`. Confirm `DualityArmorLadderTest` and `ArmorAlignmentBehaviourTest` pass with no
edits — if either needs an edit, the table is wrong, not the test.

**Phase 3 — Visual test harness before any art.** — **DONE**
Write `ArmorSilhouetteTest` and the icon-identity tests **first**, against the current assets, and confirm
they fail with the measurements in §4. That turns the visual bar into a red suite and removes "make it
prettier" from the process.

**Phase 4 — Worn layers, tier by tier, in ladder order.** — **DONE**
Gilded → Iron → Diamond → Netherite (8 static files), then Celestial → Equilibrium → Unholy →
Heavy ×3 → Eclipse (84 animated files). Author each tier's L1 (head, hat, body, arms, legs regions) and L2
(body, legs regions) to the §5/§6/§7 spec, run the silhouette suite after each tier, and keep the six frames
of an animated tier sharing one alpha mask.

**Phase 5 — Item icons, same order.** — **DONE**
16 static 16×16 icons, then 28 animated 16×96 strips (mcmeta files already exist and stay byte-identical).
Each icon drawn from its tier's worn palette so `iconAndWornPlateShareADesign` passes, and to its own §6
silhouette so `everyTierHasItsOwnIconSilhouette` passes.

**Phase 6 — Full suite + in-game verification.** — **PARTIAL**
`./gradlew test`, then the §13 checklist in a dev client. The suite is green. The §13 checklist
requires a running client and has not been performed, so no claim is made about how the worn
models actually look in game - only that the silhouette and icon-identity suites pass against the
authored assets.

---

## 13. In-game verification checklist

**Alignment activation**

1. Start Balanced. Equip a Balance relic (e.g. one built on `AlignmentWeight.balanced(4, 8)`). Confirm its
   effect is live and its tooltip shows `✓ Can equip` with **no** warning line.
2. Equip two Light artifacts to push dominance to LIGHT. Within 2 s (40 ticks) confirm: the Balance relic is
   **still in its Curios slot**, its attribute modifiers are gone (F3 or `/attribute`), its tooltip now shows
   the red incompatibility line, and nothing appeared in the inventory or on the floor.
3. Remove one Light artifact to return to BALANCED. Confirm the relic's effects come back automatically with
   no re-equip.
4. Repeat 1–3 with a Light relic under DARK dominance and a Dark relic under LIGHT dominance.
5. Form a resonance set (e.g. `warden_legacy`), then break its alignment compatibility. Confirm the
   `+8 ARMOR / +4 TOUGHNESS / +0.5 KNOCKBACK` modifiers and any permanent Regeneration are removed, and
   return on switching back.
6. Fill the inventory completely, then trigger an incompatible equip. Confirm nothing is dropped — the old
   `player.drop` path is gone.
7. Confirm `The Call of God` is unaffected in every case (no profile → always NEUTRAL → never suppressed).
8. Confirm an Element Charm is unaffected in every case.

**Stats**

9. `/give` each of the 44 pieces; confirm the tooltip armor/toughness values match §3 and durability matches
   the derived table.
10. Wear full Iron Duality and confirm its chest durability reads 528 — the intended "diamond-grade from iron
    blocks" landmark.
11. Confirm the Gilded → Iron → Diamond → Netherite → specialization → Heavy → Eclipse ladder never regresses
    on any single slot, and that no Layer-1 set out-performs Celestial on armor, toughness or durability.
12. Take a large hit (e.g. a boss melee) in Diamond Duality and in Netherite Duality; confirm the higher
    toughness measurably changes damage taken, since armor above 20 only pays off through the toughness term.

**Visuals**

13. For each of the 11 sets, in third person at default FOV: the helmet reads as a helmet (visible brow/visor
    or halo/crest, not a solid block), pauldrons are visible on the shoulder line, the knee plate is visible on
    the greaves, and the boots stop at the ankle without covering the greaves.
14. Confirm each set is distinguishable from every other at ~10 blocks, and that Light / Balance / Darkness
    read differently by shape as well as hue.
15. Confirm the three Heavy sets read as heavier than their base, and Eclipse reads as the final tier.
16. Confirm the seven lower tiers do not obscure the player silhouette; only Heavy/Eclipse are allowed to.
17. Side-by-side: hold each piece in hand / view it in the inventory, then wear it. Confirm the icon and the
    worn plate are recognisably the same design — the CRITICAL requirement.
18. Confirm animated tiers still shimmer in step across all four pieces (one `tickCount`-derived frame) and
    that the shimmer does not change the silhouette.
19. Confirm no z-fighting or texture bleed between leggings (layer 2) and boots/chestplate (layer 1).

---

## 14. Explicitly NOT touched

**Frameworks and architecture**

- No Mixins introduced. No GeckoLib. No Forge→Fabric change. No new dependency in `build.gradle`. Access
  transformers stay commented out.
- No custom armor model, no `HumanoidModel` subclass, no `IClientItemExtensions#getHumanoidArmorModel`, no new
  render layer. `HumanoidArmorLayer` and `DualityArmorItem.getArmorTexture` remain the whole rendering story.
- Layer textures stay 64×32; `FRAME_COUNT` stays 6; `FRAME_TICKS` stays 8; which tiers animate is frozen.
- `DualityArmorItem` is not made an `ICurioItem` and gains no `canEquip` — armour stays always-equippable.

**Armor content and progression**

- No armor tier added or removed; `ArmorTierSource.LADDER` order is unchanged.
- No recipe changed: the 24-blocks-per-set Layer-1 shape, the netherite `smithing_transform`, the
  `#duality:heavy_<piece>s` tag and every ingredient stay as they are.
- No `DualityArmorPassives` value changed; no ability, passive, night vision, regen, lifesteal, Eclipse Ward
  or Eclipse resonance profile altered. `HEAVY_MOVEMENT_PENALTY` stays −0.40.
- `BASE_DURABILITY`, the knockback-resistance column, `ArmorAlignment` metadata per tier, `Rarity` per tier,
  `fireResistant` on Netherite, repair ingredients and equip sounds all unchanged.
- Eclipse defence `12/24/16/12`, `eclipse.totalDefense() == 64` and `heavy_celestial.totalDefense() == 32`
  stay exactly as pinned.
- All 44 `models/item/*.json` stay byte-identical; all 28 `.png.mcmeta` files stay byte-identical.
- No `armor.duality.*` lang key added, removed or reworded.
- `registry/ModItems.java` untouched — the registration loop's exact strings are test-pinned.

**Alignment and equipment**

- `AlignmentManager.validateEquipment` semantics and every rejection message unchanged, including
  `"soul rejects the darkness"` and `"Requires at least 8 Light Alignment"`.
- `Affinity.isBlockedBy` unchanged; no `Affinity` constant added. `ArtifactItem.canEquip` and
  `RelicItem.canEquip` unchanged. `AlignmentValidator`'s `requirements` map and `check` left alone (dead, but
  out of scope).
- No change inside `equipment/` or `resonance/` — both are gated purely by what the poller hands them.
- `EquipmentProfile`, `EquipmentEffect`, all 24 `EquipmentEffectType` implementations,
  `EquipmentCondition`, `EquipmentTrigger` and the modifier-UUID seeds unchanged.
- `TheCallOfGodItem`, the `hasRelicEquipped` capability and all of its consumers unchanged.
- `ElementCharmItem` and the Element Charm system unchanged.
- `ArtifactManager`, `ArtifactEffectRegistry`, `ArtifactEffect`, `ArtifactEffectType` unchanged.
- The four pre-existing hardcoded `Component.literal` lines in `ModTooltips.appendAlignmentAdvice` are left as
  they are; only the new warning line uses a translatable key.

**Unrelated systems** — Boss Framework, Elite Mob System, Progression, Combat Intelligence, Element/Elemental
Monster systems, world events, Presence, Codex, World Memory, loot tables and worldgen are all out of scope.
