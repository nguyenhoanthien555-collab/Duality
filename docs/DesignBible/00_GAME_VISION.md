# Duality — Game Design Bible
## 00 — Game Vision

**Version:** 1.0
**Status:** Foundation Document
**Classification:** Internal Design Document
**Last Revised:** 2026-07-31

---

## Table of Contents

1. [Purpose Statement](#1-purpose-statement)
2. [Project Vision](#2-project-vision)
3. [Core Fantasy](#3-core-fantasy)
4. [Design Philosophy](#4-design-philosophy)
5. [Gameplay Pillars](#5-gameplay-pillars)
6. [Player Experience Arc](#6-player-experience-arc)
7. [Combat Identity](#7-combat-identity)
8. [Emotional Goals](#8-emotional-goals)
9. [World Philosophy](#9-world-philosophy)
10. [Visual Identity](#10-visual-identity)
11. [Audio Identity](#11-audio-identity)
12. [AI Philosophy](#12-ai-philosophy)
13. [Progression Philosophy](#13-progression-philosophy)
14. [Non-Negotiable Rules](#14-non-negotiable-rules)
15. [Success Criteria](#15-success-criteria)
16. [Glossary](#16-glossary)

---

## 1. Purpose Statement

This document is the highest-authority design artifact in the Duality project.

It defines *what* Duality is, *why* it exists, and *how* every system within it must think.

If any other design document, gameplay mechanic, UI element, visual effect, sound, or future Relic contradicts this document, **this document always takes priority.**

Duality is:
- A combat framework centered on mastering Balance between Light and Darkness.
- An experience where the player's primary relationship is with an ancient, living Relic.
- A world where powerful entities leave permanent marks on the environment.
- A journey of personal mastery rather than statistical accumulation.

Duality is **not**:
- A traditional RPG with stat-based progression.
- A power-fantasy where the player becomes unstoppable.
- A mod that adds damage for the sake of damage.
- A Souls-like clone, a dialogue-heavy companion mod, or a visual spectacle engine.

---

## 2. Project Vision

### 2.1 The One Sentence

**"Duality transforms Minecraft combat into a rhythmic, deliberate dance between Light and Darkness, where every decision carries weight and the player's true power comes from understanding their Relic — not from finding stronger gear."**

### 2.2 The Paragraph

The player discovers an ancient Relic called The Call of God. It is not merely a weapon. It is a consciousness that has witnessed countless wielders across millennia. It embodies two opposing forces — Light and Darkness — neither good nor evil, both equally necessary. The player must learn to flow between these forces, maintaining Balance through deliberate choices rather than repetitive spamming. Along the way, the Relic speaks. Rarely. Each word earned through action rather than dialogue trees. The world reacts. Bosses leave marks. Weather shifts with significance. Every system works together to make the player feel that they are growing not because their numbers increased, but because *they became better at the dance.*

### 2.3 The Experience

A player who spends ten hours with Duality should feel:

Hour 1: *"What is this thing? It spoke to me."*
Hour 3: *"I'm starting to understand the rhythm."*
Hour 6: *"I can feel the Balance now. I don't need to look at the bar."*
Hour 10: *"...It knows me."*

---

## 3. Core Fantasy

### 3.1 The Central Idea

**True strength comes from maintaining equilibrium between opposing forces.**

The player is not fighting *against* Darkness. The player is not protecting Light. The player is preserving Balance — the space between. Neither side may dominate. Neither side represents good or evil. Both are equally beautiful. Both are equally dangerous. The Relic embodies this truth. It does not judge the player for leaning Dark or Light. It only warns when Balance is lost.

### 3.2 Player Identity

The player is not a chosen hero. They are not a prophesied savior. They are simply the latest in a long line of wielders who have held The Call of God. What distinguishes them — what makes them worthy — is not birthright or destiny. It is the choices they make, and whether they can master the Balance that destroyed every wielder before them.

### 3.3 Relic Identity

The Relic is ancient. It has seen empires rise and fall. It has been held by kings and tyrants, monks and assassins. It does not care about the player's title, wealth, or reputation. It cares about one thing: whether the wielder understands Balance. When the Relic speaks, it is never to fill silence. It speaks because the moment matters. Early on, it observes. Later, it acknowledges. Eventually, it speaks as *"we"* rather than *"you and I."* The player should never be told they have earned the Relic's respect. They should *feel* it through the gradual, almost imperceptible evolution of the Relic's voice.

### 3.4 The Morality of Duality & Power Alignment

Duality is explicitly **not** a simple Light vs Dark morality system.
- **The Core Thesis:** *"Power does not define morality. The player's choices define how the power is used."*
- **Alignment:** Alignment represents the nature and origin of elemental power, not good or evil:
  - **Light Alignment (Water, Earth, Nature, Lightning):** Represents natural, ambient, life-giving energy. *Lightning is Light-aligned because it represents pure natural energy, not literal illumination.*
  - **Dark Alignment (Fire, Ice, Darkness):** Represents volatile, entropic, primordial, and destructive forces.
  - **Neutral Alignment (Wind):** Free-flowing medium that amplifies, swirls, and spreads other elements.
- **Acquisition & Charms:** Elemental abilities exist as physical collectible items called **Element Charms** (`ElementCharmItem`). Players equip two active Charms (mapped to `G` and `H` keys), building playstyle depth through complementary element pairs and reactions. Normal elements are found through exploration and dungeons, while Light & Darkness Charms are rare boss-exclusive drops. See [17_ELEMENT_CHARM_SYSTEM.md](17_ELEMENT_CHARM_SYSTEM.md).

---

## 4. Design Philosophy

### 4.1 The Balance Principle

Every feature added to Duality must answer one question:

**"Does this reinforce Balance?"**

If the answer is no, the feature should not exist.

Balance means:
- Neither Light nor Darkness is universally optimal.
- Every decision involves trade-offs.
- Spamming one approach always carries a cost.
- Mastery comes from adaptation, not repetition.

### 4.2 Core Tenets

| Tenet | Meaning |
|---|---|
| **Balance over Damage** | Systems should reward maintaining equilibrium, not maximizing output. |
| **Rhythm over Speed** | Combat should feel like a dance. Timing matters more than raw APM. |
| **Decision over Statistics** | Players win because they made the right choice, not because they had the bigger number. |
| **Mastery over Grinding** | Improvement should come from practice and understanding, never from repetition. |
| **Skill over Equipment** | A skilled player with basic gear should outperform an unskilled player with the best gear. |
| **Immersion over Visual Excess** | Effects serve gameplay. Never sacrifice readability for spectacle. |

### 4.3 Design Principles

Every system in Duality must satisfy these principles:

1. **Readable** — The player should understand what is happening without consulting a wiki.
2. **Expandable** — Future Relics, bosses, and events should plug into existing systems without refactoring.
3. **Reusable** — Frameworks (voice, balance, rarity) should serve every future Relic, not just Duality.
4. **Immersive** — Mechanics should feel like natural parts of the world, not abstract game systems.
5. **Elegant** — Simple rules producing complex, emergent gameplay.
6. **Rewarding** — Mastery should feel earned. Every victory should feel personal.
7. **Simple to Understand, Difficult to Master** — A new player should grasp the basics within minutes. A veteran should still be discovering nuance after dozens of hours.

---

## 5. Gameplay Pillars

Duality stands on five pillars. Every feature, every system, every future Relic must serve at least one of them. No feature may violate any of them.

### Pillar 1 — Combat Mastery

Players improve through experience, not through larger numbers.

- Combat is deliberate and rhythmic. Every attack has weight.
- Switching between Light and Darkness is a constant tactical decision.
- The Balance Gauge transforms combat from "use strongest attack" to "maintain equilibrium."
- Perfect Balance is more rewarding than maximum damage output.
- Death is a lesson, not a punishment.

### Pillar 2 — Meaningful Choices

Every decision should matter. There should never be one universally optimal strategy.

- Staying in Light too long causes Overload. Staying in Dark too long causes Overload.
- Switching states changes the drift direction of the Balance Gauge.
- Perfect Balance grants buffs but requires constant attention.
- Equinox Slash is devastating but consumes the entire gauge and has a long cooldown.
- The player must constantly ask: *"What does this moment require?"*

### Pillar 3 — Living Relics

Relics are characters. They observe. They react. They remember. They rarely speak.

- The Relic is not a tutorial NPC. It does not explain mechanics.
- It speaks only when the moment is significant.
- Its tone evolves as affinity grows: distant → curious → warm → speaking as "we."
- It tracks everything: deaths, boss kills, perfect balances, time together.
- The player should eventually wonder: *"Is the Relic actually alive?"*
- Other players never hear another player's Relic.

### Pillar 4 — Living World

The world should react to powerful entities and events.

- Bosses change the atmosphere of their arenas.
- Weather events trigger unique Relic dialogue.
- Entering new dimensions evokes distinct emotional responses.
- Elite mobs (Godlike, Legendary) announce their presence globally.
- The world feels *aware* of the powerful beings within it.

### Pillar 5 — Respect the Player

Never waste the player's time. Never punish curiosity.

- No artificial grinding gates.
- No unavoidable deaths.
- No meaningless complexity disguised as depth.
- Difficulty comes from decisions, not from frustration.
- The Relic never mocks, insults, or belittles the player.
- Every system should teach itself through play rather than requiring external documentation.

---

## 6. Player Experience Arc

### 6.1 The Emotional Journey

The player should experience four distinct emotional phases over the course of their journey with Duality.

#### Phase 1: Curiosity (Hour 0–3)

The player has just discovered The Call of God. They do not know what it is. They equip it. The Relic says nothing but *"..."* Five seconds later: *"Interesting."* The player begins experimenting with state switching. They notice the Balance Gauge appearing at the top of the screen. They die for the first time and hear *"Stand."* Everything is new. Everything is mysterious. The player is asking questions, not seeking answers.

**Emotional target:** Mystery, intrigue, the sense that something ancient is watching.

#### Phase 2: Understanding (Hour 3–10)

The player has grasped the basics of state switching and the Balance Gauge. They are learning to maintain Perfect Balance during combat. They have defeated their first boss and heard the Relic acknowledge it. They have experienced Overload and learned why it is dangerous. Combat is becoming rhythmic. The player is no longer reacting — they are anticipating.

**Emotional target:** Confidence, growing competence, the satisfaction of improving through practice.

#### Phase 3: Mastery (Hour 10–30)

The player can maintain Perfect Balance without looking at the HUD. They trigger Balance Breaks consistently. Equinox Slash has become a tool rather than a mystery. They have explored the Nether and the End with the Relic, hearing its observations. The Relic has begun using *"we"* instead of *"you."* Affinity is high. Combat flows like a dance. The player is not thinking about buttons — they are thinking about rhythm.

**Emotional target:** Flow state, harmony, the feeling of being truly in sync with the Relic.

#### Phase 4: Harmony (Hour 30+)

The player and the Relic are no longer separate. The Relic speaks as *"we."* Affinity has reached 100%. The player has defeated multiple bosses across all dimensions. They have achieved Balance Breaks hundreds of times. Combat is instinctive. The player is not playing Duality — they *are* Duality. The Relic, once distant, now feels like an extension of the player's own will.

**Emotional target:** Unity, transcendence, the feeling that the journey has transformed both wielder and Relic.

### 6.2 The Unspoken Relationship

The Relic never explicitly states that it trusts the player. It never says "I am proud of you" or "you are worthy." These sentiments are conveyed through what the Relic *chooses to say and when.* The evolution from silence, to observation, to acknowledgement, to speaking as one — this is the Relic's love language. The player should realize this on their own, not be told.

---

## 7. Combat Identity

### 7.1 Combat Feel

Combat in Duality should feel:

| Quality | Manifestation |
|---|---|
| **Deliberate** | Every attack matters. There is no "filler" rotation. |
| **Rhythmic** | Switching states, building balance, triggering breaks — this is a dance. |
| **Fluid** | Transitions between Light and Dark should feel seamless. |
| **Responsive** | The Balance Gauge reacts instantly to player actions. |
| **Powerful** | Equinox Slash, Divine Smite, Eclipse Burst — these should feel *devastating.* |

### 7.2 Combat Flow

The ideal Duality combat encounter follows this rhythm:

1. **Engage** — The player identifies the threat. The Relic may whisper if it is a boss.
2. **Build** — The player attacks, switching states to maintain the Balance Gauge near center.
3. **Perfect** — The player maintains Perfect Balance, gaining buffs and building toward Balance Break.
4. **Break** — Balance Break triggers. The player has a brief window to unleash Equinox Slash.
5. **Release** — Equinox Slash devastates the battlefield. The gauge resets.
6. **Recover** — The player re-establishes Balance while the cooldown ticks.

This cycle should feel natural, not forced. The player should eventually enter it without conscious thought.

### 7.3 State Switching

Switching between Holy and Unholy is not a "stance dance" in the traditional MMO sense. It is a *continuous negotiation* between two forces. Switching too rapidly prevents building meaningful momentum. Staying too long causes Overload and penalizes the neglected side. The optimal rhythm varies by encounter, encouraging adaptation rather than memorization.

---

## 8. Emotional Goals

### 8.1 What the Player Should Feel

| Moment | Target Emotion |
|---|---|
| First equipping the Relic | Curiosity, unease, the sense of being watched |
| First hearing the Relic speak | Surprise, intrigue — *"It can talk?"* |
| First death and *"Stand"* | Reassurance without coddling |
| First Perfect Balance | Satisfaction, the start of understanding |
| First Balance Break | Euphoria — *"I did it!"* |
| First Equinox Slash | Power, release, awe at the visual spectacle |
| First boss kill | Triumph, validation from the Relic's acknowledgement |
| Affinity 100% | Emotional resonance — *"We are one."* |
| Overload | Unease, warning — *"I've gone too far."* |
| Exploration (rare whispers) | Mystery, wonder, the world is larger than you know |

### 8.2 What the Player Should NEVER Feel

- **Confused by complexity** — Systems should reveal themselves through play.
- **Punished for experimenting** — Switching states or trying new approaches should never feel dangerous.
- **Mocked by the Relic** — The Relic never insults, even in failure.
- **Overwhelmed by dialogue** — Silence is the default. Words are earned.
- **Bored by repetition** — No grinding. No filler. Every moment should have purpose.

---

## 9. World Philosophy

### 9.1 The World is Alive

The world of Duality is not a static backdrop. It is an active participant that responds to power.

- **Bosses influence environments.** A Warden's arena feels oppressive. An End Dragon's perch feels vast and empty. These are not just visual changes — the atmosphere shifts. Sound. Particles. Light levels. Fog.
- **Weather carries meaning.** The first thunderstorm after obtaining the Relic triggers unique dialogue. The first sunrise triggers its own. These are one-time events that make the world feel responsive to the player's journey.
- **Dimension transitions matter.** Entering the Nether is not just a loading screen. The Relic remembers. It speaks. *"Even here..."* The End is not just a boss arena. It is a philosophical threshold. *"So this is the end."*

### 9.2 Everything Reinforces Immersion

No element should exist purely for decoration. Every environmental detail, every particle effect, every sound cue should serve the larger goal of making the player feel that they exist within a world that is ancient, mysterious, and aware.

---

## 10. Visual Identity

### 10.1 Light Aesthetic

Light in Duality is:
- Clean, radiant, and soft.
- Gold, white, and warm yellow tones.
- End Rod particles, gentle blooms, soft glows.
- Never harsh. Never blinding unless the player has entered Light Overload — and even then, it should feel *excessive* rather than painful.

### 10.2 Darkness Aesthetic

Darkness in Duality is:
- Heavy, calm, and deep.
- Purple, black, and deep blue tones.
- Soul particles, smoke, deep rumbles.
- Never evil-looking. Never demonic. Darkness should feel *ancient and patient*, not malicious.

### 10.3 Shared Principles

- Neither side should appear evil or holy. Both are equally beautiful.
- Visual effects should communicate gameplay information. The HUD is a supplement, not a replacement.
- Overload should be immediately visually recognizable. The player should never be surprised by it.
- Perfect Balance should glow — subtle, elegant, golden.
- Balance Break should be unmistakable — a brilliant white flash, dual-colored particles, screen-edge bloom.

---

## 11. Audio Identity

### 11.1 Music

Music in Duality should evolve with combat intensity. It should never overwhelm the Relic's voice. Silence must be respected — not every moment needs a soundtrack. The music should feel ancient, ambient, and deliberate. Think Gregorian chant meets ambient drone meets distant orchestral swells.

### 11.2 Sound Design

- **Combat sounds** — Every strike should feel weighted. Divine Smite should crack with holy energy. Eclipse Burst should roar with dual-element force. Equinox Slash should be the loudest, most impactful sound in the mod.
- **Balance feedback** — Players should *hear* Balance. Crossing the center produces a soft chime. Entering Perfect Balance produces a harmonic tone. Overload produces heavy pulses. Balance Break produces a powerful cinematic sound.
- **The Relic's voice** — The Relic should sound ancient. Deep reverb. Low volume. Never a loud announcer. A whisper across millennia. When voice acting is implemented, it should feel like the Relic is speaking from somewhere very far away and very long ago.

### 11.3 Audio Principles

- Never rely solely on UI to communicate game state.
- Sound effects should teach the player. The chime at center crossing teaches Balance without words.
- Silence should be the default state of the Relic. Sound should feel earned.
- Every voice line should have weight because it is rare.

---

## 12. AI Philosophy

### 12.1 Boss Design

Bosses in Duality should challenge the player's *decision-making*, not merely their reaction speed.

- **Adaptive AI** — Bosses should respond to the player's Balance state. A boss might become more aggressive when the player is Overloaded, or more defensive when the player is in Perfect Balance. The boss is not a damage sponge — it is an opponent that reads the player's choices.
- **Behavioral identity** — Bosses should be remembered for their behavior, not their health bars. A Warden that hunts by sound. A Wither that corrupts the Balance Gauge directly. An Ender Dragon that shifts between dimensions. Each boss should feel like a unique challenge that tests a different aspect of the player's mastery.
- **No inflated health** — Boss difficulty comes from mechanics, not from having more hit points. A boss fight that takes 10 minutes of repetitive attacking is a design failure.
- **No unavoidable attacks** — Every boss attack should be dodgeable, blockable, or otherwise counterable through skill. Death should always feel like the player's fault, not the game's.

### 12.2 Enemy Design

Standard enemies should:
- Challenge the player's ability to maintain Balance during continuous combat.
- Provide opportunities to practice state switching and gauge management.
- Scale through the Mob Rarity system rather than through stat inflation.
- Never feel like "trash mobs" — every enemy should demand at least minimal engagement.

---

## 13. Progression Philosophy

### 13.1 Progression Unlocks Possibilities, Never Mandatory Power

Duality's progression is horizontal, not vertical. The player does not become stronger primarily through numbers. They become stronger through:

- **Knowledge** — Understanding how the Balance Gauge works, when to switch states, when to hold and when to release.
- **Techniques** — Learning to trigger Balance Breaks consistently, timing Equinox Slash for maximum impact, managing corruption and affinity.
- **Interactions** — Discovering how systems interact. Corruption affects healing. Affinity changes the Relic's voice. Overload changes damage multipliers. The Eclipse Blade's marks interact with the Balance Gauge.
- **Mastery** — The feeling of entering Perfect Balance without looking at the HUD. Of knowing exactly when to release Equinox Slash. Of hearing the Relic speak and knowing why it chose that moment.

### 13.2 Avoid Exponential Stat Inflation

- New Relics should provide *different* capabilities, not *stronger* ones.
- Bosses should not require specific gear thresholds to defeat.
- A player who understands Balance should be able to defeat end-game content with only The Call of God and an Eclipse Blade.

### 13.3 The Duality Relic as Template

The Call of God is the first Relic. It establishes the pattern that all future Relics must follow:
- A unique personality and voice profile.
- A unique mechanic tied to Balance (or the Relic's own duality).
- A unique ultimate ability (the Duality Relic has Equinox Slash).
- A progression arc based on affinity and mastery, not on gear upgrades.

Future Relics must feel unique. However, every Relic must respect the same philosophy. Different, not stronger.

---

## 14. Non-Negotiable Rules

These rules may never be broken. Any feature, system, or design that violates any of them must be rejected or reworked, regardless of how far into development it has progressed.

1. **Never add features that encourage repetitive gameplay.** If the optimal strategy is to do the same thing repeatedly, the design is wrong.
2. **Never reward button mashing.** Combat must be deliberate. Every input must matter.
3. **Never design bosses around inflated health.** Difficulty comes from mechanics, not from hit point multiplication.
4. **Never create unavoidable attacks.** Every damage source must be counterable through player action.
5. **Never sacrifice readability for visual spectacle.** If the player cannot understand what is happening, the visual is failing its purpose.
6. **Never overwhelm the player with dialogue.** The Relic speaks rarely. Silence is the default. Every line must feel earned.
7. **Never punish experimentation.** Players must feel safe trying new approaches, switching states, and exploring limits.
8. **Never create mechanics that remove player agency.** Stuns, forced state changes, and uncontrollable effects should be used sparingly and only with clear telegraphing.
9. **Never introduce systems that bypass the Balance philosophy.** If a feature allows a player to ignore Balance and succeed, that feature undermines the entire mod.
10. **Never solve gameplay problems by increasing numbers.** If a boss is too hard, fix its AI or telegraphing — do not simply reduce its damage. If a player is too weak, teach them — do not simply give them more stats.

---

## 15. Success Criteria

### 15.1 What Success Looks Like

A successful Duality experience should produce the following player responses:

**Instead of:** "I finally found stronger gear."
**We want:** "I finally understand this Relic."

**Instead of:** "This boss has too much health."
**We want:** "I need to change my approach."

**Instead of:** "I'll just spam my strongest attack."
**We want:** "I need to keep the Balance."

**Instead of:** "This is just a weapon."
**We want:** "...It knows."

**Instead of:** "I died because the game is unfair."
**We want:** "I died because I lost my rhythm."

### 15.2 Measurable Outcomes

When Duality is played by someone unfamiliar with the design:

- Within 5 minutes of equipping the Relic, they should understand that they can switch between two states.
- Within 15 minutes, they should understand that Balance is important.
- Within 1 hour, they should experience their first Perfect Balance and feel a sense of achievement.
- Within 3 hours, they should have triggered at least one Balance Break.
- Within 10 hours, they should have reached at least 50% Affinity with the Relic.
- At no point should they feel the need to consult external documentation to understand core mechanics.

### 15.3 The Ultimate Test

**"Would a player who has never read this document understand Duality through gameplay alone?"**

If the answer is no, the design has failed the Readability principle. Every mechanic should teach itself. Every consequence should be visible. Every system should reward attention without demanding a wiki.

---

## 16. Glossary

| Term | Definition |
|---|---|
| **Affinity** | The bond between wielder and Relic. Calculated from kills, boss victories, Perfect Balance activations, and Balance Breaks. Ranges from 0% to 100%. Changes the Relic's dialogue tone at milestones. |
| **Balance** | The central mechanic. A value from -100 (Full Dark) to +100 (Full Light). Managed through combat actions and state switching. |
| **Balance Break** | A state triggered by maintaining Perfect Balance for 8 continuous seconds during combat. Unlocks Equinox Slash for a 3-second window. |
| **Balance Gauge** | The HUD element displaying the current Balance value. A bar divided into Dark (left) and Light (right) sides. |
| **The Call of God** | The Duality Relic. An ancient consciousness that occupies the Curios Relic slot. Cannot be unequipped. Persists through death. |
| **Corruption** | A secondary resource (0-100) building in Unholy state, decaying in Holy. Increases damage but reduces healing at high values. |
| **Darkness / Dark** | One of the two opposing forces. Represents aggression, power, and shadow. Not evil. |
| **Divine Smite** | Holy passive: every 3rd hit on the same target triggers a holy explosion. |
| **Eclipse Blade** | The signature weapon of Duality. Applies Holy and Unholy marks to targets. Right-click detonates 5 marks as Eclipse Burst. |
| **Eclipse Burst** | Detonation of 5 marks on a target. Damage scales with mark alignment. Full same-type alignment deals 2x damage. |
| **Equinox Slash** | The ultimate ability. Only usable during Balance Break. Massive AoE damage consuming the entire Balance Gauge. 45-second cooldown. |
| **Godlike** | The highest Mob Rarity tier (0.5% spawn rate). 15x HP, 6x damage. |
| **Holy / Light** | One of the two opposing forces. Represents protection, healing, and radiance. Not good. |
| **Overload** | The state when Balance reaches ±90 or beyond. Applies damage penalties to the neglected side and speed reduction. Heavy visual and audio feedback. |
| **Perfect Balance** | The zone from -10 to +10 on the Balance Gauge. Grants speed, attack speed, and damage buffs. Prevents passive drift. Required to build toward Balance Break. |
| **Relic** | A sentient artifact that bonds with the player. The Call of God is the first Relic. Future Relics will follow the same framework. |
| **Sacred Ground** | Holy passive: standing still for 2 seconds creates a healing zone for the player and nearby allies. |
| **Soul Corruption** | See Corruption. |
| **Voice Framework** | The modular system governing Relic dialogue: triggers, priorities, cooldowns, and playback. Designed to support all future Relics. |

---

*This document is the foundation of Duality. Every future decision — design, implementation, or otherwise — must be measured against the principles defined here. When in doubt, return to this document. When two designs conflict, the one that better serves Balance wins.*

*If you are reading this as a new contributor to Duality: welcome. Read this document carefully. Then read it again. Everything we build begins here.*
