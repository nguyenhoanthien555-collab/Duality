# Duality — Game Design Bible
## 05 — Encounter Framework

**Status:** Approved
**Authority:** Second-level design document. Subordinate to [00_GAME_VISION.md](00_GAME_VISION.md) and [01_CORE_FRAMEWORK.md](01_CORE_FRAMEWORK.md). Takes precedence over all implementation.
**Purpose:** Define the complete philosophy, lifecycle, and design language of encounters — the structured combat experiences that test the player's mastery.
**Dependencies:** 00_GAME_VISION.md, 01_CORE_FRAMEWORK.md, 02_BALANCE_GAUGE.md, 03_RELIC_PERSONALITY.md, 04_THREAT_FRAMEWORK.md
**Used By:** Adaptive Boss AI, Living Codex, World Events, Loot Framework, Sound Design, VFX, UI/UX, Threat Framework
**Scope:** Core combat structure. Affects every significant combat experience.
**Last Updated:** 2026-07-31

---

## Table of Contents

1. [Purpose](#1-purpose)
2. [Encounter Philosophy](#2-encounter-philosophy)
3. [The Encounter Lifecycle](#3-the-encounter-lifecycle)
4. [Phase 1: Presence](#4-phase-1-presence)
5. [Phase 2: Preparation](#5-phase-2-preparation)
6. [Phase 3: Engagement](#6-phase-3-engagement)
7. [Phase 4: Escalation](#7-phase-4-escalation)
8. [Phase 5: Climax](#8-phase-5-climax)
9. [Phase 6: Resolution](#9-phase-6-resolution)
10. [Phase 7: Aftermath](#10-phase-7-aftermath)
11. [Adaptive Encounters](#11-adaptive-encounters)
12. [Player Communication](#12-player-communication)
13. [Victory and Failure](#13-victory-and-failure)
14. [Encounter Types](#14-encounter-types)
15. [Interaction with Other Systems](#15-interaction-with-other-systems)
16. [Future Expansion](#16-future-expansion)
17. [Design Principles](#17-design-principles)
18. [Non-Negotiable Rules](#18-non-negotiable-rules)
19. [Final Statement](#19-final-statement)

---

## 1. Purpose

### 1.1 Why an Encounter Framework Exists

Most games treat combat as a series of isolated fights. A skeleton appears. The player kills it. Another skeleton appears. The player kills it. There is no structure, no arc, no sense that this fight is different from the last one.

Duality rejects this.

Every significant combat experience in Duality is an **Encounter** — a structured journey with a beginning, middle, and end. Encounters are not just fights. They are narratives. They have pacing. They escalate. They climax. They resolve. The player is not just killing an enemy. They are moving through a designed experience that tests different aspects of their mastery at each phase.

### 1.2 What This Document Defines

This document defines the **Encounter Lifecycle** — the seven-phase structure that governs every significant combat experience in Duality, from the moment the player first senses a Threat to the moment they walk away from its aftermath. It defines how encounters communicate with the player, how they adapt to player performance, and how they integrate with every other system in the game.

---

## 2. Encounter Philosophy

### 2.1 Encounters Are Narratives

Every encounter tells a story. The story has:

- **A beginning** — The first hint that something dangerous is nearby. The thickening air. The fleeing animals. The Relic's whispered warning.
- **Rising tension** — The player prepares. The entity reveals itself. Combat begins. The stakes escalate.
- **A climax** — The most intense moment. The entity enters its final phase. The player may trigger Balance Break. Equinox Slash may be unleashed.
- **A resolution** — The entity falls. The world exhales. The Relic speaks. The player stands amid the aftermath.

This structure is not a rigid script. It is a shape — a rhythm that all encounters follow, adapting to the specific entity, Threat Tier, and player behavior.

### 2.2 Encounters Are Tests

Every encounter tests the player's mastery. But different encounters test different aspects of mastery:

- **A Rare entity** tests basic combat competence.
- **An Epic entity** tests the player's ability to maintain Balance under moderate pressure.
- **A Legendary entity** tests full toolkit usage — state switching, corruption management, Perfect Balance timing, and Equinox Slash deployment.
- **A Godlike entity** tests everything, under maximum pressure, for an extended duration, with the entity actively responding to the player's choices.

### 2.3 Encounters Are Personal

Every player experiences an encounter differently. Their Balance state, corruption level, Affinity with the Relic, and accumulated combat experience shape the encounter's texture. The encounter framework does not prescribe a single experience. It creates a space within which each player has their own experience.

---

## 3. The Encounter Lifecycle

### 3.1 The Seven Phases

Every encounter in Duality follows seven phases:

```
PRESENCE → PREPARATION → ENGAGEMENT → ESCALATION → CLIMAX → RESOLUTION → AFTERMATH
```

Not every encounter uses every phase with equal weight. A Common creature has no Presence phase. A Godlike entity's Presence phase may last minutes. The framework is flexible, but the sequence is consistent.

### 3.2 Phase Duration by Threat Tier

| Tier | Presence | Preparation | Engagement | Escalation | Climax | Resolution | Aftermath |
|---|---|---|---|---|---|---|---|
| **Common** | None | None | Brief | None | None | Instant | None |
| **Uncommon** | None | None | Brief | None | None | Instant | None |
| **Rare** | Minimal | None | Short | None | None | Short | None |
| **Epic** | Short | Brief | Medium | None/Short | Optional | Short | Brief |
| **Legendary** | Medium | Medium | Long | Yes | Yes | Medium | Medium |
| **Godlike** | Long | Long | Extended | Complex | Epic | Long | Extended |

### 3.3 The Phase Principle

Each phase must feel distinct. The player should know, without being told, which phase they are in. The transition between phases must be communicated through multiple channels: visual, audio, environmental, and behavioral. If a phase change occurs and the player does not notice, the communication has failed.

---

## 4. Phase 1: Presence

### 4.1 Before the Entity Is Seen

Presence begins when the player first senses that something significant is nearby — before they see the entity, before combat begins, sometimes before they even know what they are sensing.

### 4.2 Presence by Design

The Presence phase serves three purposes:

1. **Build anticipation.** The player's heart rate should increase slightly. They should feel the weight of the approaching encounter.
2. **Provide information.** The player should learn the entity's Threat Tier through environmental cues before they see it.
3. **Allow choice.** The player may choose to engage, prepare further, or retreat. Presence gives them time to decide.

### 4.3 Presence Channels

| Channel | Epic | Legendary | Godlike |
|---|---|---|---|
| **Ambient sound** | Nearby sounds subtly mute | Wind dies; distant sounds fade | Complete ambient silence except for the entity's presence |
| **Music** | No change | Current music fades; tension layer begins | Music transitions to encounter theme |
| **Animal behavior** | Nearby passive mobs flee | All passive mobs in range flee | All mobs — passive and hostile — flee or cower |
| **Lighting** | No change | Slight dimming | Significant darkening; shadows deepen |
| **Fog** | No change | Slight thickening | Dense, visibility-reducing fog |
| **Relic dialogue** | Brief observation | Warning | Awed or urgent warning |
| **Particles** | Subtle entity-colored motes | Entity-colored particles appear at range | Dense particles; screen-edge effects |
| **HUD** | No change | Subtle vignette at screen edges | Stronger vignette; gauge may pulse |

### 4.4 Spatial Presence

Presence is spatial. Its intensity scales with proximity. A Legendary entity 100 blocks away produces subtle effects — a faint change in the wind, a distant rumble. The same entity 10 blocks away dominates the sensory experience. The player should feel the difference physically.

---

## 5. Phase 2: Preparation

### 5.1 The Moment Before

The Preparation phase is the window between recognizing the Threat and engaging it. For Epic and above entities, this window is intentionally created — the player has time to prepare.

### 5.2 What the Player Does During Preparation

| Action | Why It Matters |
|---|---|
| **Check corruption** | High corruption reduces healing. The player may switch to Holy to cleanse before the fight. |
| **Check Balance state** | The player may want to start the fight near center or with a specific lean. |
| **Choose opening state** | Holy for sustainability? Unholy for aggression? The player decides based on the entity and their confidence. |
| **Position** | The player may move to favorable terrain — open space for mobility, cover for ranged attacks. |
| **Wait for cooldowns** | If Equinox Slash or other abilities are on cooldown, the player may wait. |

### 5.3 The Relic During Preparation

The Relic may speak during Preparation. For Legendary entities: *"Prepare yourself."* For Godlike entities: *"This one is dangerous."* These are not instructions. They are acknowledgements — the Relic confirming what the player already feels.

### 5.4 The Decision

At the end of Preparation, the player makes a choice: engage or retreat. Both are valid. The encounter framework does not judge the player for retreating. A Legendary entity will still be there when the player returns. A Godlike entity may be a once-in-a-lifetime opportunity. The weight of the decision is part of the encounter's meaning.

---

## 6. Phase 3: Engagement

### 6.1 Combat Begins

Engagement is the initial phase of active combat. The entity has been engaged. The player is actively fighting. The stakes are real.

### 6.2 The Purpose of Engagement

Engagement serves to:

1. **Establish the entity's baseline behavior.** The player learns the entity's attack patterns, tells, and rhythm.
2. **Allow the player to find their rhythm.** The player establishes their Balance flow, testing which states and timings work best.
3. **Build the entity's Threat credibility.** The entity must demonstrate why it deserves its Threat Tier within the first 30 seconds of combat.

### 6.3 Entity Behavior During Engagement

The entity should not deploy its most dangerous attacks during Engagement. It should establish its identity — fast or slow, aggressive or defensive, direct or tricky — but hold back its most powerful tools. The player is being introduced. The entity is feeling them out. Both are learning.

### 6.4 The Transition Signal

The transition from Engagement to Escalation must be clearly communicated. This is typically triggered by the entity reaching a health threshold (e.g., 75%) or by a time threshold (e.g., 45 seconds of combat). The entity's behavior shifts. New attacks appear. The music intensifies. The Relic may offer a brief observation.

---

## 7. Phase 4: Escalation

### 7.1 The Stakes Rise

Escalation is where the encounter becomes serious. The entity has assessed the player and is now deploying its full toolkit. The player can no longer coast. They must actively manage their Balance, corruption, and positioning.

### 7.2 Escalation Triggers

| Trigger | Effect |
|---|---|
| **Health threshold (75%)** | The entity gains new attack patterns or increases aggression. |
| **Health threshold (50%)** | The entity may enter an enraged state — faster, more aggressive, but potentially more predictable. |
| **Time threshold** | If the player is stalling, the entity escalates regardless of health. |
| **Player Overload** | If the player enters Overload during the fight, the entity may escalate in response — sensing weakness. |
| **Player Perfect Balance** | If the player maintains Perfect Balance for an extended period, the entity may escalate to challenge it — sensing strength. |

### 7.3 Escalation Communication

Every escalation must be communicated. The entity does not silently gain new abilities. It roars. Its particles intensify. The music shifts. The Relic may speak. The player should never be surprised by an escalation — they should feel it coming and brace for it.

### 7.4 Escalation Is Not Punishment

Escalation is not the game punishing the player for doing well. It is the encounter adapting to provide an appropriate challenge. A player who is crushing the encounter should face a more intense experience — not as punishment, but because they have demonstrated they can handle it.

---

## 8. Phase 5: Climax

### 8.1 The Peak

The Climax is the most intense phase of the encounter. The entity is at its most dangerous. The player must be at their best. This is the moment the entire encounter has been building toward.

### 8.2 When Climax Triggers

The Climax typically triggers when the entity reaches 25% health, or when a specific climactic condition is met (the player triggers Balance Break, the entity completes a charge-up sequence, the environment reaches maximum corruption).

### 8.3 The Climax Experience

During Climax:

- **The entity is at maximum aggression.** All attack patterns are active. Attack speed and damage are at their peak.
- **The environment is fully transformed.** Fog is thickest. Lighting is dimmest. Particles are densest. The world feels hostile.
- **The music is at its most intense.** Full instrumentation. Driving rhythm. The soundtrack communicates: *"This is it."*
- **The Relic may speak.** For the most significant encounters, the Relic offers its rarest words. *"Now."* *"The two become one."*
- **The player should feel challenged at their limit — but never beyond it.** The Climax is difficult. It is not unfair.

### 8.4 The Balance Break Window

The Climax is when Balance Break is most likely to trigger naturally. The player has been maintaining Balance throughout the fight. The Break timer has been accumulating. The Climax provides the pressure that makes maintaining Perfect Balance difficult — and the satisfaction of achieving Break under that pressure immense.

---

## 9. Phase 6: Resolution

### 9.1 The Fall

Resolution begins the moment the entity is defeated. The world exhales. The tension that has been building across five phases releases.

### 9.2 The Resolution Experience

| Element | Behavior |
|---|---|
| **Entity death** | The entity's death animation should match its Threat Tier. A Godlike entity's death should be spectacular — a collapse, a burst of particles, a final echoing sound. |
| **Music** | Immediately transitions from combat intensity to a resolution layer — quieter, reflective, possibly triumphant. |
| **Environment** | Begins to normalize. Fog lifts. Light returns. Animals slowly return. The world heals. |
| **Relic dialogue** | Speaks based on the encounter's difficulty and the entity's Threat Tier. *"Well done."* *"You surpassed yourself."* |
| **Player state** | The player is likely wounded, corrupted, and at an extreme of the Balance Gauge. This is intentional. The aftermath is for recovery. |

### 9.3 Resolution Duration

Resolution should not be rushed. A Legendary entity deserves a longer resolution than a Rare one. The player should have time to breathe, to take in what happened, to hear the Relic's words, and to begin the recovery process before moving on.

---

## 10. Phase 7: Aftermath

### 10.1 What Remains

Aftermath is what happens after the fight — the minutes, hours, and even permanent changes that result from the encounter.

### 10.2 Aftermath Dimensions

| Dimension | Effect |
|---|---|
| **Loot** | The entity drops rewards scaled to its Threat Tier and the encounter's difficulty. |
| **Codex** | A new entry may be unlocked — the entity's lore, statistics, and the player's record against it. |
| **Affinity** | The Relic's Affinity toward the player increases, weighted by the entity's Threat Tier. |
| **Memory** | The encounter is recorded in the Relic's memory and the player's history. |
| **World** | For significant encounters (Legendary, Godlike), the environment may retain permanent or semi-permanent changes. A scorch mark. A crater. A lingering aura. The world remembers. |
| **Player** | The player carries forward the experience — the knowledge of the entity's patterns, the confidence of having defeated it, and the tangible rewards of victory. |

### 10.3 Aftermath for Failure

If the player died during the encounter, the Aftermath is different:

- The entity remains. The player must decide whether to attempt the encounter again.
- The Relic speaks on respawn. *"Stand."* *"Again."*
- The player's memory of the entity's patterns is their greatest asset for the next attempt.
- The encounter is not considered "failed" in any permanent sense. It is unfinished. The player may return.

---

## 11. Adaptive Encounters

### 11.1 Encounters That Respond

Encounters in Duality are not static. They adapt to the player's performance, state, and choices. This adaptation is not random. It follows clear rules designed to create appropriate challenge.

### 11.2 Adaptation Triggers

| Trigger | Adaptation |
|---|---|
| **Player in Perfect Balance** | Entity may increase aggression slightly — the player has demonstrated competence and can handle more pressure. |
| **Player in Overload** | Entity may become more defensive — the player is already punishing themselves; the entity does not need to pile on. Or it may become more aggressive — sensing vulnerability. The choice depends on the entity's personality. |
| **Player at low health** | Entity may slow slightly — giving the player breathing room. This is not mercy. It is pacing. A dead player learns nothing. |
| **Player at high health** | Entity may escalate faster — the player is not being challenged enough. |
| **Player spamming one state** | Entity may develop resistance to that state's damage type, encouraging the player to switch. |
| **Player using Equinox Slash** | Entity may enter a brief recovery phase afterward — staggered by the devastating attack. |

### 11.3 Adaptation Philosophy

Adaptation serves the player's experience, not the entity's. The goal is not to make the entity "win." The goal is to keep the player in the optimal challenge zone — difficult enough to demand full engagement, fair enough to feel surmountable. Adaptation nudges the encounter toward this zone. It does not force it.

---

## 12. Player Communication

### 12.1 The Player Must Know

At every moment during an encounter, the player should be able to answer:

- *"What phase am I in?"*
- *"How is the entity behaving right now?"*
- *"Am I doing well or poorly?"*
- *"What should I be paying attention to?"*

### 12.2 Communication Channels

| Channel | What It Communicates |
|---|---|
| **Entity animation** | Attack tells, phase transitions, health state (limping, enraged, exhausted) |
| **Entity particles** | Threat Tier, enrage state, elemental affinity |
| **Music** | Phase changes, intensity level, victory/failure |
| **Ambient audio** | Presence, environmental state |
| **Relic dialogue** | Significant moments, warnings, acknowledgements |
| **Balance Gauge** | Player's own state — the gauge communicates what the player needs to manage |
| **HUD** | Boss health bar (for Legendary+), phase name (optional, subtle) |
| **Screen effects** | Overload, low health, Balance Break |

### 12.3 The Redundancy Principle

Critical information must be communicated through at least two channels simultaneously. A phase transition is communicated through entity animation, music shift, AND particle change — not just one. If the player misses one channel (e.g., they are focused on dodging and do not see the particles), they still receive the information through another.

---

## 13. Victory and Failure

### 13.1 Victory

Victory in a Duality encounter should feel earned. The player should think: *"I won because I played well"* — not *"I won because my gear was good enough."*

A satisfying victory:
- Required the player to engage with the Balance Gauge.
- Had at least one moment of significant tension (near-death, Overload, or a tight Balance Break window).
- Was resolved clearly — the entity's death was visible, audible, and emotionally satisfying.
- Was acknowledged by the Relic.
- Produced rewards that felt appropriate to the challenge.

### 13.2 Failure

Failure in a Duality encounter should feel like a lesson. The player should think: *"I know what I did wrong"* — not *"That was unfair."*

A constructive failure:
- Had clear cause and effect — the player knows which mistake led to their death.
- Left the player with knowledge they can use in the next attempt.
- Was acknowledged by the Relic with encouragement, not mockery.
- Did not impose permanent penalties beyond the standard death consequences.

---

## 14. Encounter Types

### 14.1 Standard Encounters

Standard encounters are the default combat experience. They follow the seven-phase lifecycle but with minimal weight on Presence, Preparation, Escalation, and Climax. Most Rare and Epic entities fall into this category.

### 14.2 Boss Encounters

Boss encounters are significant, designed experiences that make full use of all seven phases. They feature:

- A distinct arena or environmental context.
- Multiple behavior phases.
- Full Presence and Preparation phases.
- Unique music, particle effects, and environmental changes.
- Unique Relic dialogue.
- Unique loot.

### 14.3 Hidden Encounters

Hidden encounters are optional, difficult-to-find experiences that reward exploration. They may feature:

- Unique spawn conditions (time of day, weather, specific location).
- Higher-Threat versions of standard entities.
- Unique environmental puzzles or triggers.
- Rare loot unavailable elsewhere.

### 14.4 World Encounters

World encounters are event-driven rather than location-driven. They occur when specific conditions are met in the world:

- A Godlike entity spawns anywhere in the world.
- A Legendary entity enters a populated area.
- A natural disaster (thunderstorm, eclipse) creates combat opportunities.

---

## 15. Interaction with Other Systems

### 15.1 The Encounter as Hub

The Encounter Framework is the hub through which all other combat-related systems connect:

| System | How It Connects to Encounters |
|---|---|
| **Threat Framework** | Threat Tier determines encounter weight, phase duration, and adaptation complexity. |
| **Balance Gauge** | Encounters test the player's ability to maintain Balance under pressure. The gauge's behavior during encounters is the primary gameplay challenge. |
| **Relic Personality** | The Relic speaks at key encounter moments: presence warning, phase transitions, victory, failure. |
| **Voice Framework** | Encounter-triggered dialogue uses CRITICAL priority; it will interrupt lower-priority voice. |
| **Adaptive Boss AI** | Encounter phases are the structure within which adaptive AI operates. Escalation and Climax are where adaptive behavior is most active. |
| **Living Codex** | Encounters unlock Codex entries for encountered entities, recording lore and player history. |
| **Loot Framework** | Encounter difficulty and entity Threat Tier determine loot quality and rarity. |
| **World Events** | Significant encounters (Godlike kills, first Legendary victory) are World Events that trigger global or environmental changes. |
| **Sound Design** | Every phase transition, escalation, and resolution has associated audio. |
| **VFX** | Phase transitions, entity states, and environmental changes use visual effects appropriate to the entity's Threat Tier. |
| **UI/UX** | Boss health bars, phase indicators, and threat-level HUD elements are driven by encounter state. |

---

## 16. Future Expansion

### 16.1 New Encounter Types

Future expansions may introduce new encounter types (raid encounters, time-attack encounters, survival gauntlets). They must:
- Follow the seven-phase lifecycle as their foundation.
- Respect the adaptation philosophy (challenge, not punish).
- Integrate with existing systems through the same connections defined in Section 15.
- Never require modification of the core Encounter Framework.

### 16.2 New Bosses

Adding a new boss requires:
1. Define its Threat Tier.
2. Design its behavior across all seven encounter phases.
3. Define its adaptation triggers and responses.
4. Create its dialogue set for the Relic.
5. Design its unique loot and Codex entry.

The Encounter Framework accommodates all of this without modification.

### 16.3 New Relic Interactions

Future Relics may have unique interactions with encounters. A Relic of Time might slow the Preparation phase. A Relic of Fury might shorten the Escalation phase. These interactions are defined in the Relic's design document, not in the Encounter Framework. The framework provides the structure; Relics provide the variation.

---

## 17. Design Principles

1. **Every encounter tells a story.** Beginning, rising tension, climax, resolution. This shape is universal.

2. **Phases must be felt, not told.** The player should know what phase they are in through sensory experience, not text notifications.

3. **Adaptation serves the player.** The encounter adjusts to create optimal challenge — not to defeat the player or to let them win.

4. **Preparation is a gift, not a waste of time.** The player's ability to prepare for significant encounters is a feature, not padding.

5. **Aftermath matters.** What happens after the fight is as important as the fight itself.

6. **Failure teaches.** Every death should leave the player better prepared for the next attempt.

7. **Victory should feel earned.** The player should never win because of stats. They should win because of decisions.

8. **Every encounter is personal.** No two players experience the same encounter identically.

---

## 18. Non-Negotiable Rules

1. **All significant encounters (Epic+) must follow the seven-phase lifecycle.** The weight of each phase may vary, but the structure is consistent.

2. **No encounter may begin without Presence appropriate to its Threat Tier.** The player must sense the encounter before engaging it.

3. **No phase transition may be silent.** Every transition must be communicated through at least two channels.

4. **No encounter may be unwinnable.** Every encounter must be surmountable through skill alone, without requiring specific gear thresholds.

5. **No encounter may be unloseable.** If the player makes no effort to engage with the mechanics, they should lose. Victory cannot be passive.

6. **The Relic must acknowledge every boss victory and every death.** Silence after these events is unacceptable.

7. **Aftermath must include tangible rewards (loot) and intangible rewards (Codex, Affinity, memory).** Neither alone is sufficient.

8. **Adaptation must never punish the player for doing well.** Escalation in response to player competence is appropriate challenge; punishment is not.

---

## 19. Final Statement

An encounter is not a fight. A fight is what happens when two creatures exchange damage until one dies. An encounter is a designed experience — a journey with a beginning, middle, and end. It has pacing. It has emotional weight. It tests the player not just on whether they can press buttons quickly enough, but on whether they can maintain Balance, read an opponent, adapt to changing conditions, and rise after falling.

The Encounter Framework ensures that every significant combat experience in Duality feels like an encounter, not a fight. It is the structure within which all other combat systems — Balance, Threat, Relic personality, Boss AI, loot — operate together as one cohesive experience.

When a player walks away from a Legendary encounter, they should not think: *"That was a tough fight."*

They should think: *"I will remember that."*

**That is an encounter. That is Duality.**

---

*When designing any encounter, return to this document. Read the seven phases again. Ask: "Does this encounter have a beginning, rising tension, a climax, and a resolution?" If the answer is no, it is not an encounter. It is a fight. Start over.*
