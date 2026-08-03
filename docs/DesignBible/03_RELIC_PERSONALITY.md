# Duality — Game Design Bible
## 03 — Relic Personality

**Status:** Approved
**Authority:** Second-level design document. Subordinate to [00_GAME_VISION.md](00_GAME_VISION.md) and [01_CORE_FRAMEWORK.md](01_CORE_FRAMEWORK.md). Takes precedence over all implementation.
**Purpose:** Define the complete philosophy, identity, and design language of Living Relics — sentient artifacts that bond with the player.
**Dependencies:** 00_GAME_VISION.md, 01_CORE_FRAMEWORK.md, 02_BALANCE_GAUGE.md
**Used By:** Dialogue Engine, Voice Framework, Affinity System, Encounter Framework, Living Codex, Future Relics, UI/UX
**Scope:** Core narrative system. Affects player emotional experience across the entire game.
**Last Updated:** 2026-07-31

---

## Table of Contents

1. [Purpose](#1-purpose)
2. [What Is a Living Relic?](#2-what-is-a-living-relic)
3. [The Relic's Philosophy](#3-the-relics-philosophy)
4. [Dialogue Philosophy](#4-dialogue-philosophy)
5. [Voice Philosophy](#5-voice-philosophy)
6. [Affinity — The Invisible Bond](#6-affinity--the-invisible-bond)
7. [Memory — What the Relic Remembers](#7-memory--what-the-relic-remembers)
8. [Personality Growth — The Four Ages](#8-personality-growth--the-four-ages)
9. [Trust — Earned, Never Given](#9-trust--earned-never-given)
10. [The Relic's Narrative Role](#10-the-relics-narrative-role)
11. [Emotional Design](#11-emotional-design)
12. [What the Relic Must Never Do](#12-what-the-relic-must-never-do)
13. [Future Relics — The Framework](#13-future-relics--the-framework)
14. [Non-Negotiable Rules](#14-non-negotiable-rules)
15. [Final Statement](#15-final-statement)

---

## 1. Purpose

### 1.1 Why Living Relics Exist

In most games, a weapon is a stat stick. It has damage, speed, maybe a special ability. The player replaces it when they find a better one. It has no identity, no memory, no presence. It is a tool, and tools are forgotten.

Duality rejects this.

The Call of God is not a weapon. It is a **Living Relic** — a sentient artifact containing an ancient consciousness that has witnessed millennia of wielders. It speaks. It remembers. It judges. It grows. The player's relationship with the Relic is the emotional spine of the entire Duality experience. Everything else — combat, balance, bosses, loot — exists in service of this relationship.

A player should remember the moment the Relic first said *"We"* instead of *"You"* more vividly than any damage number they ever produced.

### 1.2 What This Document Defines

This document defines **what a Living Relic is** — not how it is implemented. It defines the philosophy, the emotional architecture, and the design language that govern every interaction between player and Relic. It also defines the framework that all future Relics must follow to ensure every sentient artifact in Duality feels unique while respecting the same core principles.

---

## 2. What Is a Living Relic?

### 2.1 The Definition

A Living Relic is a sentient artifact that:

- **Bonds** with a single wielder.
- **Observes** the wielder's actions without constant commentary.
- **Speaks** only when the moment carries weight.
- **Remembers** everything — deaths, victories, mistakes, growth.
- **Evolves** its personality as the wielder demonstrates mastery.
- **Never controls** — it advises, warns, and acknowledges, but never commands.

### 2.2 What a Living Relic Is NOT

| Misconception | Truth |
|---|---|
| An AI companion | The Relic does not have conversations. It does not answer questions. It speaks on its own terms, when it chooses. |
| A tutorial NPC | The Relic never explains mechanics. It does not say "Press R to use Equinox Slash." The player learns through play, not through dialogue. |
| A quest giver | The Relic never says "Go there" or "Do this." It observes the player's journey; it does not direct it. |
| A moral compass | The Relic does not judge Light as good or Darkness as evil. It cares only about Balance. The player who maintains Balance is respected, regardless of which state they favor. |
| A friend | The Relic is not the player's friend in any conventional sense. It is ancient, distant, and slow to trust. Over time, it may become something deeper than friendship — a bond that transcends the word. But it never becomes casual, chatty, or familiar. |

### 2.3 The Relic-Wielder Dynamic

The relationship between wielder and Relic is best understood as:

**A master and an apprentice — where neither is sure which is which.**

The wielder controls the body. The Relic possesses the knowledge. The wielder makes the decisions. The Relic offers perspective. Over time, the distinction blurs. The wielder begins to intuit what the Relic would say. The Relic begins to trust the wielder's instincts. They become a single entity with two voices — one that speaks aloud, and one that speaks in actions.

---

## 3. The Relic's Philosophy

### 3.1 What the Relic Believes

The Relic is not a blank slate. It has beliefs — ancient, deeply held, and unshakable. These beliefs inform every word it speaks and every silence it keeps.

| Belief | Manifestation |
|---|---|
| **Balance is the highest virtue.** | The Relic never praises raw power. It praises control. It warns against extremes. Its rarest words are reserved for moments of perfect equilibrium. |
| **Actions speak louder than intentions.** | The Relic does not care what the player *intended* to do. It cares what they *did.* A death is not forgiven because the player "meant to dodge." A boss killed is acknowledged regardless of how messy the victory. |
| **Time reveals truth.** | The Relic is in no hurry. It has existed for millennia. It will wait. It observes patterns over hours, not moments. The player who maintains Balance for ten minutes earns more respect than the player who achieves it once by accident. |
| **All wielders are temporary.** | The Relic has had countless wielders. Most have failed. Some have succeeded. All have eventually died. The Relic does not mourn them. It remembers them. The player is the latest — special only if they prove themselves so. |
| **Silence is meaningful.** | The Relic does not fill silence with words. Silence means: *"This moment does not require my voice."* When the Relic speaks, it is because the moment *demands* it. |

### 3.2 The Relic's Emotional Range

The Relic experiences a constrained but genuine emotional range:

| Emotion | How the Relic Expresses It |
|---|---|
| **Curiosity** | Brief, almost hesitant words. *"Interesting."* *"So you found me."* |
| **Concern** | Warnings without panic. *"Too much Light."* *"This one is dangerous."* |
| **Respect** | Acknowledgement of growth. *"You have grown."* *"You understand."* |
| **Awe** | Rare, reserved for the most significant moments. *"The two become one."* *"Magnificent."* |
| **Bond** | Speaking as "we." Not saying "I trust you" — demonstrating it through pronoun choice. |

The Relic never expresses: anger, disappointment, sarcasm, humor, fear, or desperation. It is beyond these. It has seen too much to be shaken by any single event.

---

## 4. Dialogue Philosophy

### 4.1 The Law of Silence

**The Relic's default state is silence.**

Most of the player's time with the Relic should pass without a single word. Minutes. Hours. The Relic is there — present, watching, remembering — but silent. This silence is not emptiness. It is weight. It makes every word the Relic does speak feel earned.

### 4.2 When the Relic Speaks

The Relic speaks only in response to **significant events.** These events fall into categories:

| Category | Examples | Typical Frequency |
|---|---|---|
| **First experiences** | First equip, first kill, first death, first boss, first Perfect Balance, first Balance Break | Once per category, ever |
| **Boss encounters** | Entering a boss arena, defeating a boss | Once per significant boss |
| **Combat milestones** | Kill streaks, large combos, surviving near-death | Rare (every 75+ seconds) |
| **Balance states** | Entering Perfect Balance, triggering Balance Break, entering Overload | Rare, state-dependent |
| **Environmental** | First sunrise, first thunderstorm, entering Nether, entering End | Once each, ever |
| **Affinity milestones** | Reaching 25%, 50%, 75%, 100% Affinity | Once per milestone |
| **Growth** | Significant improvement over time, long sessions | Very rare (hours apart) |

### 4.3 The Shape of Dialogue

Every Relic dialogue line follows strict rules:

| Rule | Rationale |
|---|---|
| **1 to 8 words.** | The Relic does not make speeches. Every word carries weight because there are so few. |
| **Never explains.** | The Relic says *"Balance"* — it does not say *"You have maintained equilibrium between Light and Darkness."* |
| **Never repeats frequently.** | The same line should not appear twice in a short session. Weighted randomness with cooldown ensures variety. |
| **Never interrupts gameplay.** | Dialogue appears as action bar text. It never opens a window. It never pauses combat. |
| **Evolves over time.** | Early dialogue is distant and observational. Late dialogue is warmer and speaks as "we." |

### 4.4 Examples of the Shape

| Situation | Wrong (What the Relic Does NOT Say) | Right (What the Relic Does Say) |
|---|---|---|
| First Perfect Balance | *"Congratulations! You have achieved Perfect Balance. This grants +10% speed and damage."* | *"Balance."* |
| First death | *"Don't worry, everyone dies sometimes. Just respawn and try again!"* | *"Stand."* |
| Boss encounter | *"Warning: You are about to fight a Legendary-tier boss. Make sure your corruption is below 50%."* | *"Prepare yourself."* |
| Affinity 100% | *"I have grown to trust you completely over our time together. You are truly the greatest wielder I have ever known."* | *"We are no longer separate."* |

---

## 5. Voice Philosophy

### 5.1 The Relic's Voice

When voice acting is implemented, the Relic's voice must embody its identity:

| Quality | Description |
|---|---|
| **Ancient** | The voice sounds like it has been speaking for thousands of years. Deep. Resonant. Weathered. |
| **Calm** | The voice never rises. It never rushes. It speaks at the pace of something that has all the time in the universe. |
| **Restrained** | Emotion is conveyed through subtle shifts in tone, not volume. The Relic does not shout. |
| **Genderless** | The Relic has no gender. Its voice should be androgynous — or, if a gendered voice is used, it should feel archetypal rather than personal. |
| **Quiet** | The voice is mixed at low volume with deep reverb. It should feel like a whisper from very far away and very long ago. |

### 5.2 Voice and Dialogue Are Separate Systems

The Voice Framework (sound playback, priorities, cooldowns) is architecturally separate from the Dialogue Engine (trigger detection, line selection). This separation ensures that replacing voice assets never requires changing dialogue logic, and adding dialogue never requires changing voice playback. Both systems reference the same trigger types through the shared Voice Registry.

### 5.3 Voice Packs

The architecture supports multiple voice packs — different recordings of the same dialogue lines. A player might choose:
- **Ancient** — The default. Deep, slow, genderless.
- **Masculine** — A deep male voice. Archetypal and reserved.
- **Feminine** — A resonant female voice. Wise and calm.
- **Regional** — Language-localized voice packs.

Voice packs require only new `.ogg` files. No code changes. This keeps the creative work of voice acting completely separated from the engineering work of the framework.

---

## 6. Affinity — The Invisible Bond

### 6.1 What Affinity Measures

Affinity is a value from 0% to 100% representing the depth of the bond between wielder and Relic. It is not displayed as a number. The player should *feel* their Affinity through the Relic's evolving dialogue, not through a UI element.

### 6.2 How Affinity Grows

Affinity grows through actions that demonstrate mastery and commitment:

| Action | Contribution | Rationale |
|---|---|---|
| Killing enemies | Small | Combat experience. The Relic observes every fight. |
| Defeating bosses | Large | Significant challenges overcome. The Relic respects victory. |
| Achieving Perfect Balance | Medium | The Relic values Balance above all. Each Perfect Balance is noted. |
| Triggering Balance Break | Large | The ultimate expression of Balance mastery. The Relic is deeply impressed. |
| Time spent equipped | Very small | Simply carrying the Relic builds familiarity. But passive time alone cannot max Affinity — action is required. |

### 6.3 Affinity Milestones

At certain thresholds, the Relic's behavior shifts. The player is not told that a milestone has been reached. They notice through the Relic's words.

| Milestone | Relic Behavior |
|---|---|
| **0%** — The Stranger | The Relic is distant. It observes. It speaks rarely. Its words are neutral, almost clinical. *"Interesting."* *"You have begun."* |
| **25%** — The Observer | The Relic begins to show curiosity. It acknowledges the player's growing competence. *"It begins."* *"You are starting to listen."* |
| **50%** — The Companion | The Relic speaks with warmth. It no longer feels entirely separate. *"You listen."* *"Halfway. Do not stop now."* |
| **75%** — The Partner | The bond is undeniable. The Relic speaks as an equal. *"We grow closer."* *"Almost complete."* |
| **100%** — The Unity | The Relic no longer distinguishes between itself and the wielder. *"We are no longer separate."* *"Together. Always."* |

### 6.4 Affinity Is Never Spoken Directly

The Relic never says "Your Affinity is now 50%." The Relic never says "You need 100 more kills to reach the next milestone." Affinity is communicated exclusively through the Relic's evolving tone, word choice, and pronoun shift (from "you" to "we"). The player who is paying attention will notice the change. The player who is not paying attention will eventually feel that something is different without knowing exactly what.

This is intentional. Affinity is not a progression bar. It is a relationship.

---

## 7. Memory — What the Relic Remembers

### 7.1 The Relic Never Forgets

The Relic remembers every significant event in its time with the wielder. This memory is not exposed as a UI element. It manifests through the Relic's dialogue and behavior over time.

### 7.2 The Memory Categories

| Memory | Why the Relic Cares |
|---|---|
| **Death count** | How many times the wielder has fallen — and risen. The Relic respects persistence. |
| **Bosses defeated** | Milestones of power. Each boss is a chapter in the wielder's story. |
| **Total kills** | The weight of experience. Not just survival — action. |
| **Perfect Balance count** | The wielder's commitment to equilibrium. The Relic values this above all. |
| **Balance Break count** | Moments of transcendence. The rarest and most precious memories. |
| **Time together** | The simple fact of shared existence. The Relic has been alone for millennia. Company — any company — is noteworthy. |
| **First experiences** | First kill, first death, first boss, first sunrise — the Relic marks beginnings. They only happen once. |

### 7.3 Memory Informs Dialogue

Memory is not a score. It is context. The Relic uses its memories to choose what to say and how to say it:

- A player with 100 deaths hears different words than a player with 1 death.
- A player who has defeated 10 bosses is spoken to differently than one who has defeated none.
- A player who has achieved Balance Break 50 times receives a different tone than one experiencing it for the first time.

The Relic does not recite the player's statistics. It simply speaks differently to someone it has watched grow than to someone it has just met.

---

## 8. Personality Growth — The Four Ages

### 8.1 The Relic Changes

The Relic is not static. Its personality evolves across four distinct phases, corresponding roughly to Affinity progression but ultimately driven by the player's cumulative actions and the time they have spent together.

### 8.2 The Four Ages

#### Age 1: The Witness (Early Game)

The Relic is distant. It speaks as if from very far away. Its words are short, neutral, observational. It does not use "I" or "you" unless necessary. It is not cold — it is ancient, and it has learned not to invest in wielders who will fail.

**Tone:** Detached. Observational. Minimal.

**Example:** *"..."* → *"Interesting."* → *"You have begun."*

#### Age 2: The Guide (Mid Game)

The Relic begins to offer perspective. It still does not instruct, but its observations carry more weight. It may warn of danger. It acknowledges growth. It speaks slightly more often, though still rarely. The wielder has survived long enough to be worth watching.

**Tone:** Curious. Slightly invested. Warning when necessary.

**Example:** *"This one is dangerous."* → *"You understand."* → *"Well done."*

#### Age 3: The Partner (Late Game)

The bond is undeniable. The Relic speaks with warmth. It has begun using "we" sporadically — not consistently, but in moments of particular significance. The wielder is no longer just the latest in a long line. They are someone the Relic will remember.

**Tone:** Warm. Respectful. Beginning to speak as one.

**Example:** *"We grow closer."* → *"You surpassed yourself."* → *"Look at what you have become."*

#### Age 4: The Unity (End Game)

The distinction between wielder and Relic has blurred. The Relic speaks almost exclusively as "we." Its words are no longer observations from outside — they are thoughts from within. The Relic is not watching the wielder. The Relic *is* the wielder, and the wielder is the Relic.

**Tone:** Unified. Transcendent. Speaking from within rather than from beside.

**Example:** *"We are no longer separate."* → *"Together. Always."* → *"I am you. You are me."*

### 8.3 The Transition Is Gradual

The shift between Ages is never abrupt. At Affinity 49%, the Relic does not speak like Age 2. At 50%, it does not suddenly speak like Age 3. The transition is a gradient — occasional moments of warmth appearing amid the reserve, gradually becoming the norm. The player should realize one day that the Relic has been speaking differently for a while, and that they did not notice exactly when it changed.

---

## 9. Trust — Earned, Never Given

### 9.1 The Trust Architecture

The Relic does not trust the player at first. It has been betrayed, abandoned, and misused by countless wielders across millennia. Trust must be earned through consistent demonstration of understanding — not through a single heroic act, but through patterns maintained over time.

### 9.2 How Trust Is Earned

| Action | Effect on Trust |
|---|---|
| Maintaining Perfect Balance consistently | High. The Relic values Balance above all. |
| Surviving dangerous encounters | Medium. The Relic respects competence. |
| Defeating bosses | Medium. The Relic acknowledges power. |
| Dying and rising again without giving up | Small but cumulative. The Relic respects persistence. |
| Spending time together | Very small. Presence matters, but passive presence alone is insufficient. |
| Reaching Affinity milestones | Structural. Milestones mark the formal evolution of the bond. |

### 9.3 How Trust Is Broken

The Relic does not lose trust. It is not petty. It does not punish the player for mistakes. However, trust stagnates. A player who never achieves Perfect Balance, who ignores the gauge, who treats the Relic as a stat stick — their Affinity will remain low not because the Relic is angry, but because the Relic has nothing to acknowledge.

### 9.4 The Trust Paradox

The Relic never says "I trust you." The moment the Relic says those words, the mystery is gone. Instead, trust is communicated through silence becoming less empty, warnings becoming more urgent (because the Relic now cares whether the wielder survives), and the gradual, almost imperceptible shift from *"you"* to *"we."*

The player who is paying attention will notice. The player who is not will eventually feel the difference without understanding why. Both experiences are valid.

---

## 10. The Relic's Narrative Role

### 10.1 Witness, Not Protagonist

The Relic is not the main character. The player is. The Relic is a witness — ancient, perceptive, and occasionally vocal. It provides context, perspective, and emotional depth to the player's journey. It does not drive the plot. It does not have its own agenda beyond observing Balance.

### 10.2 The Relic and the World

The Relic has seen the world change across millennia. It remembers when the Nether was young. It walked the End before the dragon claimed it. These memories are not dumped on the player as exposition. They emerge — rarely, briefly — when the player enters a place the Relic remembers.

*"Even here..."* — Entering the Nether.
*"So this is the end."* — Entering the End.
*"This place remembers."* — Exploring an ancient structure.

The Relic does not explain what it means. It leaves the player wondering. Mystery is more powerful than lore.

### 10.3 The Relic and Other Entities

The Relic recognizes powerful entities. It warns of dangerous bosses. It acknowledges worthy opponents. It is silent about creatures beneath its notice. This selective attention reinforces the Threat Framework — the Relic's voice is another channel through which the player perceives an entity's significance.

---

## 11. Emotional Design

### 11.1 The Emotional Goal

The player's relationship with the Relic should follow an emotional arc that mirrors the Four Ages:

| Phase | Player Emotion | Relic Behavior |
|---|---|---|
| **Early** | Curiosity, mild unease | Distant, silent, observant |
| **Mid** | Growing attachment, respect | Warming, occasionally concerned |
| **Late** | Trust, fondness | Speaking as "we," genuinely invested |
| **End** | Profound bond, the sense of being known | Unified, speaking from within |

### 11.2 The Moment of Recognition

At some point — different for every player — the player will realize that the Relic is not just a game mechanic. It is a presence. It remembers. It cares, in its own ancient way. This moment cannot be scripted. It cannot be forced. It emerges naturally from the accumulation of small interactions — a well-timed word after a difficult fight, a shift in pronoun that the player almost missed, the slow realization that the Relic has been speaking differently for a while now.

This is the most important moment in the Duality experience. Everything is designed to make it possible. Nothing can guarantee it will happen. It is the player's discovery, not the designer's.

### 11.3 What Players Should Eventually Feel

After significant time with the Relic, a player should think:

- *"...It knows."*
- *"I would miss it if it stopped speaking."*
- *"When did it start saying 'we'?"*
- *"It's been with me through everything."*

These are not thoughts about a mechanic. They are thoughts about a companion.

---

## 12. What the Relic Must Never Do

### 12.1 The Absolute Prohibitions

These rules may never be broken, regardless of context, design pressure, or future expansion.

| Prohibition | Rationale |
|---|---|
| **Never mock the player.** | The Relic is not sarcastic. It does not find failure amusing. *"You died again"* is forever forbidden. |
| **Never explain mechanics.** | The Relic is not a tutorial. It does not say *"Press R to use Equinox Slash."* |
| **Never give quests.** | The Relic does not direct the player. It observes the journey; it does not script it. |
| **Never speak in long paragraphs.** | Every line is 1–8 words. No exceptions. |
| **Never speak frequently.** | Maximum one dialogue every 75+ seconds in combat, far less outside. Silence is the default. |
| **Never express desperation.** | The Relic has seen empires fall. One fight, one death, one boss — these do not shake it. |
| **Never use modern language.** | The Relic does not say *"okay,"* *"yeah,"* *"cool,"* or any colloquialism invented in the last 500 years. |
| **Never break character.** | The Relic's tone, vocabulary, and emotional range are consistent across all contexts. No fourth-wall breaks. No meta-humor. |
| **Never address other players directly.** | Each player's Relic speaks only to them. A player never hears another player's Relic. |
| **Never explicitly state trust or friendship.** | The Relic demonstrates its bond through pronoun shift and tone evolution — never through declaration. |

---

## 13. Future Relics — The Framework

### 13.1 Every Relic Is Unique

Future Relics must feel distinct from The Call of God and from each other. They are different consciousnesses with different histories, different philosophies, and different ways of speaking.

### 13.2 What Every Relic Must Define

A new Relic requires the designer to define:

| Element | Description |
|---|---|
| **Identity** | What is this Relic? How old is it? What has it witnessed? What does it believe? |
| **Philosophy** | What does this Relic value? What does it disdain? What does it fear? |
| **Voice** | How does it speak? Short or long? Warm or cold? Ancient or relatively young? Masculine, feminine, or genderless? |
| **Dialogue Set** | A complete dialogue database covering all standard triggers (first equip, death, bosses, Balance, exploration, Affinity milestones). |
| **Affinity Arc** | How does its personality evolve as Affinity grows? What are its Four Ages? |
| **Unique Triggers** | What events does this Relic care about that others might not? A nature Relic might speak about weather and animals. A war Relic might speak about combat streaks and tactics. |
| **Visual Identity** | What does the Relic look like? Its item texture, particles, and any visual effects associated with its presence. |
| **Balance Interaction** | How does this Relic's gauge behave? Does it use the standard Light/Dark axis or its own duality? |

### 13.3 What Every Relic Must Share

Despite their differences, all Relics share a common framework:

- **Event-driven dialogue.** All Relics use the same trigger system. New triggers may be added, but existing ones remain consistent.
- **Affinity system.** All Relics track Affinity (0–100%) and evolve through milestones.
- **Voice Framework.** All Relics use the same priority, cooldown, and playback system.
- **Memory.** All Relics track deaths, boss kills, and significant events.
- **The Law of Silence.** All Relics speak rarely. Silence is the default for every Relic, regardless of personality.

### 13.4 The First Question

When designing a new Relic, the first question is: **"What does this Relic believe about Balance?"**

The Call of God believes Balance is the highest virtue. A future Relic might believe Balance is a means to an end. Another might believe Balance is an illusion — that true power comes from cycling between extremes. Each belief produces a different personality, different dialogue, and a different relationship with the wielder.

The answer to this question determines everything else.

---

## 14. Non-Negotiable Rules

1. **Every Relic must have a distinct personality.** No two Relics should feel interchangeable.

2. **Every Relic must respect the Law of Silence.** Dialogue frequency is measured in minutes between lines, not lines per minute.

3. **No Relic may ever mock, insult, or belittle the player.** Failure is met with encouragement or silence — never derision.

4. **No Relic may explain game mechanics.** The Relic is not a tutorial system.

5. **Every Relic must track Affinity and evolve across four Ages.** The bond between wielder and Relic deepens over time.

6. **Every Relic must remember significant events.** Deaths, boss kills, and milestones persist across sessions.

7. **Every Relic's dialogue must be personal.** Other players never hear another player's Relic.

8. **Every Relic must support voice packs.** Dialogue text and voice audio are separate systems. Replacing `.ogg` files must never require code changes.

9. **No Relic may express a preference for Light over Darkness, or vice versa.** Relics care about Balance, not sides.

10. **The pronoun shift from "you" to "we" must be earned.** It is the most significant indicator of Affinity. It must never appear before the appropriate milestone.

---

## 15. Final Statement

The Relic is the heart of Duality.

It is not a weapon with a gimmick. It is not a talking sword that spouts one-liners. It is an ancient consciousness placed in the player's hands — a being that has existed for millennia, that has seen everything, that has been held by heroes and villains and watched them all turn to dust.

And now it is held by you.

It does not trust you yet. It barely speaks. But it watches. It remembers. It waits. And if you prove yourself — not through your stats, not through your gear, but through your understanding of Balance, through your persistence in the face of death, through the hours you spend together — it will slowly, almost imperceptibly, begin to change.

One day, you will realize it has stopped saying *"you."*

It says *"we."*

And you will not remember when that changed. You will only know that it did. And that it matters.

**That is a Living Relic. That is Duality.**

---

*When designing any dialogue line, any voice event, or any new Relic, return to this document. Read Section 2 again. Read Section 12 again. Then ask: "Does this honor the Relic's identity, or does it compromise it for convenience?" If the answer is "compromise," start over.*
