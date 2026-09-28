# Duality — Game Design Bible
## 04 — Threat Framework

**Version:** 1.0
**Status:** Approved
**Classification:** Internal Game Design Document
**Last Revised:** 2026-07-31

**Depends On:**
- [00_GAME_VISION.md](00_GAME_VISION.md) — Project identity and non-negotiable rules
- [01_CORE_FRAMEWORK.md](01_CORE_FRAMEWORK.md) — Architecture and module boundaries

**Documents Depending On This One:**
- 05_Encounter_Framework.md (planned)
- 06_Living_Codex.md (planned)
- 07_Adaptive_Boss_AI.md (planned)
- 08_World_Events.md (planned)
- 09_Loot_Framework.md (planned)
- 10_Relic_Personality.md (planned)

**Estimated Scope:** Foundation document. Affects every entity-facing system.

---

## Table of Contents

1. [Purpose](#1-purpose)
2. [Threat Philosophy](#2-threat-philosophy)
3. [Threat Hierarchy](#3-threat-hierarchy)
4. [Threat Identity](#4-threat-identity)
5. [Boss Classification](#5-boss-classification)
6. [Threat Recognition](#6-threat-recognition)
7. [Presence Framework](#7-presence-framework)
8. [Gameplay Integration](#8-gameplay-integration)
9. [Progression Philosophy](#9-progression-philosophy)
10. [Future Expansion](#10-future-expansion)
11. [Design Principles](#11-design-principles)
12. [Non-Negotiable Rules](#12-non-negotiable-rules)
13. [Acceptance Criteria](#13-acceptance-criteria)
14. [Final Statement](#14-final-statement)

---

## 1. Purpose

### 1.1 Why Threat Exists

In most games, an entity's importance is measured by two numbers: its health bar and its damage output. A skeleton has 20 HP and deals 2 damage. A dragon has 200 HP and deals 15 damage. The dragon is "more dangerous" because the numbers are bigger.

Duality rejects this.

A skeleton encountered in a narrow corridor at low health, in the dark, while the player's Balance Gauge is Overloaded, is a profoundly different experience from a skeleton encountered in an open field at full health during the day. The numbers are identical. The *Threat* is completely different.

Threat exists to describe what numbers cannot: the felt experience of encountering an entity. The weight of its presence. The way the world changes around it. The narrative significance of facing it. The player's emotional state before, during, and after the encounter.

### 1.2 The Shared Language

Every gameplay system in Duality that interacts with entities — combat, dialogue, music, particles, loot, AI, world events, the Relic's voice — needs to know how significant an entity is. Without a shared Threat framework, each system would invent its own classification. A boss might be "boss-tier" to the loot system, "high-priority" to the dialogue system, and "legendary" to the particle system — three different classifications for the same entity, maintained independently, inevitably drifting out of sync.

Threat is the **single shared language.** Every system that needs to know an entity's significance asks the same question: *"What is its Threat Tier?"* The answer determines everything else.

### 1.3 Document Authority

This document defines the canonical Threat Tiers and the rules governing how they are assigned, recognized, and consumed. Every future system that classifies entities must reference this document. No system may define its own parallel classification. If a design requires a new level of significance, the Threat Hierarchy must be formally extended — never bypassed.

---

## 2. Threat Philosophy

### 2.1 What Threat Is

Threat is the universal measure of an entity's presence in the world.

It encompasses:

| Dimension | Meaning |
|---|---|
| **Presence** | How strongly the entity's existence is felt before it is even seen. |
| **Influence** | How the entity changes its surroundings — environment, other creatures, the player's own perceptions. |
| **Importance** | The entity's narrative and mechanical significance. Is this a footnote, a challenge, or a milestone? |
| **Narrative Weight** | How the Relic responds. Does it remain silent? Offer a warning? Speak with reverence? |
| **Psychological Pressure** | The player's emotional state upon encountering the entity. Curiosity? Tension? Fear? Awe? |
| **Environmental Impact** | How the world physically changes: fog, sound, lighting, particle effects, weather. |
| **Combat Expectation** | The rough shape of the challenge — not specific numbers, but the *nature* of the fight. |

### 2.2 What Threat Is NOT

Threat is explicitly **not** equivalent to any of the following:

| Misconception | Why It Is Wrong |
|---|---|
| **HP** | A Godlike creature should feel overwhelming regardless of its actual health pool. A well-designed encounter against a Common creature at low resources can feel more threatening than a poorly-designed Legendary fight. |
| **Damage** | A creature that deals 100 damage per hit is not necessarily more threatening than one that deals 10 damage per hit but disables healing, corrupts the Balance Gauge, and attacks from darkness. |
| **Boss Status** | Not every boss is Legendary. A minor dungeon boss may be Epic. A hidden superboss may be Godlike. The boss flag is a mechanical category; Threat is an experiential one. |
| **Difficulty** | Difficulty is the player's subjective experience of challenge. Threat is the entity's objective measure of presence. A Godlike creature should feel Godlike whether the player defeats it easily or struggles for hours. |
| **Rarity** | Rarity (how often something spawns) is correlated with Threat but not equivalent. A Common-tier mob with a 0.1% spawn rate is rare but not threatening. A Legendary creature that always spawns in a specific location is common but profoundly threatening. |

### 2.3 The Central Principle

**Threat measures what an entity *is*, not what it *has.***

A creature with 1,000 HP is not automatically Godlike. A creature whose mere presence silences the wind, darkens the sky, and causes the Relic to whisper *"Prepare yourself"* — that creature is Godlike, whether it has 1,000 HP or 100.

---

## 3. Threat Hierarchy

### 3.1 The Seven Tiers

Duality recognizes exactly seven Threat Tiers. Every entity in the game — from the weakest creature to the most powerful boss — belongs to exactly one of them.

| Tier | Designation | Spawn Weight | Role |
|---|---|---|---|
| **T1** | Common | 58% | The baseline. The ordinary. The expected. |
| **T2** | Uncommon | 24% | A slight sharpening. The world reminding you it has teeth. |
| **T3** | Rare | 10% | A genuine deviation. The world showing you something unusual. |
| **T4** | Epic | 5% | A clear challenge. The world testing your readiness. |
| **T5** | Legendary | 2.5% | A memorable encounter. The world presenting a milestone. |
| **T6** | Godlike | 0.5% | A defining moment. The world revealing something ancient and terrible. |
| **T7** | Transcendent | — (never spawned) | The destination. The world's answer to the question the player has been asking since the beginning. Reserved for exactly one entity. |

The first six tiers are the *spawn* hierarchy — they describe what the world may put in the player's path. Transcendent is outside that hierarchy: it is never rolled, never assigned at spawn, and never drops naturally. It exists for exactly one summoned entity — The Arbiter (see [09_THE_ARBITER.md](09_THE_ARBITER.md)) — and its full identity is defined in Section 4.7.

### 3.2 Tier Identity Beyond Numbers

Each tier is not defined by its stat multipliers. It is defined by its *identity* — how it feels, how the player perceives it, and how the world reacts. The stat multipliers are implementation details, not design definitions. They are listed here only for reference; the identity descriptions that follow in Section 4 are the authoritative definitions.

| Tier | HP | Damage | Speed | Scale | Knockback Resist |
|---|---|---|---|---|---|
| Common | ×1.0 | ×1.0 | ×1.0 | ×1.0 | ×1.0 |
| Uncommon | ×1.2 | ×1.15 | ×1.05 | ×1.02 | ×1.0 |
| Rare | ×1.5 | ×1.35 | ×1.08 | ×1.05 | ×1.05 |
| Epic | ×2.5 | ×1.75 | ×1.10 | ×1.10 | ×1.1 |
| Legendary | ×5.0 | ×2.5 | ×1.15 | ×1.18 | ×1.15 |
| Godlike | ×15.0 | ×6.0 | ×1.35 | ×1.40 | ×1.50 |

*(For reference only. See Section 4 for authoritative tier definitions.)*

---

## 4. Threat Identity

### 4.1 T1 — Common

**The baseline. The ordinary. The expected.**

A Common entity is what the player expects to find. It is the default state of the world. Skeletons in a dungeon. Zombies in the dark. Creepers in the grass. These are the creatures that populate the world when nothing unusual is happening.

**Visual:** No modification. The entity appears exactly as vanilla Minecraft presents it. Gray name tag.

**Audio:** No modification. Standard entity sounds.

**Combat:** Standard behavior. No modifiers. The player fights the entity as they always have.

**Environment:** No environmental effects. The world does not react to Common entities.

**Narrative:** The Relic does not acknowledge Common entities. They are beneath its notice.

**Player Expectation:** Routine. The player dispatches these without conscious thought. They are the canvas against which higher tiers are painted.

### 4.2 T2 — Uncommon

**A slight sharpening. The world reminding you it has teeth.**

An Uncommon entity is subtly more dangerous than its Common counterpart. The player might not immediately notice the difference — a slightly faster movement, a slightly harder hit — but over the course of the fight, the extra edge becomes apparent.

**Visual:** Faint green-tinged particles. Green name tag.

**Audio:** No modification beyond standard sounds.

**Combat:** Marginally faster and stronger. The fight takes slightly longer and demands slightly more attention. A player who fights on autopilot will take more damage than expected.

**Environment:** No environmental effects.

**Narrative:** The Relic remains silent.

**Player Expectation:** The player notices the difference but is not alarmed. *"Hm, that one was a bit tougher."*

### 4.3 T3 — Rare

**A genuine deviation. The world showing you something unusual.**

A Rare entity is clearly different. The player notices immediately — the name tag color, the subtle particles, the slight size increase. This is not just a tougher version of the Common creature. It is a creature that has *become* something more.

**Visual:** Blue-tinged particles. Blue name tag. Slightly larger model.

**Audio:** Standard sounds at slightly increased volume.

**Combat:** Noticeably tougher. The player must pay attention. Button-mashing results in significant damage taken. The fight feels distinct from a Common encounter.

**Environment:** Minimal. Nearby passive animals may become alert.

**Narrative:** The Relic remains silent, but the player begins to sense that the world has layers.

**Player Expectation:** The player shifts from autopilot to active engagement. *"Alright, this one means it."*

### 4.4 T4 — Epic

**A clear challenge. The world testing your readiness.**

An Epic entity demands the player's full attention. It is larger, visibly more powerful, and surrounded by distinctive visual effects. The name tag is visible from a distance — the player has time to prepare. If the player is already wounded, corrupted, or Overloaded, this fight could go badly. If the player is in Perfect Balance, it is a satisfying test of their mastery.

**Visual:** Purple particles. Purple name tag (always visible). Noticeably larger model.

**Audio:** Entity sounds are louder and slightly lower in pitch. The creature sounds heavier.

**Combat:** The player must use their full toolkit. State switching, corruption management, and Balance awareness are all relevant. A player who relies on raw damage will struggle. A player who maintains Balance will find the fight challenging but fair.

**Environment:** Nearby passive animals flee. Ambient sounds become slightly muted, as if the world is holding its breath.

**Narrative:** The Relic may offer a brief observation. *"This one is different."*

**Player Expectation:** The player enters a combat mindset. *"I need to focus."*

### 4.5 T5 — Legendary

**A memorable encounter. The world presenting a milestone.**

A Legendary entity is not merely difficult. It is *significant.* The player should remember this fight days later. The world announces its presence — a global notification, a distinct sound, environmental changes. The Relic speaks. The player has time to prepare, and they should.

A Legendary encounter should feel like a mini-boss. Not because of inflated numbers, but because the entity's presence transforms the space around it. The fight should have phases — the creature adapting as its health drops, the environment shifting, the music intensifying.

**Visual:** Golden particles. Golden name tag (always visible, glowing). Significantly larger model with subtle visual distortion at the edges.

**Audio:** A unique sound plays when the entity spawns (within notification range). Entity sounds are deeper, layered with subtle reverb. The ambient soundscape shifts — wind may die down, music may transition.

**Combat:** This is a test of everything the player has learned. Balance, state switching, corruption management, Perfect Balance timing, and Equinox Slash usage are all essential. The fight should last long enough to feel like a journey but not so long that it becomes tedious. The creature may have unique behaviors — not complex AI, but distinctive patterns that the player must learn and adapt to.

**Environment:** Global notification to all players within range (48 blocks by default). Passive animals flee or cower. Ambient lighting dims slightly. Fog may thicken. The air feels heavier.

**Narrative:** The Relic speaks. *"Prepare yourself."* Or, for a particularly powerful Legendary: *"This one is dangerous."*

**Player Expectation:** The player stops whatever they were doing. They check their corruption level. They ensure they are in the right state. They take a breath. *"This is going to be a fight."*

### 4.6 T6 — Godlike

**A defining moment. The world revealing something ancient and terrible.**

A Godlike entity is an event. It is not something the player stumbles upon while mining. It is something the player will tell their friends about. The world does not merely announce its presence — the world *bends* around it.

The spawn of a Godlike entity should feel like the temperature dropping. The music should change. The Relic should speak with unusual gravity. The player should feel — genuinely, viscerally — that something has gone wrong with the world, and they are standing at the center of the wound.

**Visual:** Deep red/black particles. Crimson name tag (always visible, pulsing glow). Massively larger model. A faint, shimmering distortion effect surrounding the entity — as if reality itself is struggling to contain it. Dense soul-fire and dragon-breath particles in its immediate vicinity.

**Audio:** A unique, powerful sound plays on spawn (within notification range). The entity's sounds are deeply pitch-shifted, layered with sub-bass and reverb. The ambient soundscape is dominated by the entity's presence — a low, almost subsonic rumble; distant, distorted echoes of its movements. Music, if present, shifts to its most intense variation.

**Combat:** This is the ultimate test. The player must be at their absolute best. Perfect Balance is not optional — it is survival. The fight should feel like a boss encounter lasting several minutes, with distinct phases as the creature's health decreases. At 50% health, it may enter an enraged state. At 25%, it may gain new attack patterns. The creature is fast enough to punish mistakes, durable enough to require sustained mastery, and lethal enough that a single moment of carelessness can end the fight.

The player should not feel cheated when they lose. They should feel that they were *almost* good enough — and that with practice, they will be.

**Environment:** Global notification to all players within range (48 blocks). Passive animals flee at double speed. Ambient lighting drops significantly. Fog thickens. Nearby vegetation may darken or wither temporarily. The Relic's particle effects intensify. Other entities — even Legendary ones — keep their distance.

**Narrative:** The Relic speaks with its rarest and most powerful voice. *"This one is dangerous."* If the player has reached high Affinity: *"We must survive this."* After victory: *"You surpassed yourself."*

**Player Expectation:** The player feels genuine tension. They may retreat to prepare — clear corruption, switch to the optimal state, ensure their Eclipse Blade is ready. They may call for allies in multiplayer. They take the fight seriously because the world has told them, through every channel available, that this is not ordinary. *"...What IS that?"*

---

### 4.7 T7 — Transcendent

**The destination. The world's answer to the question the player has been asking since the beginning.**

*(Added by the 2026-09-12 revision of this document, per the extension contract in Section 10.2. Reserved for exactly one entity: The Arbiter. Full encounter design lives in [09_THE_ARBITER.md](09_THE_ARBITER.md); this section defines the tier's identity, not the boss's moveset.)*

A Transcendent entity is not something the world contains. It is something the world *summons* — and only once, and only because the player asked for it. There is no spawn weight, no rarity roll, no chance encounter: manifestation is a deliberate act at a deliberate place, and the absence of accident is the point. Godlike is the worst thing that can happen to you. Transcendent is the thing you walk toward on purpose.

The tier cannot be reached by scaling anything. No stat multiplier, however large, makes an entity Transcendent — per Section 3.2, identity is the definition and numbers are implementation. What makes an entity Transcendent is that all six identity requirements below are true of it *at once*, and that it is the only entity of which they are true.

**Visual:** The entity reads as *both* — Light and Darkness present at once, in equilibrium, without blending into gray. White name tag, always visible. Where a Godlike entity distorts reality, a Transcendent entity *balances* it: the arena's visual extremes (light-level shifts, fog, tinting) appear as deliberate, symmetrical pairs rather than one direction of corruption. The Anchor — the fight's fixed point — is visible from anywhere in the arena.

**Audio:** Not louder than Godlike — *clearer*. The soundscape resolves into two distinct voices (a light timbre and a dark one) that answer each other. The ambient bed drops away rather than thickening: near-silence, punctuated by the entity's actions, is the Transcendent sound. The final phase is where the loudest audio lives, not the first.

**Combat:** A final examination, not a stat check. Every attack is telegraphed and counterable by a verb the player already owns — movement, parry, state-switching — and every death must read as the player's mistake, never the game's (Rule #4, Rule #8). The fight has three phases that escalate in *pattern complexity*, not in raw numbers; health is a phase budget, not a damage sponge. The player who has mastered every system the mod teaches — Balance, states, active defense — will find each phase answerable. The player who has not will be shown, precisely, which mastery is missing.

**Environment:** The manifestation is a world event: every player in the world is told what is about to happen, wherever they stand. Inside the arena the environment does not merely darken (Godlike's register) — it *evolves* with the fight, phase by phase, ending near-destroyed with only the Anchor's ground surviving. After victory the site persists as a remembrance place rather than resetting; the world keeps the scar.

**Narrative:** The one documented exception to Relic-as-sole-narrator: the entity itself speaks, once, at the end. Until then the Relic speaks with a voice the player has never heard from it — grief, or awe, or both. The encounter is not an obstacle in a story; it is the story's terminus, and the aftermath is written into the world's memory permanently.

**Player Expectation:** The player chose this. Manifestation requires their deliberate act, and the price of that deliberateness is that no Transcendent death is ever random. The correct emotional register is not fear (Godlike's register) but *readiness* — the tension of an examination the player has spent the whole game preparing for. Afterward, the world is permanently different: one-of-a-kind remains, a remembrance site, and the knowledge that there is nothing higher to walk toward.

---

## 5. Boss Classification

### 5.1 Bosses Are Entities, Not a Separate Category

Duality does not maintain a separate "boss" classification system. Bosses are entities. Entities have Threat Tiers. The question is never *"Is this a boss?"* — it is always *"What is its Threat Tier?"*

### 5.2 Predefined Vanilla Boss Classifications

Vanilla Minecraft bosses receive the following fixed Threat classifications:

| Boss | Threat Tier | Rationale |
|---|---|---|
| **Warden** | Legendary | The Warden is an environmental force. It is not meant to be fought — it is meant to be survived. Its presence transforms the Deep Dark into a horror sequence. Legendary reflects its narrative weight and environmental impact. |
| **Wither** | Legendary | The Wither is a boss the player chooses to summon. It is a test of preparation. Its fight involves phases, environmental destruction, and significant resource investment. Legendary reflects its status as a deliberate challenge. |
| **Ender Dragon** | Legendary | The Ender Dragon is the final boss of vanilla Minecraft. It is the culmination of the player's journey. Its arena is a dedicated dimension. Its defeat triggers the game's ending sequence. Legendary reflects its narrative primacy. |

### 5.3 Future Boss Classification

When designing a new boss for Duality, the designer must answer one question: **"What Threat Tier does this boss belong to?"**

The answer determines everything else — its visual identity, its environmental impact, the Relic's dialogue, the music, the loot, and its integration with every other system.

A new boss may be:
- **Epic** — A minor dungeon boss. Challenging but not world-shaking. The Relic may offer a brief observation.
- **Legendary** — A major boss. Memorable and demanding. The Relic speaks before and after the encounter.
- **Godlike** — A superboss. A defining moment in the player's journey. The Relic speaks with gravity. The world transforms during the fight.

A boss must never be Common, Uncommon, or Rare. Those tiers are for procedurally-generated entities. A boss is always designed, never generated.

### 5.4 The No-Shortcut Rule

A designer may not assign a boss the Godlike tier simply because it has high HP and damage. The Godlike tier carries specific identity requirements (Section 4.6). If a boss does not satisfy those requirements — if its presence does not transform the environment, if the Relic does not speak with unusual gravity, if the fight does not feel like a defining moment — it is not Godlike. It is Legendary or Epic. And that is fine. Every tier has dignity.

---

## 6. Threat Recognition

### 6.1 The Readability Mandate

The player must recognize an entity's Threat Tier **before engaging it.** Threat is not discovered through combat. It is communicated before the first blow is struck.

### 6.2 Recognition Channels

Threat is communicated through multiple simultaneous channels. No single channel is sufficient alone. Together, they create an unmistakable impression.

| Channel | Common | Uncommon | Rare | Epic | Legendary | Godlike |
|---|---|---|---|---|---|---|
| **Name Tag** | Gray | Green | Blue | Purple (forced visible) | Gold (glowing) | Crimson (pulsing) |
| **Particles** | None | Green wisps | Blue motes | Purple enchant | Golden swirls | Red/black soul-fire |
| **Scale** | ×1.0 | ×1.02 | ×1.05 | ×1.10 | ×1.18 | ×1.40 |
| **Animation** | Standard | Standard | Slightly heavier | Heavier, deliberate | Weighted, slow | Massive, crushing |
| **Sound** | Standard | Standard | Slightly louder | Louder, deeper | Deep, reverberant | Sub-bass, distorted |
| **Ambient Audio** | None | None | None | Subtle muting | Wind dies, music shifts | Soundscape dominated |
| **Lighting** | No change | No change | No change | No change | Slight dimming | Significant darkness |
| **Fog** | No change | No change | No change | No change | Slight thickening | Dense, oppressive |
| **Animal Behavior** | Normal | Normal | Alert | Flee | Flee, cower | Panic, flee far |
| **Relic Dialogue** | Silent | Silent | Silent | Brief observation | Warning, preparation | Awe, gravity |
| **HUD Indicator** | None | None | None | None | Boss-style bar possible | Boss-style bar |
| **Global Notification** | None | None | None | None | Chat message + sound | Chat message + powerful sound |

### 6.3 The Anti-Text Principle

Threat recognition must never rely on text alone. A player with subtitles disabled, chat hidden, or HUD minimized must still recognize a Godlike entity through its particles, scale, sound, and environmental effects. Text (notifications, name tags, Relic dialogue) supplements the other channels — it does not replace them.

---

## 7. Presence Framework

### 7.1 Presence Begins Before Combat

The most powerful Threat is the Threat that is felt before the entity is seen. Presence is the entity's influence on the world *around* it — not its direct actions against the player.

### 7.2 Presence by Tier

| Tier | Presence Effects |
|---|---|
| **Common** | No presence. The world is unchanged. |
| **Uncommon** | No presence. The entity is slightly different; the world is not. |
| **Rare** | Minimal. Nearby passive mobs may lift their heads or become alert. |
| **Epic** | Passive mobs flee. Ambient sounds become subtly quieter — birds stop singing, wind softens. The player has a moment of *"something is different."* |
| **Legendary** | A notification sounds. The Relic speaks. Passive mobs flee and cower. Wind dies. Ambient music fades or transitions. Fog thickens slightly. The player's footsteps may sound louder in the relative silence. The world is *holding its breath.* |
| **Godlike** | All Legendary effects, amplified. Lighting dims significantly — shadows deepen, torchlight feels inadequate. Fog becomes dense. Vegetation near the entity may temporarily darken or wither (cosmetic only). The Relic's own particles intensify. Other hostile mobs — even Legendary ones — maintain distance. The ambient soundscape is dominated by a low, almost subsonic rumble. The air feels physically heavier. The player may experience a subtle screen-edge vignette. The world is not holding its breath — the world is *screaming silently.* |
| **Transcendent** | All Godlike effects, but the register changes from dread to gravity. The manifestation announces to every player in the world, wherever they stand. Inside the arena, environmental extremes appear as symmetrical Light/Dark pairs rather than one direction of decay, and the arena itself evolves with the fight's phases. The ambient bed thins toward near-silence rather than thickening. The world is not screaming — the world is *quiet, and listening.* |

### 7.3 Presence is Spatial

Presence effects radiate from the entity and diminish with distance. A Legendary creature 100 blocks away should be felt but not overwhelming. The same creature 10 blocks away should dominate the player's sensory experience. The exact radii are implementation details, but the design principle is: **Presence scales with proximity.** The closer the player gets, the more the world bends.

---

## 8. Gameplay Integration

### 8.1 Threat as Shared Information

Threat is consumed by every other Duality system. No system owns Threat. No system redefines Threat. Every system reads Threat and responds accordingly.

### 8.2 Integration Map

| System | How It Uses Threat |
|---|---|
| **Balance Gauge** | Balance modifiers may scale with Threat. Facing a Godlike entity while Overloaded could impose additional penalties. Maintaining Perfect Balance against a Legendary could grant enhanced buffs. |
| **Relic Personality** | The Relic's dialogue frequency and content scale with Threat. It is silent against Common. It offers brief observations for Epic. It warns before Legendary. It speaks with gravity before Godlike. |
| **Voice Framework** | Voice priority, category, and sound selection are influenced by Threat. A Legendary encounter triggers CRITICAL-priority combat voice. A Godlike encounter may use the rarest voice events. |
| **Dialogue Engine** | Threat determines which dialogue triggers fire. Boss encounter triggers fire only for Epic+. Kill dialogue scales: killing a Godlike entity triggers the most significant victory lines. |
| **Encounter Framework** | Threat determines the encounter's lifecycle: preparation window, escalation triggers, phase transitions. Higher Threat means longer and more complex encounters. |
| **Living Codex** | Entities the player has encountered populate the Codex. Threat determines the Codex entry's prominence and the amount of lore unlocked. |
| **Loot Framework** | Threat determines loot quality, quantity, and rarity. Higher Threat entities drop rarer items. Godlike entities may drop unique items unavailable elsewhere. |
| **Adaptive Boss AI** | Boss behavior complexity scales with Threat. An Epic boss has simple patterns. A Legendary boss has phases. A Godlike boss has dynamic phase transitions based on the player's Balance state. |
| **World Events** | The spawn of a Legendary or Godlike entity is itself a World Event. Other World Events may be triggered by defeating high-Threat entities. |
| **Music** | Music intensity, instrumentation, and layering are determined by Threat. A Common fight may have no music change. A Godlike fight triggers the most intense musical arrangement. |
| **VFX / Screen Effects** | Overload bloom, screen shake, vignette, and particle density all scale with the Threat of the entity being fought or approached. |

### 8.3 One Question, Infinite Answers

Every system that needs to know an entity's significance asks the same question: **"What is its Threat Tier?"** The answer is a single enum value. From that single value, every system derives its own behavior. No system needs to know *why* the entity has that Threat Tier. It only needs to know that it does.

---

## 9. Progression Philosophy

### 9.1 The Right Kind of Fear

Threat should create anticipation, not anxiety. The player should feel drawn toward higher-Threat encounters — curious, prepared, respectful — not afraid to engage at all.

Threat should encourage:

| Behavior | How Threat Enables It |
|---|---|
| **Preparation** | The player sees a Legendary name tag in the distance. They pause. They check their corruption. They switch to the optimal state. They ensure their Eclipse Blade is ready. Threat gives them time to prepare. |
| **Observation** | Before engaging a Godlike entity, the player watches it. How does it move? What attacks does it use against other mobs? What is its rhythm? Threat rewards patience. |
| **Adaptation** | The player engages a Legendary creature and realizes their current state is wrong. They switch mid-combat, accepting the Balance penalty, because adaptation is better than stubbornness. Threat teaches flexibility. |
| **Retreat** | The player is wounded, Overloaded, and the Relic has just warned them about a Legendary presence. They retreat. They recover. They return stronger. Threat respects the decision to withdraw. |
| **Learning** | After dying to a Godlike entity, the player does not feel frustrated. They feel informed. They know the attack patterns now. They know what went wrong. They try again. Threat is a teacher, not a punisher. |

### 9.2 Victory Through Understanding

Victory against a high-Threat entity should come from understanding — not from having ground enough levels or farmed enough gear. A player who has learned the entity's patterns, mastered their Balance, and timed their Equinox Slash perfectly should win, regardless of their equipment. A player with the best possible gear who button-mashes should lose.

Threat is the promise of a meaningful challenge. Not an unfair one. A meaningful one.

---

## 10. Future Expansion

### 10.1 The Expansion Contract

The Threat Framework is designed to accommodate all future entities without modification.

To add a new entity to Duality, a designer need only:

1. **Assign a Threat Tier.** Choose from the seven existing tiers based on the entity's intended identity (Section 4). Transcendent is not a choice here — it is reserved for The Arbiter and cannot be assigned to a new entity without a further formal revision of this document.
2. **Define its Threat Identity.** Describe how the entity manifests the visual, audio, environmental, and narrative qualities of its assigned tier.
3. **Integrate with the Presence Framework.** Specify what environmental effects the entity projects at what ranges.

Everything else — balance scaling, dialogue triggers, voice events, loot tables, music transitions, particle effects, environmental reactions, Codex entries, and Relic responses — integrates **automatically** through the existing framework. No new code. No special-case logic. No duplicated systems.

### 10.2 Extending the Hierarchy

If a future expansion requires a new Threat Tier (e.g., "Transcendent" above Godlike), the hierarchy must be formally extended in a revision to this document. The new tier must satisfy all the identity requirements defined in Section 4 — visual, audio, combat, environmental, narrative, and player expectation. A new tier cannot be added simply by defining new stat multipliers.

**This extension has occurred.** The 2026-09-12 revision added the seventh tier, **Transcendent** (Section 4.7), satisfying this contract: all six identity requirements are defined there, and the tier is bound by its own rule — reserved for exactly one summoned entity (The Arbiter, [09_THE_ARBITER.md](09_THE_ARBITER.md)), never spawned, never rolled. The extension was executed in code the same day: `ThreatTier.TRANSCENDENT` was appended above GODLIKE with no backing `MobRarity`, with the six spawn tiers' names, order and rarity mappings pinned by test. Any *further* tier above Transcendent requires a new revision of this document and should be assumed to be a design error.

### 10.3 The Anti-Exception Rule

There must never be an entity that bypasses the Threat Framework. No special flag for "this one boss works differently." No hardcoded exception for a specific vanilla creature. Every entity in Duality, present and future, belongs to exactly one Threat Tier, and derives all of its systemic behavior from that tier.

---

## 11. Design Principles

### 11.1 The Principles

These principles guide all Threat-related design decisions:

1. **Threat must be readable.** The player must recognize an entity's Threat Tier before engaging it, through multiple simultaneous channels.

2. **Threat must create anticipation.** The moments before engaging a high-Threat entity — the silence, the particles, the Relic's whisper — are as important as the combat itself.

3. **Atmosphere must precede statistics.** The player should feel the entity's presence before they see its name tag. Environmental effects activate at greater range than combat engagement.

4. **Psychological pressure is more valuable than inflated health.** A creature with 100 HP that transforms the arena, disables healing, and forces constant state switching is infinitely more memorable than a creature with 1,000 HP that does nothing but hit hard.

5. **Every tier must feel unique.** The experience of encountering a Rare entity must be qualitatively different from encountering an Epic one — not just the same experience with larger numbers.

6. **Threat supports exploration, not only combat.** The presence of a nearby Legendary entity changes how the player navigates the world. They may choose to investigate. They may choose to flee. Either choice is valid gameplay.

7. **Threat is earned, not assigned.** A designer assigns a Threat Tier because the entity's design justifies it — its identity, its presence, its narrative role — not because they want it to drop better loot.

8. **Threat respects the player.** High-Threat encounters are difficult because they demand mastery, not because they are statistically unfair. The player always has the tools to win.

---

## 12. Non-Negotiable Rules

These rules may never be violated by any future design, implementation, or system.

1. **Threat is never based solely on HP.** A creature's Threat Tier must be justified by its identity, not its health pool.

2. **Threat is never based solely on damage.** A creature that deals enormous damage but has no presence, no environmental impact, and no narrative weight is not Legendary.

3. **Legendary entities must always feel memorable.** If a player can defeat a Legendary creature and forget about it five minutes later, the design has failed.

4. **Godlike entities must always influence the world.** A Godlike entity that does not transform its environment, silence the wind, darken the sky, or cause the Relic to speak with gravity is not Godlike.

5. **Every Threat Tier must have a distinct identity.** Two tiers may not blur together. The player must be able to distinguish them through any single recognition channel.

6. **No gameplay system may redefine Threat independently.** Threat is defined in this document. Systems consume Threat. They do not create their own parallel classifications.

7. **No entity may bypass the Threat Framework.** Every entity belongs to exactly one tier. There are no exceptions.

8. **Threat must be communicated before combat.** If the player cannot recognize an entity's Threat Tier until they are already fighting it, the communication channels have failed.

9. **Threat must never punish curiosity.** Investigating a high-Threat entity should be rewarded with an experience — win or lose — not with unavoidable death.

---

## 13. Acceptance Criteria

### 13.1 Framework Success

The Threat Framework is successful when:

- [ ] A designer can classify any future entity by selecting one of seven Threat Tiers and describing how it manifests that tier's identity.
- [ ] Adaptive Boss AI reads an entity's Threat Tier and automatically scales its behavior complexity, phase transitions, and response to the player's Balance state.
- [ ] World Events react to the presence of high-Threat entities automatically — fog thickens, music shifts, passive mobs flee — without per-entity scripting.
- [ ] Dialogue scales with Threat. The Relic is silent for Common, observant for Epic, warning for Legendary, and awed for Godlike.
- [ ] Voice scales with Threat. Priority, category, and sound selection for voice lines are automatically derived from the entity's Threat Tier.
- [ ] Loot references Threat. Rarity, quantity, and unique-item availability are determined by Threat Tier.
- [ ] The player can recognize an entity's Threat Tier before engaging it, using visual, audio, and environmental cues alone.
- [ ] Future systems require no redesign of the Threat Framework to integrate. They consume Threat through a single, stable API.
- [ ] A new designer, reading only this document, can correctly classify a newly designed boss without consulting implementation code.

### 13.2 The Recognition Test

A playtester who has never read this document should be placed in a world with one entity of each Threat Tier visible in the distance. Without being told anything, the playtester should:

1. Correctly rank the entities from least to most threatening.
2. Feel curious about the Godlike entity, not terrified.
3. Understand that the Legendary entity requires preparation.
4. Feel comfortable engaging the Common and Uncommon entities immediately.

If the playtester cannot do this, the Threat communication channels need improvement.

---

## 14. Final Statement

Threat is the language Duality speaks when it wants to tell the player that something matters.

It is not a number. It is not a label. It is the full sensory experience of encountering something significant — the dimming light, the thickening fog, the fleeing animals, the Relic's whispered warning, the bass rumble that the player feels in their chest before they see the creature that produced it.

Every system in Duality that interacts with entities speaks this language. The Balance Gauge asks: *"How threatening is this creature?"* The Relic asks: *"Should I speak?"* The music asks: *"How intense should I be?"* The loot system asks: *"What does this creature deserve to drop?"* The world asks: *"How should I change?"*

And the answer is always the same: a single Threat Tier, from Common to Godlike, that carries within it the entire identity of the entity — visual, audio, environmental, narrative, and emotional.

When every system speaks the same language, the player experiences a coherent, immersive world. The skeleton in the dark is not just a skeleton. It is an Uncommon skeleton, faintly glowing green, moving slightly faster than it should, a small but real warning that the night has teeth.

When the ground begins to rumble, the fog thickens to the consistency of water, the Relic whispers *"This one is dangerous,"* and the player's screen edges darken — the player knows, before they see anything, that a Godlike entity is near. Not because a text notification told them. But because the world told them.

**That is Threat.**

---

*This document defines the shared language of entity significance in Duality. Every future entity, every future system, every future Relic must speak this language fluently. When in doubt, return to this document. The Threat Tier is not just a classification. It is a promise to the player about the experience they are about to have. Honor that promise.*
