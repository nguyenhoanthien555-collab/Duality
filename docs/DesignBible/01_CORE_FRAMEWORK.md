# Duality — Game Design Bible
## 01 — Core Framework & Architecture

**Version:** 1.0
**Status:** Foundation Document
**Classification:** Internal Architecture Document
**Last Revised:** 2026-07-31
**Depends On:** [00_GAME_VISION.md](00_GAME_VISION.md)

---

## Table of Contents

1. [Purpose](#1-purpose)
2. [Architecture Philosophy](#2-architecture-philosophy)
3. [High-Level System Architecture](#3-high-level-system-architecture)
4. [Module Responsibilities](#4-module-responsibilities)
5. [Event-Driven Architecture](#5-event-driven-architecture)
6. [Data Ownership](#6-data-ownership)
7. [Networking Philosophy](#7-networking-philosophy)
8. [Rendering Separation](#8-rendering-separation)
9. [API Philosophy](#9-api-philosophy)
10. [Future Expansion](#10-future-expansion)
11. [Performance Guidelines](#11-performance-guidelines)
12. [Dependency Rules](#12-dependency-rules)
13. [Error Handling Philosophy](#13-error-handling-philosophy)
14. [Coding Standards](#14-coding-standards)
15. [Acceptance Criteria](#15-acceptance-criteria)
16. [Final Statement](#16-final-statement)

---

## 1. Purpose

### 1.1 Role of This Document

This document defines the **technical architecture** of the Duality project. It is the second document in the Design Bible, subordinate only to [00_GAME_VISION.md](00_GAME_VISION.md).

While 00_GAME_VISION.md defines *what* Duality is and *why* it exists, this document defines *how* every system within it is organized, *how* systems communicate, *who* owns each piece of data, and *how* the project remains maintainable as it grows across months and years.

### 1.2 Authority

If any implementation, code review finding, or future design proposal contradicts the architectural decisions in this document, **this document takes priority** (subject only to 00_GAME_VISION.md). Architecture decisions made here may only be overturned by a formal revision to this document, with clear rationale recorded.

### 1.3 Why Architecture Matters

Duality is not a one-off mod. It is designed to grow. Future Relics, bosses, world events, voice packs, and dialogue systems will be added over time. Without a clear architecture:

- Adding a new Relic might require rewriting the Balance system.
- Adding a new boss might break existing encounter logic.
- Adding a new voice pack might require changes to the Relic personality system.
- The codebase would accumulate technical debt until modifications become prohibitively expensive.

A strong architecture ensures that **future expansion is additive, not invasive.**

---

## 2. Architecture Philosophy

### 2.1 Core Principles

Every architectural decision in Duality is guided by these principles:

| Principle | Definition |
|---|---|
| **Modularity** | Every gameplay system lives in its own package. Modules know about each other only through well-defined interfaces. |
| **Single Responsibility** | Each module has exactly one job. If a module handles both gameplay logic and rendering, it must be split. |
| **Event-Driven** | Modules communicate through events, never through direct method calls to internal implementation details. |
| **Composition over Inheritance** | Shared behavior is achieved through composed components, not deep inheritance hierarchies. |
| **Data-Driven** | Behavior is driven by data (configs, JSON definitions, capability state) rather than hardcoded logic where possible. |
| **Low Coupling** | Changing one module should not require changes to unrelated modules. |
| **High Cohesion** | Everything within a module belongs together. Related data and behavior live side by side. |
| **Future Expandability** | Every system is designed with the assumption that more instances will be added (more Relics, more bosses, more tiers). |
| **Maintainability over Shortcuts** | A solution that takes 30 minutes longer to implement but remains maintainable for 3 years is always preferred. |
| **Performance-Aware** | Design with multiplayer in mind. Avoid per-tick operations where event-driven alternatives exist. Cache expensive calculations. |

### 2.2 The Modularity Contract

Every module in Duality must satisfy these three questions:

1. **Can I explain what this module does in one sentence?** If you cannot, the module does too much.
2. **Can I replace this module's internals without changing any other module?** If you cannot, coupling is too tight.
3. **Can a new developer understand this module by reading its public interface and one page of documentation?** If they cannot, the module is too complex.

---

## 3. High-Level System Architecture

### 3.1 System Overview

Duality is organized into **fifteen major modules** arranged in a layered architecture. Upper layers depend on lower layers. Lower layers never depend on upper layers.

```
┌─────────────────────────────────────────────────────────┐
│                   PRESENTATION LAYER                     │
│  HUD System    │  Particle System  │  Screen Effects    │
│  Client Cache  │  Sound Playback   │  Keybind Handler   │
└─────────────────────────────────────────────────────────┘
                           │
                           ▼
┌─────────────────────────────────────────────────────────┐
│                   GAMEPLAY LAYER                         │
│  Balance System│  Relic Framework │  Boss Framework     │
│  Threat System │  Encounter Sys   │  Loot Framework     │
│  Dialogue Eng. │  Voice Manager   │  World Events       │
└─────────────────────────────────────────────────────────┘
                           │
                           ▼
┌─────────────────────────────────────────────────────────┐
│                   SHARED API LAYER                       │
│  Player Data API│  Relic Profile API│  Event Bus API    │
│  Balance API   │  Voice Profile API │  Config API       │
│  Dialogue DB   │  Rarity API        │  Persistence API  │
└─────────────────────────────────────────────────────────┘
                           │
                           ▼
┌─────────────────────────────────────────────────────────┐
│                   CORE FRAMEWORK LAYER                   │
│  Network Channel│  Capability Sys  │  Config System     │
│  Event Bus      │  Sound Registry  │  Item Registry     │
│  NBT Persistence│  Mod Lifecycle   │  Keybind Registry  │
└─────────────────────────────────────────────────────────┘
```

### 3.2 Module Catalog

| Layer | Module | One-Line Responsibility |
|---|---|---|
| Core | **Network Channel** | Manages all client↔server packet communication. |
| Core | **Capability System** | Attaches persistent per-player data that survives death, dimension change, and relog. |
| Core | **Config System** | Exposes all tunable values through Forge's configuration framework. |
| Core | **Sound Registry** | Registers all sound events; sounds.json defines actual audio files. |
| Core | **Item Registry** | Registers all items and manages the Creative Mode tab. |
| Core | **Keybind Registry** | Registers all custom keybindings (Switch State, Equinox Slash). |
| Shared | **Player Data API** | Interface defining all persistent player state. Single source of truth for the player's duality data. |
| Shared | **Balance API** | Interface for reading and modifying the Balance Gauge. Enums for zones and thresholds. |
| Shared | **Relic Profile API** | Interface defining a Relic's identity: name, voice profile, dialogue database, mechanics. |
| Shared | **Voice Profile API** | Interface for voice configuration: sound events, priorities, cooldowns, categories. |
| Shared | **Dialogue Database** | Static data store: all dialogue lines organized by trigger type. Separated from playback logic. |
| Shared | **Rarity API** | Enum and calculator for the 6-tier Mob Rarity system. |
| Shared | **Event Bus API** | Definitions for all custom events (BalanceChanged, ThreatChanged, BossDefeated, etc.). |
| Gameplay | **Balance System** | Manages the -100 to +100 Balance Gauge: drift, overload, Perfect Balance, Balance Break, Equinox Slash. |
| Gameplay | **Relic Framework** | Manages the player's relationship with a Relic: equipment, state switching, passives. |
| Gameplay | **Dialogue Engine** | Detects gameplay events and decides when the Relic should speak. Delegates playback to Voice Manager. |
| Gameplay | **Voice Manager** | Handles voice playback: priority queue, per-category cooldowns, sound triggering, subtitle display. |
| Gameplay | **Boss Framework** | Detects boss encounters, tracks victories, scales difficulty. Future: adaptive AI. |
| Gameplay | **Encounter System** | Manages combat state detection, threat assessment, and encounter lifecycle. |
| Gameplay | **Threat System** | Tracks accumulated threat/danger level; influences world events and boss behavior. |
| Gameplay | **Loot Framework** | Global loot modifiers injecting Duality items into vanilla chest tables. |
| Gameplay | **Element Charm Framework** | Physical itemization model (`ElementCharmItem`): 2 active slots (`G` & `H`), 14 reaction executors, Anemo wind swirl mechanics. |
| Gameplay | **World Events** | Environmental triggers: first sunrise, first thunderstorm, dimension entry, long exploration. |
| Presentation | **HUD System** | Renders Balance Gauge, state icon, corruption percentage, Smite dots, Eclipse Blade marks. |
| Presentation | **Particle System** | Client-side particle spawning based on gameplay state (overload, perfect balance, break). |
| Presentation | **Screen Effects** | Full-screen overlays: Balance Break flash, overload bloom, screen shake. |
| Presentation | **Client Cache** | Holds client-side copies of server-authoritative data for HUD rendering. |

---

## 4. Module Responsibilities

### 4.1 Responsibility Boundaries

Each module's contract defines not only what it *does*, but what it *must never do.*

#### Balance System

| Aspect | Rule |
|---|---|
| **Owns** | Balance value calculation, zone determination, overload state, Balance Break timer, Equinox Slash damage |
| **Reads** | Player state (Holy/Unholy), combat timestamps, config values |
| **Writes** | Balance value, Balance Break timer, Equinox cooldown, attribute modifiers for buffs/debuffs |
| **Must never** | Directly render HUD elements, play sounds, spawn particles, or send network packets for visuals |
| **Must never** | Access Relic dialogue, voice playback, boss logic, or loot tables |
| **Must never** | Modify corruption, health, or any non-balance player state |

#### Relic Framework

| Aspect | Rule |
|---|---|
| **Owns** | Relic equipment state, Holy/Unholy state, corruption value, Divine Smite tracking |
| **Reads** | Player input (state switch keybind), combat events |
| **Writes** | Player capability fields (relic equipped, active state, corruption, holy hit count) |
| **Must never** | Directly render HUD elements (delegates to HUD System) |
| **Must never** | Calculate balance values (delegates to Balance System) |
| **Must never** | Manage dialogue or voice (delegates to Dialogue Engine) |

#### Dialogue Engine (RelicWhisper)

| Aspect | Rule |
|---|---|
| **Owns** | Trigger detection, dialogue selection, cooldown enforcement |
| **Reads** | Gameplay events (death, kill, boss, explore, affinity), player memory fields |
| **Writes** | Nothing persistent — delegates all playback to Voice Manager |
| **Must never** | Play sounds or render text directly |
| **Must never** | Modify gameplay state (balance, corruption, health) |
| **Must never** | Access rendering systems |

#### Voice Manager

| Aspect | Rule |
|---|---|
| **Owns** | Voice priority queue, per-category cooldowns, sound playback, subtitle dispatch |
| **Reads** | Voice requests from Dialogue Engine, Voice Registry for event definitions |
| **Writes** | Cooldown timestamps, active voice state, queue contents |
| **Must never** | Determine *when* the Relic should speak (that is the Dialogue Engine's job) |
| **Must never** | Modify gameplay state |
| **Must never** | Directly access Minecraft's sound engine (uses shared Sound Registry) |

#### HUD System

| Aspect | Rule |
|---|---|
| **Owns** | All on-screen rendering: Balance Gauge, state icon, corruption, dots, marks, action bar text |
| **Reads** | Client cache (snapshots of server state), player capability |
| **Writes** | Nothing — purely read-only rendering |
| **Must never** | Modify gameplay state |
| **Must never** | Send network packets |
| **Must never** | Contain any server-side logic |

### 4.2 The Boundary Rule

If a module needs functionality from another module, it must go through that module's **public API.** Internal implementation details are never accessed across module boundaries. If a public API does not exist for a needed operation, the correct response is to add one to the owning module — never to bypass the boundary.

---

## 5. Event-Driven Architecture

### 5.1 The Event Contract

Systems in Duality do **not** directly call each other's internal methods. Instead, they communicate through **events.**

An event is a signal that something meaningful happened in the game world. Any system may listen for any event. No system may assume which listeners exist or in what order they will fire.

### 5.2 Core Events

| Event | Fired When | Typical Listeners |
|---|---|---|
| **Relic Equipped** | A player places a Relic in the Curios slot | Relic Framework initializes state; Dialogue Engine fires first-contact dialogue; HUD begins rendering |
| **Relic Unequipped** | A Relic is removed (currently impossible for Duality, but future Relics may allow it) | Relic Framework resets state; Balance System zeros gauge; HUD hides |
| **State Switched** | Player changes between Holy and Unholy | Balance System applies switch delta; Dialogue Engine checks for switch-related triggers |
| **Balance Changed** | Balance value crosses a significant threshold (±90, ±10, 0) | HUD updates bar; Particle System spawns zone-appropriate effects; Threat System recalculates; Dialogue Engine fires overload/perfect-balance triggers |
| **Perfect Balance Entered** | Balance enters -10 to +10 range | Dialogue Engine fires first/repeat perfect-balance dialogue; Balance System starts timer toward Balance Break |
| **Perfect Balance Left** | Balance leaves -10 to +10 range | Balance System resets timer (unless in Break state); buffs removed |
| **Overload Entered** | Balance reaches ±90 | Dialogue Engine fires overload warning; Particle System begins overload particles; Sound System begins pulse |
| **Balance Break Triggered** | 8 seconds of Perfect Balance in combat achieved | Dialogue Engine fires break dialogue; Screen Effects flash; Particle System bursts; Equinox Slash unlocked |
| **Equinox Slash Released** | Player presses R during Balance Break | Balance System executes AoE damage and resets gauge; Dialogue Engine fires slash dialogue; Sound System plays slash sound |
| **Player Died** | Any death of a Relic-bearing player | Dialogue Engine queues death whisper for respawn; memory counters increment |
| **Player Respawned** | Player reappears after death | Dialogue Engine delivers queued death whisper; Balance System syncs state |
| **Boss Encountered** | Player attacks a boss entity for the first time that fight | Dialogue Engine fires encounter dialogue; Threat System escalates |
| **Boss Defeated** | Player kills a boss entity | Dialogue Engine fires victory dialogue; memory counters increment; Affinity recalculated; World Events may trigger |
| **Kill Streak** | Player achieves rapid consecutive kills | Dialogue Engine fires streak dialogue |
| **Affinity Milestone** | Affinity reaches 25%, 50%, 75%, or 100% | Dialogue Engine fires milestone dialogue; Relic Framework may unlock cosmetic or mechanical changes |
| **Dimension Changed** | Player travels to Nether, End, or returns to Overworld | Dialogue Engine fires dimension dialogue (first time only); World Events may trigger |
| **World Event** | First sunrise, first thunderstorm, long exploration | Dialogue Engine fires environmental dialogue |

### 5.3 Why Events Scale

Event-driven architecture ensures that adding a new system never requires modifying existing ones. A new boss mod can listen for `Boss Encountered` and `Boss Defeated` without changing a single line in the Dialogue Engine or Balance System. A new visual effect can listen for `Balance Changed` and react without the Balance System knowing it exists.

This is the single most important architectural decision in Duality. It enables all future expansion.

---

## 6. Data Ownership

### 6.1 The Ownership Rule

**Every piece of data has exactly one owner.** No data is ever written by two different modules. If two modules need the same data, one owns it and the other reads it through a public getter.

### 6.2 Ownership Map

| Data Category | Owner | Storage Mechanism | Authority |
|---|---|---|---|
| **Player Duality State** (relic equipped, active state, corruption, holy hits) | Relic Framework | Player Capability (NBT) | Server |
| **Balance Gauge** (balance value, break timer, break active, cooldown) | Balance System | Player Capability (NBT) | Server |
| **Relic Memory** (death count, boss kills, total kills, perfect/break counts) | Dialogue Engine | Player Capability (NBT) | Server |
| **Affinity** (0-100) | Dialogue Engine | Calculated from memory fields | Server |
| **Dialogue Cooldowns** (last whisper time, per-category timestamps) | Voice Manager | In-memory Map (not persisted) | Server |
| **Voice Queue** (pending voice requests) | Voice Manager | In-memory Deque (not persisted) | Server |
| **Mob Rarity** (tier, souls) | Mob Rarity System | Entity PersistentData (NBT) | Server |
| **Eclipse Blade Marks** | Eclipse Blade Item | In-memory Map (not persisted) | Server |
| **World Event Flags** (seen sunrise, seen Nether, seen End, etc.) | Dialogue Engine | In-memory Set (not persisted) | Server |
| **HUD State** (displayed balance, display alpha, smooth values) | HUD System | Client Cache (static fields) | Client |
| **Voice Sound Events** (11 sound IDs → sounds.json entries) | Sound Registry | DeferredRegister + sounds.json | Shared (defined at load, read-only at runtime) |
| **Dialogue Lines** (~200 strings across 33 triggers) | Dialogue Database | Static final Map (immutable) | Shared (defined at compile time) |
| **Config Values** (33 tunable numbers + booleans) | Config System | ForgeConfigSpec | Server (synced to client on join) |

### 6.3 Data Duplication is Forbidden

The same piece of data must never be stored in two places with independent write access. Client caches are read-only snapshots of server state — they do not represent independent authority. If the server and client disagree, the server is always correct.

---

## 7. Networking Philosophy

### 7.1 Server Authority

All gameplay-altering state is **server-authoritative.** The client may predict visual effects and HUD updates for responsiveness, but the server's version of balance, state, health, corruption, and all other mechanical values is the single source of truth.

### 7.2 Sync Strategy

| Data | Sync Trigger | Frequency |
|---|---|---|
| Duality state (equipped, active state) | On login, on equip, on unequip, on state switch | On-demand |
| Corruption + holy hits | Every 40 ticks + on every hit | ~2/sec + on-demand |
| Balance gauge | Every 10 ticks during combat, every 40 ticks idle, on threshold crossing | Variable |
| Blade marks | On mark application, on burst | On-demand |
| Balance Break effect | On break trigger | On-demand |
| Relic whisper | On dialogue trigger | On-demand (~1 per 20-90 seconds) |

### 7.3 Anti-Spam Design

- Sync packets should carry **only the data that changed.**
- No "full state dump" packets except on login and respawn.
- Per-tick sync is never used — all sync is either interval-based or event-driven.
- Visual effects (particles, screen flashes) are triggered by small event packets, not by continuous streaming.

### 7.4 Visual vs. Gameplay Separation

A packet that triggers a screen flash contains **no gameplay data.** It says "play this effect." It does not modify balance, health, or any mechanical state. This separation ensures that visual bugs cannot corrupt gameplay, and gameplay bugs cannot spam visual effects.

---

## 8. Rendering Separation

### 8.1 The Wall

Gameplay logic must **never** directly render anything. No `RenderSystem` calls inside gameplay modules. No particle spawning inside Balance System. No GUI drawing inside Dialogue Engine.

### 8.2 How It Works

1. Gameplay system detects an event (e.g., Balance Break triggered).
2. Gameplay system updates server state (balance, break active flag).
3. Network sync sends the state change to the client.
4. Client-side HUD and Particle systems read the updated client cache.
5. Client systems render independently, using only the cached state.

### 8.3 Client Systems

| System | Renders | Triggered By |
|---|---|---|
| Balance Gauge HUD | Bar, glow, labels, number | Client cache: balance + zone + break state |
| Duality HUD Overlay | State icon, corruption %, Smite dots | Client cache: state + corruption + holy hits |
| Eclipse Blade HUD | Mark symbols, READY indicator | Client cache: blade marks |
| Particle Handler | Overload particles, perfect sparkles, break burst | Client cache: balance zone + break state |
| Screen Effects | Break flash, overload bloom | Client cache: break effect alpha |
| Sound Playback | Voice sounds, pulse, ambient | Server → client sound event packets |

---

## 9. API Philosophy

### 9.1 Public APIs Over Internal Access

Future systems and Relics must interact with Duality through **stable public APIs** — never by accessing internal implementation classes directly.

| API | Provides Access To |
|---|---|
| `PlayerDualityData` interface | All player state (balance, corruption, state, memory) |
| `BalanceZone` enum | Zone classification from balance value |
| `VoiceManager.request()` | Triggering a relic voice line |
| `VoiceRegistry.get()` | Looking up voice event definitions |
| `VoiceProfile` | Creating relic-specific voice configurations |
| `DialogueDB.Trigger` enum | All available dialogue triggers |
| `MobRarity` enum | Rarity tier lookup and rolling |
| `ModNetwork.syncBalance()` | Triggering a balance sync to client |
| `DualityConfig` | Reading all config values |

### 9.2 Internal Implementation Freedom

Anything behind a public API may be refactored, rewritten, or replaced without affecting consumers. The `BalanceManager` internals can be completely reorganized as long as `PlayerDualityData.getBalance()` and `BalanceZone.fromValue()` continue to work identically.

### 9.3 The API Stability Guarantee

Public API methods (interface methods, enum values, static factory methods) should be considered **stable.** Deprecation is preferred over removal. Breaking changes to public APIs require a Design Bible revision.

---

## 10. Future Expansion

### 10.1 The Expansion Promise

Duality's architecture guarantees that the following expansions require **zero modifications to existing core systems:**

#### Adding a New Relic

1. Create a new `DialogueDB` with the Relic's dialogue lines.
2. Create a new `VoiceProfile` with the Relic's sound set.
3. Register voice events in `VoiceRegistry`.
4. Create event handlers that call `VoiceManager.request()` with the new profile.
5. Add items, recipes, and guide book entries.
6. **Existing systems (Balance, Voice Manager, Relic Framework) remain untouched.**

#### Adding a New Boss

1. Define boss entity and AI behavior.
2. Listen for `Boss Encountered` and `Boss Defeated` events if custom logic is needed.
3. Add dialogue triggers to `DialogueDB` for the new boss.
4. Add voice events to `VoiceRegistry`.
5. **The Encounter System and Dialogue Engine require no changes.**

#### Adding a New Voice Pack

1. Create `.ogg` files for each voice event.
2. Place them in the appropriate `assets/` directory.
3. Optionally create a new `VoiceProfile` if the pack needs different volume/cooldown settings.
4. **No Java code changes. No `sounds.json` changes (if using the same event IDs).**

#### Adding a New World Event

1. Detect the event condition in a new event handler.
2. Call `VoiceManager.request()` with the appropriate dialogue trigger.
3. Add dialogue lines to `DialogueDB`.
4. **No other systems need changes.**

#### Adding a New Threat Tier

1. Add a new entry to the `MobRarity` enum.
2. Adjust the weight calculations.
3. Add visual effects for the new tier.
4. **The Rarity API automatically includes the new tier.**

### 10.2 The Anti-Pattern

The following must **never** happen during future expansion:

- *"To add this Relic, I had to add an if-statement to BalanceManager."*
- *"To add this boss, I had to modify the Dialogue Engine."*
- *"To add this voice pack, I had to change VoiceRegistry."*
- *"To add this HUD element, I had to modify the Balance System."*

If any of these occur, the architecture has failed and must be corrected before expansion continues.

---

## 11. Performance Guidelines

### 11.1 Tick Budget

Duality runs inside Minecraft's game loop. Every tick, dozens of systems execute. Duality must be a good citizen.

| Guideline | Rationale |
|---|---|
| **No per-tick scanning of all entities.** | Use event handlers: `LivingDeathEvent`, `LivingHurtEvent`, etc. |
| **No per-tick iteration over all loaded chunks or players.** | Operate only on the relevant player via the capability system. |
| **No per-tick object allocation.** | Reuse `Vec3`, `AABB`, and particle position calculations where possible. |
| **No per-tick network sync.** | Sync on interval (10-40 ticks) or on event, never on every tick. |
| **No per-tick particle spawning on the server.** | Server spawns particles only on significant events; ambient particles are client-side. |
| **No per-tick string building or regex.** | Dialogue lines are pre-built. Affinity calculation uses simple integer math. |

### 11.2 Caching

Expensive operations should be cached:

| Operation | Cache Strategy |
|---|---|
| `data.getBalanceZone()` | Default method on interface; recomputed only when balance changes |
| Affinity calculation | Recalculated only when memory fields change (kill, boss kill, perfect, break) |
| Sound lookups | `VoiceRegistry` uses an `EnumMap` — O(1) lookup |
| Dialogue lines | Stored in static final `Map<Trigger, List<String>>` — never rebuilt |

### 11.3 Multiplayer Awareness

Duality must function correctly with multiple players on a server:

- Per-player state is stored in capabilities attached to each `ServerPlayer` entity.
- Network packets are sent via `PacketDistributor.PLAYER.with(() -> player)` — unicast, never broadcast.
- Voice playback, dialogue, and HUD are all per-player.
- Global notifications (Legendary/Godlike spawns) use range-limited broadcast.

---

## 12. Dependency Rules

### 12.1 The Dependency Hierarchy

```
                    ┌──────────────────┐
                    │   CONFIG SYSTEM   │  (read by all layers)
                    └──────────────────┘

    ┌───────────────────────────────────────────────────┐
    │                 CORE FRAMEWORK                     │
    │  Network │ Capability │ Items │ Sounds │ Keybinds  │
    └───────────────────────────────────────────────────┘
                           ▲
    ┌───────────────────────────────────────────────────┐
    │                 SHARED API LAYER                   │
    │  PlayerData │ BalanceAPI │ VoiceAPI │ RarityAPI    │
    └───────────────────────────────────────────────────┘
                           ▲
    ┌───────────────────────────────────────────────────┐
    │                 GAMEPLAY LAYER                     │
    │  BalanceMgr │ RelicWhisper │ VoiceMgr │ BossMgr    │
    └───────────────────────────────────────────────────┘
                           ▲
    ┌───────────────────────────────────────────────────┐
    │                PRESENTATION LAYER                  │
    │  HUD │ Particles │ ScreenFX │ ClientCache          │
    └───────────────────────────────────────────────────┘
```

### 12.2 Allowed Dependencies

| Layer | May Depend On |
|---|---|
| **Presentation** | Shared API (to read state), Core (to register overlays) |
| **Gameplay** | Shared API (to read/write state), Core (to send packets, play sounds) |
| **Shared API** | Core (to define capabilities, registries) |
| **Core** | Forge/Minecraft APIs only. Never depends on Gameplay or Presentation. |
| **Config** | Nothing. Standalone. Read by all layers. |

### 12.3 Forbidden Dependencies

- **Gameplay must never depend on Presentation.** BalanceManager does not know HUD exists.
- **Core must never depend on Gameplay or Shared API.** The network channel does not know what balance is.
- **Presentation modules must never depend on each other.** The Balance HUD does not import from the Particle Handler.
- **No circular dependencies.** If module A imports from module B, module B must never import from module A.

---

## 13. Error Handling Philosophy

### 13.1 Fail Gracefully

Duality depends on optional systems (Patchouli for the guide book, future voice packs for audio). These dependencies may be absent. Duality must never crash because optional content is missing.

| Scenario | Behavior |
|---|---|
| Patchouli not installed | Guide book item is not given; Creative tab skips the book entry. No error, no crash. |
| Voice `.ogg` files not present | Sound fallback plays (vanilla note/amethyst sounds). Dialogue text still appears. No error, no crash. |
| Curios not installed | Mod fails to load with a clear error message at startup. (Curios is required.) |
| Corrupted NBT data | Deserialization uses defaults for missing or malformed keys. No crash. Logs a warning. |
| Missing dialogue line | `DialogueDB.getRandom()` returns null; Voice Manager silently skips. No error, no crash. |
| Missing sound event | `playSound()` with an unregistered sound does nothing. Vanilla handles this gracefully. |
| Missing config value | Config system provides defaults. No crash. |
| Missing texture | Minecraft renders the missing-texture placeholder (purple/black checkerboard). Ugly but not crashing. |

### 13.2 The Silent Degradation Principle

When optional content is absent, Duality should degrade silently. The player should not see error messages, stack traces, or corrupted state. They should simply experience a slightly less rich version of the mod, with everything else functioning normally.

---

## 14. Coding Standards

### 14.1 High-Level Standards

These standards apply to all Duality code, present and future.

| Standard | Meaning |
|---|---|
| **Readable** | Code should read like prose. Names should be self-documenting. A developer who has never seen the code should understand what a method does by reading its signature and its first three lines. |
| **Documented** | Every public class and interface has a one-line JavaDoc explaining its responsibility. Every public method on a shared API has a one-line JavaDoc explaining what it does. Internal implementations may have brief comments for non-obvious logic. |
| **Reusable** | Logic that might be needed by multiple systems is extracted to the Shared API layer. Copy-pasting code between modules is forbidden. |
| **Predictable** | Methods with the same name should follow the same pattern. `getX()` always returns a value without side effects. `setX()` always modifies state and nothing else. `onX()` always handles an event. |
| **Testable** | Gameplay logic should be separated from Minecraft-specific APIs where practical. Balance calculations, zone determinations, and affinity math should be pure functions testable without a running game. |
| **No Magic Numbers** | Every numeric literal must be either a named constant or a config value. `240` is unacceptable; `BALANCE_BREAK_REQUIRED_TICKS` is required. |
| **No Duplicated Logic** | If the same logic appears in two places, it must be extracted. The `applyModifier` / `removeModifier` pattern used in both `DualityCapability` and `BalanceManager` is the canonical example of something that should live in a shared utility. |
| **No Hidden Dependencies** | If a class needs another class to function, that dependency must be explicit — either passed in the constructor, injected, or accessed through a well-documented static API. Implicit dependencies on global state are forbidden. |

---

## 15. Acceptance Criteria

### 15.1 The Architecture Health Checklist

A healthy Duality architecture is one where every item on this checklist is true:

- [ ] A new Relic can be added by creating a DialogueDB, VoiceProfile, items, and recipes — **no existing Java files modified.**
- [ ] A new boss plugs into the existing encounter system by being tagged as a boss — **no Encounter System changes.**
- [ ] A new voice pack replaces `.ogg` files and updates `sounds.json` — **no Java changes.**
- [ ] A new world event is detected in a new event handler that calls `VoiceManager.request()` — **no Voice Manager changes.**
- [ ] A new HUD element renders by reading the Client Cache — **no gameplay system changes.**
- [ ] A new particle effect spawns by listening to an event — **no gameplay system changes.**
- [ ] The Balance System can be completely rewritten internally as long as `PlayerDualityData.getBalance()` and `BalanceZone.fromValue()` behave identically.
- [ ] The Voice Manager can be refactored internally as long as `VoiceManager.request(player, trigger)` behaves identically.
- [ ] Removing Patchouli causes zero crashes and zero error messages visible to the player.
- [ ] Removing voice `.ogg` files causes zero crashes and zero error messages visible to the player.
- [ ] Adding a new config value requires adding it only to `DualityConfig` — **no other files.**
- [ ] Adding a new dialogue trigger requires adding it to `DialogueDB.Trigger`, adding lines to `DialogueDB`, and registering a `VoiceEvent` — **three locations, all in the Shared/API layer.**

### 15.2 The Litmus Test

**"Can a developer who has never seen the Duality codebase add a new Relic in under four hours, touching only Shared API and asset files?"**

If the answer is no, the architecture needs improvement. The goal is that future content creators should spend their time on creative work (dialogue, sounds, textures, mechanics) rather than reverse-engineering how existing systems are wired together.

---

## 16. Final Statement

This document defines the skeleton of Duality. Individual mechanics — the Balance Gauge, the Relic's voice, the Eclipse Blade — are the flesh. They will grow, change, and evolve over time. The skeleton must remain stable.

A new developer joining the project two years from now should be able to read this document, open the codebase, and immediately understand where everything lives, how systems communicate, and where to add their new feature without breaking anything that came before.

The framework is not the product. The framework is what makes the product possible. It exists to protect the vision defined in 00_GAME_VISION.md — ensuring that Duality can grow for years, across multiple Relics, bosses, and expansions, without collapsing under its own weight.

**The framework outlives any single feature. Build accordingly.**

---

*This document should be reviewed and revised whenever a new major system is added to Duality. If an addition required changes that violated the rules in this document, the architecture must be corrected before the addition is considered complete.*
