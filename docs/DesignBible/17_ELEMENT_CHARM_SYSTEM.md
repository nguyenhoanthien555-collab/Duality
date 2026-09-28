# Duality — Game Design Bible
## 17 — Element Charm System & Alignment Framework

**Version:** 1.0  
**Status:** Foundation Document  
**Classification:** Internal System Specification  
**Last Revised:** 2026-08-04  
**Depends On:** [00_GAME_VISION.md](00_GAME_VISION.md), [01_CORE_FRAMEWORK.md](01_CORE_FRAMEWORK.md)

---

## Table of Contents

1. [Purpose & Morality Philosophy](#1-purpose--morality-philosophy)
2. [Element Alignments](#2-element-alignments)
3. [Element Acquisition & Rarity Tiers](#3-element-acquisition--rarity-tiers)
4. [The Element Charm Itemization Model](#4-the-element-charm-itemization-model)
5. [Dual Active Skill Equipping (G & H Keybinds)](#5-dual-active-skill-equipping-g--h-keybinds)
6. [Elemental Reaction Matrix](#6-elemental-reaction-matrix)
7. [Wind Element Identity & Amplification](#7-wind-element-identity--amplification)
8. [Development Roadmap & System Priorities](#8-development-roadmap--system-priorities)

---

## 1. Purpose & Morality Philosophy

### 1.1 The Core Meaning of Duality

Duality is **not** a traditional Light (Good) versus Darkness (Evil) faction binary.

> **"Power does not define morality. The player's choices define how the power is used."**

Alignment represents the **nature and origin of power**, not moral virtue or wickedness:
- **Light-aligned power** represents natural, ambient, and life-giving energy flowing through the world.
- **Dark-aligned power** represents concentrated, primordial, volatile, and destructive forces.
- Neither force is morally superior. A player wielding Dark-aligned Fire or Ice to protect others is no less heroic than one using Light-aligned Water or Lightning.

---

## 2. Element Alignments

The 9 built-in elements are divided strictly by their alignment nature:

| Alignment | Elements | Justification & Identity |
|---|---|---|
| **Light Alignment** | **Water, Earth, Nature, Lightning** | Natural, ambient, life-sustaining energy. *Note: Lightning is Light-aligned because it represents pure natural energy, not literal illumination.* |
| **Dark Alignment** | **Fire, Ice, Darkness** | Volatile, entropic, primordial, and destructive forces. |
| **Neutral** | **Wind** | Free-flowing, non-aligned medium that amplifies, swirls, and spreads other elements. |

---

## 3. Element Acquisition & Rarity Tiers

### 3.1 Normal Elements
- **Elements:** Water, Earth, Nature, Lightning, Fire, Ice, Wind.
- **Sources:** Discovered in dungeon loot chests, world exploration rewards, structure injections, and elite mob drops.
- **Role:** Foundational building blocks for early-to-mid game combat and reaction playstyles.

### 3.2 Rare & Late-Game Boss Elements
- **Elements:** Light, Darkness.
- **Sources:** **Boss-Exclusive Drops.** Dropped solely by major boss encounters (e.g., L'Ender Cataclysm bosses, Blue Skies bosses, and The Arbiter).
- **Role:** Unique, high-impact late-game power sources representing transcendent mastery over the highest tiers of elemental energy.

---

## 4. The Element Charm Itemization Model

### 4.1 Replacing the Vision Skill Library

The previous design pattern ("One Vision = multiple built-in skills") is officially replaced by the **Element Charm Itemization Model**.

Instead of unlocking abstract skill slots on a Vision container:
1. **Elemental skills exist as physical, collectible items called Charms (`ElementCharmItem`).**
2. Each Charm item encapsulates a specific elemental ability and its runtime parameters.
3. Multiple Charms can exist for the same element, offering distinct abilities, scaling, or rarity tiers.

#### Example:
- **Fire Charm:** Grants the *Fireball* skill (launches a basic explosive sphere of fire).
- **Infernal Fire Charm:** Grants the *Infernal Fireball* skill (launches an enhanced, multi-burst infernal projectile).
- Both Charms belong to the **Fire** element, but exist as separate collectible items with distinct loot sources and stats.

### 4.2 Charm Rarity Tiers
- **Common / Uncommon Charms:** Basic elemental strikes (found in surface structure chests & mob drops).
- **Rare / Epic Charms:** Advanced AoE and shield abilities (found in deep dungeons & ancient ruins).
- **Legendary Charms:** Boss-exclusive variants featuring unique secondary effects and high stat scaling.

---

## 5. Dual Active Skill Equipping (G & H Keybinds)

### 5.1 Tactical Restraint

To prevent bloated skill bars and maintain deliberate, rhythmic combat:
- **Players equip exactly TWO active Element Charms simultaneously.**
- Active Skill Slots are mapped to primary combat keybinds:
  - **`G` Key:** Primary Active Charm Slot (Slot 1)
  - **`H` Key:** Secondary Active Charm Slot (Slot 2)

### 5.2 Combat Depth via Element Pairing

Combat depth comes from **choosing two complementary elements** and executing rapid reactions, not from cycling through long skill bars.

#### Example Playstyles:
- **Steam Weaver (`G`: Fire Charm + `H`: Water Charm):** Apply Water with `H`, detonate with Fire on `G` to trigger *Steam* damage bursts.
- **Electro Shocker (`G`: Lightning Charm + `H`: Water Charm):** Wet targets with `H`, shock with `G` to cause *Electro-Charged* AOE chain reactions.
- **Swirl Catalyst (`G`: Fire Charm + `H`: Wind Charm):** Ignite targets with `G`, amplify and spread burning fire across entire groups using Wind on `H`.

---

## 6. Elemental Reaction Matrix

> **Doctrine revision (owner decision, 2026-09-13, elemental reactions engagement).** This section
> originally promised to avoid "dozens of obscure element combinations" and shipped nine high-impact
> reactions. The owner has since decided the opposite, on purpose: **the complete matrix *is* the
> high-impact version** — every elemental pair a player can land reads as a designed moment with its
> own damage shape, state or hazard, layered sound family and coded geometry. The old nine-row table
> is preserved in git history; the thirty-six-row matrix below is the contract the mod now ships.

Thirty-six reactions cover every pairing of the nine elements. Six of them spawn a damage-dealing
hazard entity (the bloom-style family, bolded in the table); the rest are instant hits or
short-lived states. Every reaction resolves through one executor seam, plays one of nine layered
sound families keyed to its *verb element* — the element whose character the reaction expresses; a
quench is Fire's story, a superconductor is Lightning's — and renders through the shared
coded-geometry catalog (`ReactionShapes`/`ReactionVfxCatalog` through
`ReactionRenderTypes.REACTION_GLOW`), so the visuals survive any particle setting on the options
screen.

> **VFX revision (owner order, 2026-09-15, reaction loudness audit).** Three changes, all
> presentation — damage, radii and cadences are untouched:
> 1. **No more see-through-blocks.** The visuals first drew through `RenderType.lightning()`,
>    which flushes into the weather render target and its stale depth buffer — reaction geometry
>    glowed through terrain (frost patches through hills, the storm column through the ground).
>    Every reaction visual now draws through `ReactionRenderTypes.REACTION_GLOW` — the same
>    additive vertex path, depth-tested against the main render target, correct in every graphics
>    mode.
> 2. **Seven motifs, not one.** The catalog's old composition was one ring + one billboard for
>    all 36 reactions, varied only by colour — the owner's verdict: "không dùng mô típ giống
>    nhau". The vocabulary is now seven distinct silhouettes assigned by each reaction's verb:
>    BURST (blast ring), CONVERGE (collapsing ring), SPARK (snapping arcs), POP (a light flick —
>    bloom, steam, pollen, ash, frost spore), RISING (slim glow column), SHELL (warding bubble),
>    STREAK (crossed shear blades). The six hazards got the same treatment: seed pip (bloom),
>    jittering charged pip (spore battery — its outer ring deleted by the same order), filled
>    pool + hot heart (magma), crust ring + mist (frost), slim rotating column (storm), bare
>    breathing shells (vapor). Bloom's outer wire ring is deleted outright — a bloom is nothing
>    but small particles around a swelling seed.
> 3. **Everything quieter and smaller.** Flash life 16→12 t, all motif dimensions roughly a
>    third to a half, hazard visuals scaled to ~60% of their damage radius via each entity's
>    `VISUAL_RADIUS_SCALE` (the storm cell's ground ring keeps the *true* zap radius — it is the
>    one hazard whose damage reaches far past its visible body), and every reaction sound dropped
>    a step (catalog flash 0.65→0.45, per-hazard pulses and bursts scaled likewise).

| Reaction | Elements | Effect |
|---|---|---|
| **Steam** | Fire + Water | 3.0 direct burst, then one **Vapor Cloud** lingers ~4 s, scalding whatever crosses it |
| **Firestorm** | Fire + Wind | Fire kept and duration reset, Wind consumed as catalyst; 3.0 AoE + Fire RES Down (-40%) |
| **Electro-Charged** | Water + Lightning | persistent - both elements remain; 3.0 shock per 20 t for 100 t, chaining to wet foes |
| **Frozen** | Water + Ice | 0 initial damage; encases the target - hard CC blocking movement, attacks and casts |
| **Squall** | Water + Wind | radial gale shoving everything outward from the victim - spacing, no damage |
| **Bloom** | Water + Nature | no damage of its own; spawns one stationary **Bloom Core** that bursts after its prime |
| **Overcharge** | Lightning + Fire | reaction damage discharged outward through chained sparks |
| **Magnetize** | Lightning + Earth | 4.0 damage plus a 40-t magnetic slow (-30%); both elements consumed |
| **Storm Cell** | Lightning + Wind | no damage of its own; spawns one roaming **Storm Cell** that discharges on nearby foes |
| **Galvanic Growth** | Lightning + Nature | 2.0 zap on contact, then a **Spore Battery** hazard ticks against the area |
| **Melt** | Ice + Fire | 6.0 direct thermal damage; both elements consumed |
| **Superconductor** | Ice + Lightning | single cold-metal shock burst; lands harder on a victim still holding Frozen |
| **Shatter** | Ice + Earth | heavy true impact damage against a frozen target |
| **Rime Gale** | Ice + Wind | freezing gust that carries the Ice aura off the victim onto nearby foes (swirl spread) |
| **Frost Spore** | Ice + Nature | plants one **Frost Spore** - a ~4 s creeping ice-flower zone that chills, slows and blooms underfoot |
| **Prism** | Ice + Light | leaves a refraction window - the next elemental hit on the victim lands amplified |
| **Magma** | Earth + Fire | 4.0 direct, resistance-scaled, plus one **Magma Puddle** poured at the contact point |
| **Mudslide** | Earth + Water | the ground turns to mud - 45% slow and a jump that no longer clears the ground |
| **Sandstorm** | Earth + Wind | grit in the eyes - blindness plus a small chip of abrasion damage |
| **Overgrowth** | Earth + Nature | roots seize the victim ~1.5 s (Slow 6) and open an element-amp window |
| **Burning** | Nature + Fire | Duality-owned burning state - 1.5 per 20 t while the Nature fuel persists; Fire consumed |
| **Pollen Burst** | Nature + Wind | carries the Nature aura off the victim onto nearby foes (swirl spread) |
| **Purify** | Light + Fire | 3.5 direct, resistance-scaled; both elements consumed |
| **Cleanse** | Light + Water | resonance - purges lingering healing-denial states and escalates Light; Water consumed |
| **Aurora** | Light + Lightning | resonance - 5.0 damage and radiance arcs to a capped number of nearby hostiles |
| **Sanctum** | Light + Earth | resonance - 3.0 damage plus a temporary Armor/Knockback Resistance field |
| **Radiant Gale** | Light + Wind | luminous wind - shoves the victim back and lights it up, glow carrying to neighbors |
| **Verdance** | Light + Nature | resonance - 3.0 damage plus a short periodic regeneration; Light preserved |
| **Eclipse** | Light + Darkness | the signature conflict - 12.0 burst with knockback, the Light pair's heaviest moment |
| **Ashen Blight** | Darkness + Fire | the fire is smothered into ash - Wither I plus an armor-ignoring damage drip |
| **Abyssal Decay** | Darkness + Water | 7.0 direct and healing cut -30% for 100 t; both elements consumed |
| **Void Current** | Darkness + Lightning | 7.0 damage and a dark-electric fork into a capped number of nearby foes |
| **Hoarfrost Curse** | Darkness + Ice | freeze-lite curse - 60% slow plus Wither; any fire damage thaws it |
| **Collapse** | Darkness + Earth | 12.0 burst with knockback; both elements consumed |
| **Umbral Maw** | Darkness + Wind | the inverse of Squall - drags the nearest bodies into the shadow instead of throwing them |
| **Blight** | Darkness + Nature | 6.0 initial, then self-sustaining decay at 2.0 per 20 t |

**Author-safety rule (owner rule, 2026-09-13 smoke).** A diffusion reaction — swirl spread, splash,
touch, radial knockback, or a hazard entity's area pulse — never hits the player who caused it.
Spread targets are gathered excluding both the reaction's origin *and* its author, and the hazard
entities store their author at spawn and exclude them for their whole lifetime.

**Fire ↔ vanilla-fire sync (owner rule, 2026-09-13 smoke).** The fire element never stacks a second
fire damage stream on top of a vanilla burn: while the target carries vanilla fire ticks (lava,
set-fire, or the element's own 2-second opening ignite), the element's periodic damage stays
silent — the vanilla burn *is* the fire damage — while the affliction still displays and still
feeds reactions. When the vanilla burn expires while the affliction is live, the element's damage
resumes for the remaining window (~2 s vanilla + ~4.5 s element at Basic intensity, in line with
Lightning's budget).

---

## 7. Wind Element Identity & Amplification

### 7.1 Neutral Alignment & Anemo Support Role

Wind is the sole **Neutral** element in Duality. It serves three primary combat functions, all shipped:
1. **Crowd Control:** the gale verbs space or drag crowds — **Squall** (Water + Wind) shoves everything outward from the victim; **Umbral Maw** (Darkness + Wind) drags the nearest bodies into the shadow.
2. **Element Amplifier:** Wind is the consumable catalyst of the matrix's amplification reactions — **Firestorm** keeps Fire alive, resets its duration and applies Fire RES Down (-40%); **Storm Cell** (Lightning + Wind) spawns a roaming discharger that keeps zapping after the gust.
3. **Swirl Catalyst:** the shared `ReactionSwirl` primitive spreads a pre-existing elemental affliction off the victim onto all nearby foes — Ice for **Rime Gale**, Nature for **Pollen Burst** — never onto the player who caused it (author-safety rule, §6).

### 7.2 Example Anemo Interaction (as shipped)
1. Player casts a **Fire Charm** on enemy A, applying *Fire Affliction*.
2. Player casts a **Wind Charm** on enemy A — **Firestorm** (Fire + Wind).
3. **Result:**
   - Fire is kept and its duration reset; Wind is consumed as the catalyst.
   - A 3.0 AoE burst lands around A, and A carries **Fire RES Down (-40%)** — the amplification is a resistance debuff on the target, not a flat damage bonus.

---

## 8. Development Roadmap & System Priorities

> **Status note (2026-09-13, elemental reactions engagement).** §8.1 items 5–6 (reaction balancing
> and the wind mechanics) and the §8.2 lines for ground hazards (magma puddles, vapor clouds, spore
> patches) and enhanced reaction VFX are **shipped** — 36 reactions, six hazard entities, nine
> layered sound families, a coded-geometry visual catalog. See
> `docs/ELEMENTAL_REACTIONS_CHANGELOG.md`. The items below are kept as the historical plan.

### 8.1 High Priority (Immediate Sprints)
1. **Element Charm Item System (`ElementCharmItem`):** Create the physical item class, Charm NBT capability storage, and slot equipping mechanics.
2. **Element Charm Loot Generation:** Inject Charms into vanilla and modded dungeon loot tables & chest modifiers.
3. **Element Charm Rarity & Progression:** Establish stat scaling, item tooltips, and rarity borders.
4. **Boss-Exclusive Light/Dark Charms:** Implement rare Light & Darkness Charms dropped exclusively by major boss encounters.
5. **Reaction Balancing:** Fine-tune damage formulas, status durations, and cooldowns for the 9 core reactions.
6. **Wind Gameplay Mechanics:** Implement vortex pull, swirl affliction spreading, and elemental damage amplification.

### 8.2 Medium Priority
- **Legendary Charms:** Unique boss-variant Charms with specialized secondary passives.
- **Element-Specific Casting Animations:** Custom third-person and first-person casting animations.
- **Enhanced VFX & Particle Systems:** World-space 3D rings, particle swirls, and hit impact visual effects.
- **Advanced Reaction Effects:** Secondary ground hazards (magma puddles, vapor clouds, spore patches).

### 8.3 Low Priority (Explicitly Avoided)
- Endless expansion of raw skill counts.
- Creating dozens of minor, redundant abilities per element.
- Restoring multi-skill Vision skill bars.
