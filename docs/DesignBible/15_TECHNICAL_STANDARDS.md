# Duality — Game Design Bible
## 15 — Technical Standards

**Status:** Approved
**Dependencies:** 01_CORE_FRAMEWORK.md
**Purpose:** Define the engineering standards governing all Duality code — naming, structure, events, networking, performance, and code quality.
**Last Updated:** 2026-07-31

---

## 1. Project Structure

```
com.ember.duality/
├── Duality.java                 # Main mod class (registration only)
├── capability/                   # Player state (NBT-persisted)
├── balance/                      # Balance Gauge logic
├── relic/                        # Relic personality + dialogue
│   └── voice/                    # Voice framework (reusable)
├── item/                         # Custom items
├── client/
│   ├── hud/                      # HUD rendering (client-only)
│   └── particle/                 # Particle handlers (client-only)
├── network/                      # Packet definitions
├── mob/rarity/                   # Mob Rarity system
├── registry/                     # Items, sounds, creative tab, config
├── keybind/                      # Keybind definitions + handler
├── curios/                       # Curios integration
├── data/                         # Data generators
├── loot/                         # Global loot modifiers
└── state/                        # Shared enums
```

---

## 2. Naming Standards

| Element | Convention | Example |
|---|---|---|
| Classes | PascalCase | `BalanceManager` |
| Methods | camelCase | `getBalance()` |
| Constants | UPPER_SNAKE | `MAX_BALANCE` |
| Packages | lowercase, no underscores | `com.ember.duality.balance` |
| Events | `on` + past-tense verb | `onPlayerTick`, `onBossDefeated` |
| Packets | `Sync`/`Request` prefix | `SyncBalancePacket` |
| Config keys | `snake_case` | `balance_decay_per_second` |
| NBT keys | `camelCase` short | `bal`, `equipped`, `rDeath` |

---

## 3. Event-Driven Architecture

- Modules communicate through Forge events — never direct method calls across modules.
- Public hooks (like `RelicWhisper.onFirstEquip()`) are the exception for tightly-coupled systems.
- New events are registered in a shared event bus accessible to all gameplay systems.

---

## 4. Capability Standards

- One capability for all player state (`PlayerDualityData`).
- NBT keys are short (3–10 characters).
- Deserialization uses defaults for missing keys (backward compatibility).
- Server-authoritative — client reads from synced cache.

---

## 5. Networking

- Sync on interval (10–40 ticks) or on event — never per-tick.
- Packets are unicast (`PacketDistributor.PLAYER.with(() -> player)`).
- Visual effects packets carry no gameplay data.
- Packet encoding matches decoding exactly.

---

## 6. Performance

- No per-tick scanning of all entities.
- No per-tick object allocation.
- Particle limits enforced per tick.
- Config values cached at load time.

---

## 7. Error Handling

- Optional dependencies (Patchouli, voice packs) fail silently.
- Missing NBT keys use defaults.
- Missing assets degrade gracefully (placeholder textures, silent voice).
- Log warnings for recoverable errors, never crash.

---

*Good code is readable. Great code is boring. Boring code never surprises you at 3 AM.*
