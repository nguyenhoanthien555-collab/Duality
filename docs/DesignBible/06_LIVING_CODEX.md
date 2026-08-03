# Duality — Game Design Bible
## 06 — Living Codex

**Status:** Approved
**Authority:** Second-level design document. Subordinate to [00_GAME_VISION.md](00_GAME_VISION.md) and [01_CORE_FRAMEWORK.md](01_CORE_FRAMEWORK.md). Takes precedence over all implementation.
**Purpose:** Define the Living Codex — an evolving in-game knowledge system that records the player's discoveries, battles, and relationship with the Relic.
**Dependencies:** 00_GAME_VISION.md, 01_CORE_FRAMEWORK.md, 03_RELIC_PERSONALITY.md, 04_THREAT_FRAMEWORK.md, 05_ENCOUNTER_FRAMEWORK.md
**Used By:** Relic Personality, Encounter Framework, World Events, UI/UX, Future Relics
**Scope:** Narrative and progression system. Affects player knowledge, lore delivery, and long-term engagement.
**Last Updated:** 2026-07-31

---

## Table of Contents

1. [Purpose](#1-purpose)
2. [Codex Philosophy](#2-codex-philosophy)
3. [The Book That Writes Itself](#3-the-book-that-writes-itself)
4. [Discovery — How Knowledge Is Earned](#4-discovery--how-knowledge-is-earned)
5. [Codex Categories](#5-codex-categories)
6. [Progressive Unlocking](#6-progressive-unlocking)
7. [Hidden Lore](#7-hidden-lore)
8. [Relic Memories](#8-relic-memories)
9. [Boss Histories](#9-boss-histories)
10. [Player History](#10-player-history)
11. [Narrative Evolution](#11-narrative-evolution)
12. [The Codex as Companion](#12-the-codex-as-companion)
13. [Design Principles](#13-design-principles)
14. [Future Entries](#14-future-entries)
15. [Non-Negotiable Rules](#15-non-negotiable-rules)
16. [Final Statement](#16-final-statement)

---

## 1. Purpose

### 1.1 Why a Living Codex Exists

In most games, the player's knowledge exists only in their head. They remember which bosses they have defeated, which places they have explored, which secrets they have uncovered. The game does not remember with them. If they take a break for a month and return, the world is amnesiac — it does not know what the player has done.

Duality rejects this.

The Living Codex is the game's memory. It records every significant discovery, every boss defeated, every death, every moment of growth. It does not merely store information — it **presents** it. The Codex is a book that writes itself as the player journeys through the world, transforming from a nearly empty volume into a rich chronicle of the player's unique experience.

### 1.2 What the Codex Is

The Codex is:
- A record of the player's journey, written in real time as events occur.
- A repository of lore — about the world, the Relic, the entities within it, and the player's own history.
- A reflection of the player's relationship with the Relic. The Relic's voice and perspective permeate the Codex's pages.
- A reward for curiosity. Players who explore, experiment, and engage deeply with the world unlock more of the Codex.

### 1.3 What the Codex Is NOT

- A wiki. The Codex does not contain exhaustive mechanical data.
- A quest log. The Codex records what *has happened*, not what *should happen next.*
- A tutorial. The Codex supplements player knowledge; it does not replace the need to learn through play.
- A completionist checklist. The Codex has no "100% completion" metric. It is a chronicle, not a scorecard.

---

## 2. Codex Philosophy

### 2.1 Knowledge Is Earned, Not Given

The Codex begins nearly empty. A few pages. A title. The Relic's name. Nothing more. Every entry must be **unlocked** through player action. The player does not read the Codex to learn about the world. The player experiences the world, and the Codex records what they have learned.

### 2.2 The Codex Belongs to the Player

No two players' Codices are identical. One player may have extensive entries on the Nether, having spent hours exploring its depths, while their entries on the End remain sparse. Another may have detailed boss histories but few exploration notes. The Codex is a portrait of the player's journey — their choices, their interests, their experiences.

### 2.3 The Codex Speaks with the Relic's Voice

The Codex is not written in a neutral, omniscient third person. It is written from the Relic's perspective — ancient, observant, occasionally cryptic. The Relic is the narrator of the Codex. Its personality, its beliefs, and its evolving relationship with the player shape every entry.

Entries unlocked at low Affinity are brief, observational, and distant. Entries unlocked at high Affinity are warmer, more personal, and occasionally speak of "us" and "we."

### 2.4 Mystery Is Preserved

The Codex does not explain everything. Some entries contain fragments — incomplete information, unanswered questions, hints of deeper truths not yet uncovered. The Codex should make the player *more* curious about the world, not less. Every answered question should suggest two more unasked ones.

---

## 3. The Book That Writes Itself

### 3.1 The Physical Object

The Codex is a book. The player can open it, flip through its pages, and read its entries. It exists as a tangible object in the game world — not just a menu screen. It has weight. It has presence. Its appearance evolves as it fills with knowledge: a thin volume at the start of the journey, a substantial tome by the end.

### 3.2 The Act of Discovery

When the player unlocks a new Codex entry, it should feel like a discovery — not a notification. A subtle sound. A brief particle effect. The book glowing faintly in the player's inventory. The entry appears not as a pop-up, but as a new page waiting to be read when the player chooses to open the Codex.

### 3.3 Reading Is Optional, But Rewarded

The player is never forced to read the Codex. It does not interrupt gameplay. It does not pop up demanding attention. But the player who *chooses* to open it, to read its entries, to follow its threads of lore — that player is rewarded with a deeper, richer understanding of the world, the Relic, and their own journey.

---

## 4. Discovery — How Knowledge Is Earned

### 4.1 Discovery Triggers

Codex entries are unlocked through specific player actions:

| Trigger Type | Example | Codex Entry Unlocked |
|---|---|---|
| **First encounter** | Seeing an entity for the first time | Basic entity entry: name, appearance, Threat Tier |
| **First kill** | Killing an entity for the first time | Combat entry: behavior patterns, weaknesses, tactics |
| **Multiple kills** | Killing an entity many times | Advanced entry: deeper lore, ecological notes, Relic commentary |
| **Boss victory** | Defeating a boss | Boss entry: full history, combat analysis, Relic's impressions |
| **Location discovery** | Entering a significant location | Location entry: description, atmosphere, hidden details |
| **Relic milestone** | Reaching Affinity thresholds | Relic memory entry: the Relic's reflections on the wielder |
| **Balance milestone** | First Perfect Balance, first Break | Balance entry: the Relic's teachings on equilibrium |
| **World event** | First thunderstorm, first sunrise with Relic | World entry: the Relic's observations on nature |
| **Hidden condition** | Performing a specific, unmarked action | Secret entry: hidden lore, cryptic revelations |

### 4.2 Discovery Is Immediate but Unobtrusive

The moment a discovery trigger fires, the Codex entry is created. The player does not need to "accept" or "collect" it. The entry exists. But the player is not forced to read it immediately. A subtle indicator — the book icon gaining a faint glow, a small particle effect — lets the player know something new is available. They can read it now, later, or never. The choice is theirs.

---

## 5. Codex Categories

### 5.1 The Organization

The Codex is organized into categories, each representing a different dimension of the player's knowledge:

| Category | Content | Unlock Method |
|---|---|---|
| **Bestiary** | Entities encountered and defeated — from Common to Godlike | Encountering and killing entities |
| **Bosses** | Boss encounters — histories, combat records, Relic impressions | Defeating bosses |
| **World** | Locations, dimensions, environmental phenomena | Exploring significant places |
| **The Relic** | The Call of God's history, philosophy, and teachings | Affinity milestones, Balance milestones |
| **Balance** | Teachings on Light, Darkness, and equilibrium | Perfect Balance, Balance Break, Overload events |
| **Chronicle** | The player's personal history — deaths, victories, statistics | Accumulated gameplay events |
| **Secrets** | Hidden lore, cryptic fragments, unanswered questions | Hidden conditions, exploration, Affinity thresholds |

### 5.2 Category Evolution

Each category grows differently:

- **Bestiary** grows through combat. Every new entity adds an entry. Every repeated kill deepens the existing entry.
- **Bosses** grows through major victories. Each boss defeated adds a significant entry with multiple pages.
- **World** grows through exploration. The more the player travels, the more locations are recorded.
- **The Relic** grows through Affinity. The deeper the bond, the more the Relic reveals about itself.
- **Balance** grows through mastery. The more the player engages with the gauge, the more teachings are unlocked.
- **Chronicle** grows through living. Every significant event adds a line to the player's history.
- **Secrets** grows through curiosity. The player who pokes at the edges of the world finds what is hidden there.

---

## 6. Progressive Unlocking

### 6.1 The Depth Model

Codex entries have depth. A single entity may have multiple levels of entry, each unlocked by deeper engagement:

| Depth | Unlock Condition | Content |
|---|---|---|
| **Surface** | First encounter | Name, appearance description, Threat Tier |
| **Combat** | First kill | Behavior patterns, attack types, tactical notes |
| **Lore** | Multiple kills (e.g., 10, 50, 100) | Ecological role, history, Relic's philosophical observations |
| **Mastery** | Exceptional achievement (e.g., kill without taking damage, kill during Balance Break) | Hidden detail, secret weakness, Relic's personal reflection |

### 6.2 Depth Rewards Persistence

A player who engages deeply with a particular entity — hunting it, studying it, mastering its patterns — is rewarded with richer and richer Codex entries. This creates an incentive to engage with the world beyond the surface level, without ever making deeper engagement mandatory.

### 6.3 The Player's Choice

The player who wants only surface-level information gets it on first encounter. The player who wants mastery-level depth must earn it through repeated engagement. Neither player is wrong. The Codex serves both.

---

## 7. Hidden Lore

### 7.1 The Unmarked Path

Some Codex entries have no obvious unlock condition. They are discovered through experimentation, exploration, or sheer persistence. The player who wanders off the marked path — who climbs the unclimbable mountain, who sits with the Relic through a full day-night cycle, who defeats a Godlike entity with only the Eclipse Blade — may find entries that most players never see.

### 7.2 The Philosophy of Secrets

Hidden lore exists to reward the curious, not to frustrate the completionist. There is no achievement for unlocking every secret entry. There is no counter showing how many remain undiscovered. Secrets are gifts — small, private moments between the player and the Codex. Their value comes from their rarity, not from their quantity.

### 7.3 Cryptic Fragments

Some hidden entries are deliberately incomplete. A fragment of a sentence. A reference to something that does not yet have its own entry. A question without an answer. These fragments serve two purposes:

1. **They create mystery.** The player wonders: *"What does this mean? Where is the rest?"*
2. **They future-proof the Codex.** A fragment can be completed by future content — a new boss, a new Relic, a new world event — without retroactively changing existing entries.

---

## 8. Relic Memories

### 8.1 The Relic as Narrator

The Codex is not an omniscient narrator. It is the Relic, speaking through the pages. Every entry in The Relic and Balance categories is written in the Relic's voice — specifically, the Relic's voice *at the player's current Affinity level.*

### 8.2 Affinity-Voiced Entries

The same information, presented at different Affinity levels, reads differently:

| Entry Topic | Low Affinity (0–24%) | High Affinity (75–100%) |
|---|---|---|
| First boss kill | *"The creature fell. The wielder survived. It was adequate."* | *"We faced our first true challenge together. The creature was formidable. We were more so."* |
| Perfect Balance | *"The wielder momentarily achieved equilibrium. It is noteworthy."* | *"We found the center again today. It feels like coming home. It always does."* |
| Player death | *"The wielder fell. They rose. This is the pattern."* | *"We fell. I felt it — the darkness, the silence. Then we rose. Together."* |

### 8.3 Memories as Milestones

Certain Relic memories are tied to specific milestones: first kill, first boss, first death, 100th kill, 10th boss, reaching each Affinity threshold. These entries are written with particular care — they are the Relic's diary, its private reflections on its time with the wielder.

---

## 9. Boss Histories

### 9.1 Every Boss Has a Story

Every boss in Duality — vanilla and custom — has a history. The Warden is not just a monster; it is an ancient guardian of the deep dark, a being that predates human memory. The Ender Dragon is not just a final boss; it is the last of its kind, the warden of a dimension that was once populated by its kin.

These histories are not told through cutscenes or dialogue trees. They are told through the Codex — fragments unlocked by defeating the boss, deeper fragments unlocked by defeating it multiple times or under specific conditions.

### 9.2 The Boss Entry Structure

| Section | Content |
|---|---|
| **Name and Title** | The boss's name and its Threat Tier designation |
| **Appearance** | A description — visual, atmospheric, sensory |
| **History** | What the Relic knows of the boss's origin and past |
| **Combat Record** | How many times the player has fought and defeated this boss |
| **Tactical Notes** | Observed behavior patterns, attack types, weaknesses |
| **Relic's Reflection** | The Relic's personal thoughts on this boss — what it represents, why it matters |

### 9.3 The Evolving Entry

A boss entry is not static. The first time the player defeats the Warden, they unlock a basic entry. The fifth time, the entry deepens — the Relic has had time to reflect, to recall details it had forgotten. The entry is a living document, growing alongside the player's experience.

---

## 10. Player History

### 10.1 The Chronicle

The Chronicle is the player's personal history — a timeline of significant events recorded by the Relic. It is not a statistics screen. It is a story, told in chronological order, of the player's journey.

### 10.2 Chronicle Entries

| Event | Chronicle Entry |
|---|---|
| First equip | *"The Call of God found a new wielder today. We shall see what they become."* |
| First kill | *"The first life taken in our name. It was necessary."* |
| First boss defeated | *"Our first true trial. The creature was worthy. We were more so."* |
| Affinity 50% | *"Halfway to unity. The bond feels... familiar. Like something I had forgotten."* |
| 100th kill | *"One hundred. A number. Also a milestone. The wielder no longer hesitates."* |
| 10th death | *"Ten falls. Ten rises. Persistence becomes identity."* |
| Balance Break | *"We broke the Balance today. Both forces, released as one. I had forgotten what this felt like."* |

### 10.3 The Chronicle as Autobiography

The Chronicle is the player's autobiography, co-authored by the Relic. It is deeply personal. No other player can read it. It is not a feature to be shown off — it is a record to be reflected upon, privately, in quiet moments between battles.

---

## 11. Narrative Evolution

### 11.1 The Story That Emerges

The Codex does not tell a pre-written story. It records the story that **emerges** from the player's actions. Two players who both defeat the Ender Dragon will have different Chronicle entries, because they took different paths to get there — different deaths, different bosses killed or avoided, different moments of Balance achieved or missed.

### 11.2 The Relic's Perspective Evolves

As Affinity grows, old entries do not change — but new entries are written from a different perspective. The player can flip back to early entries and see the Relic's distant, observational tone, then flip forward to recent entries and see the warmth that has grown. The contrast tells its own story.

### 11.3 The Unwritten Ending

The Codex has no final page. It does not end when the player defeats the Ender Dragon. It does not end when Affinity reaches 100%. It continues as long as the player continues — recording new bosses added by future updates, new Relics acquired, new secrets discovered. The Codex is not a book with an ending. It is a book that is never finished.

---

## 12. The Codex as Companion

### 12.1 More Than a Menu

The Codex should feel like a companion — a quieter, more constant presence than the Relic's spoken voice. The Relic speaks rarely, in moments of significance. The Codex is always there, always available, always ready to be opened and read. It keeps the player company during quiet moments — waiting out a thunderstorm, resting after a difficult fight, sitting by a campfire in the dark.

### 12.2 The Ritual of Reading

Opening the Codex should feel like a small ritual. The book appears. The pages turn. The player's entries are there — *their* Bestiary, *their* Chronicle, *their* history with the Relic. Reading the Codex is an act of reflection, not information retrieval. It is for the moments when the player wants to remember where they have been and how far they have come.

### 12.3 Private, Not Secret

The Codex is private — other players cannot read it. This is not because it contains secrets. It is because it is personal. The Chronicle entries about the player's deaths, their moments of Balance, their relationship with the Relic — these are not for public consumption. They are between the player and their Relic.

---

## 13. Design Principles

1. **Every entry is earned.** The Codex begins empty and fills through player action. Nothing is pre-unlocked.

2. **The Relic is the narrator.** Every entry carries the Relic's voice, personality, and evolving perspective.

3. **Depth rewards persistence.** Surface entries unlock on first encounter. Deeper entries require repeated engagement.

4. **Mystery is preserved.** Some entries are deliberately cryptic, incomplete, or hinting at truths not yet revealed.

5. **The Codex is personal.** No two players have the same Codex. The Chronicle is unique to each player.

6. **Reading is optional but rewarded.** The player who engages with the Codex gains deeper understanding; the player who ignores it loses nothing essential.

7. **The Codex never interrupts.** Entries are unlocked silently. The player reads them when they choose.

8. **The Codex never ends.** It grows with future content, future Relics, and the player's continued journey.

---

## 14. Future Entries

### 14.1 Content-Driven Expansion

Future content — new bosses, new Relics, new dimensions, new world events — automatically creates the potential for new Codex entries. The framework accommodates new entries without modification:

- A new boss adds Bestiary, Boss, and Chronicle entries.
- A new Relic adds entries to The Relic and Balance categories.
- A new dimension adds entries to the World category.
- A new world event adds entries to the Chronicle.

### 14.2 Player-Driven Expansion

Some entries are unlocked by player action, not by content updates. A player who achieves something exceptional — defeating a Godlike entity without taking damage, maintaining Perfect Balance for an entire boss fight — may unlock unique Chronicle entries that most players never see.

### 14.3 The Framework's Stability

The Codex framework does not need to change when new content is added. New entries are data — text, unlock conditions, Affinity-voiced variants. The structure that displays them, organizes them, and narrates them remains constant.

---

## 15. Non-Negotiable Rules

1. **Every Codex entry must be unlocked through player action.** No entry is available from the start.

2. **The Codex must use the Relic's voice.** The Relic is the sole narrator. No omniscient third-person descriptions.

3. **The Codex must evolve with Affinity.** Low-Affinity entries are distant; high-Affinity entries are warm and speak as "we."

4. **The Chronicle must record every death, every boss kill, and every significant milestone.** These are the bones of the player's story.

5. **The Codex must never interrupt gameplay.** Entries unlock silently. The player reads at their leisure.

6. **The Codex must be private.** No other player may read it.

7. **The Codex must never present itself as a completionist checklist.** No "X/Y entries unlocked" counters. No 100% metric.

8. **Hidden entries must remain hidden — no hints, no clues, no "you are missing something."** Secrets are gifts, not obligations.

9. **Old entries must never retroactively change.** The Relic's perspective evolves, but its past words remain as they were written. The contrast is the point.

10. **The Codex must outlive any single content update.** Its structure accommodates infinite future entries without modification.

---

## 16. Final Statement

The Living Codex is the book of your journey. It begins empty — a handful of blank pages waiting to be filled. It ends never, because your journey does not end. Every creature you face, every boss you defeat, every death you suffer and rise from, every moment of Balance you achieve — all of it is recorded here, in the Relic's ancient voice, for you and you alone.

Open it after a difficult fight and read what the Relic thought of your victory. Open it after a death and read what the Relic said when you rose again. Open it after a hundred hours and see how far you have come — how the Relic's distant observations have become warm, how the blank pages have filled with history, how the empty book has become a chronicle of a life lived in pursuit of Balance.

The Codex is not just a record of what happened. It is proof that you were here — that you lived, fought, fell, rose, and ultimately understood what the Relic was trying to teach you.

**It is your story, told by the one who watched it unfold.**

---

*When designing any Codex entry, return to this document. Read it aloud in the Relic's voice — distant at first, warm at the end. If the words do not sound like the Relic, rewrite them. If they explain too much, leave more to mystery. The Codex is not a wiki. It is a memory.*
