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

Rather than creating dozens of obscure element combinations, Duality focuses strictly on **high-impact, meaningful gameplay reactions**:

| Reaction | Primary Pair | Gameplay Effect |
|---|---|---|
| **Steam** | Fire + Water | High thermal damage burst; creates a vapor cloud. |
| **Melt** | Fire + Ice | Liquefies frozen armor, dealing bonus thermal damage. |
| **Frozen** | Water + Ice | Encases the target in ice, immobilizing them for 3 seconds. |
| **Electro-Charged** | Lightning + Water | Causes continuous shock damage that chains to nearby wet entities. |
| **Magma** | Fire + Earth | Melts target armor attributes by 25% with molten damage over time. |
| **Bloom** | Water + Nature | Spawns healing spores while amplifying nature damage over time. |
| **Shatter** | Ice + Earth | Heavy physical impact against a frozen target deals true impact damage. |
| **Abyssal Decay** | Darkness + Nature | Corrupts plant and life force for wither damage over time with lifesteal. |
| **Overcharge** | Lightning + Wind | Increases attack speed and chains electric sparks to nearby enemies. |

---

## 7. Wind Element Identity & Amplification

### 7.1 Neutral Alignment & Anemo Support Role

Wind is the sole **Neutral** element in Duality. It serves three primary combat functions:
1. **Crowd Control:** Pulls dispersed enemies together into a tight vortex.
2. **Element Amplifier:** Increases all incoming non-neutral elemental damage taken by affected targets.
3. **Swirl Catalyst:** Spreads pre-existing elemental afflictions (Fire, Ice, Water, Lightning, etc.) from one target to all nearby surrounding foes.

### 7.2 Example Anemo Interaction
1. Player casts a **Fire Charm** on enemy A, applying *Fire Affliction*.
2. Player casts a **Wind Charm** on enemy A.
3. **Result:**
   - Enemy A and nearby enemies B & C are pulled together.
   - *Fire Affliction* swirls and spreads instantly to B & C.
   - All affected targets take +20% increased Fire damage for the duration.

---

## 8. Development Roadmap & System Priorities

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
