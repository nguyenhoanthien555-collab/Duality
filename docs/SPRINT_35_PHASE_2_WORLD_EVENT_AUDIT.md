# Sprint 35 Phase 2 — World Event Engine Audit

**Status:** Audit Complete — defects identified, repairs pending
**Date:** 2026-08-05
**Method:** Read-only inspection of full architecture, dual system discovery, NPE confirmation, orphaned code identification

---

## 1. Verdict

**Two independent systems coexist. One is active but leaking, one is dead — and on a dedicated server neither loads any content at all.**

| Layer | New Profile System | Old Runtime System |
|---|---|---|
| Architecture | Working | **Orphaned** |
| **Content loading** | **BROKEN on dedicated server** (§3.3) | Static init only |
| Lifecycle management | Working | **Never ticks** (§3.2) |
| State machine | Working | Simple boolean |
| Event firing | Working | N/A |
| Periodic triggers | Working | Unreachable |
| Reactive triggers | **PARTIAL** — presence never starts (§3.4) | N/A |
| Wave spawning | Working, **unguarded cast** (§3.6) | Never runs |
| **Cleanup** | **BROKEN** — NPE on terminate (§3.1) | N/A |
| Rewards | Working | Hardcoded |
| Networking | Working (via events) | Hardcoded |
| Registry reload | **BROKEN** — wipes code-registered events (§3.5) | **BROKEN** — same |
| Commands | Working | Working until first `/reload` |
| Logging | Working | Present |

**Severity roll-up:** 5 CRITICAL, 1 HIGH, 2 MEDIUM, 5 LOW.

The profile-based system (`WorldEventManager` + `WorldEventProfile` + `WorldEventAPI`) is well-architected — the state machine, trigger evaluation, wave pacing, boss guard, retention sweep and reward wiring are all correct. What breaks it is a small number of independent faults at the edges: a null-key removal that throws on terminate, one handler that forgets to start what it created, and a dist annotation that stops content loading entirely on a dedicated server.

The runtime system (`DualityWorldEvent` + 4 implementations) is fully implemented but **completely unreachable** — no server tick subscriber exists, so `tickActiveEvents` is never called, and after the first `/reload` its registry is empty as well.

**Answering the Phase 2 question directly:** the engine is not fully broken and not merely cosmetically broken. It is *structurally sound with three critical breaks in the plumbing around it*.

---

## 2. Architecture — Dual System Discovery

### 2.1 New Profile-Based System (Active)

**Components:**
- `WorldEventManager` (535 lines) — lifecycle state machine, auto-wiring, periodic triggers, wave spawning, cleanup
- `WorldEventAPI` (118 lines) — public facade, all external access
- `WorldEventProfile` (147 lines) — immutable static definitions with WaveConfig/VfxRefs/SoundRefs/UiHints
- `WorldEventContext` (95 lines) — immutable runtime context with Builder
- `WorldEventState` (37 lines) — enum: INACTIVE / PREPARING / ACTIVE / ENDING / FINISHED / FAILED
- `WorldEventEvents` (62 lines) — Created / Started / Ended / StateChanged Forge events
- `WorldEventRegistry.PROFILES` — ConcurrentHashMap<ResourceLocation, WorldEventProfile>
- `ContentLoader.loadWorldEvent()` — parses JSON, builds profiles, registers

**Content:** 6 JSON files loaded via `ContentReloadListener`:
- `presence_surge.json` — reactive, EPIC, 1200 ticks
- `encounter_eruption.json` — reactive, LEGENDARY, 2400 ticks
- `godlike_arrival.json` — reactive, GODLIKE, 6000 ticks
- `blood_moon.json` — periodic, LEGENDARY, 4800 ticks, 6 zombie waves
- `skeletal_siege.json` — periodic, LEGENDARY, 7200 ticks, 10 skeleton waves
- `echo_storm.json` — periodic, GODLIKE, 3600 ticks, 4 enderman waves

**Lifecycle:**
1. Reactive triggers auto-wire to `PresenceEvents.Created`, `EncounterEvents.Started`, `ThreatEvents.Assigned`
2. Periodic triggers evaluate every server tick via `evaluatePeriodicTriggers()` — interval + chance rolls
3. `create()` → PREPARING, fires `WorldEventEvents.Created`
4. `start()` → ACTIVE, fires `Started` + `StateChanged`
5. Duration expires or `beginEnding()` → ENDING → `terminate()` with FINISHED
6. `abort()` → FAILED
7. Terminal events retained 200 ticks (10 seconds), then cleaned up

**Event consumers (all `@Mod.EventBusSubscriber`, all wired):**
- `ClientEventRouter.onWorldEventStarted/Ended` — calls `InvasionBannerRenderer`
- `VFXManager.onWorldEventStarted/Ended` — sky/environment particles
- `SoundManager.onWorldEventStarted/Ended` — world ambience
- `UIManager.onWorldEventStarted` — world event toast/banner
- `CodexManager.onWorldEventStarted/Ended` — Chronicle logging (debug only, not implemented)

**Networking:** Events carry full `WorldEventContext` to all subscribers; each system pulls what it needs. No dedicated packet — consumers are server-side managers that dispatch client-side rendering via their own channels (VFX/Sound/UI all have client routers).

**Commands:** `/duality event list/start/stop` — operates on both systems independently.

**Verdict:** Fully operational except for NPE at lines 165-166.

---

### 2.2 Old Runtime System (Orphaned)

**Components:**
- `DualityWorldEvent` (53 lines) — abstract base with `start/tick/stop` lifecycle, simple `boolean active` flag
- `BloodMoonEvent` (79 lines) — 7200-tick event, empowers mobs, particles, codex unlock
- `EclipseEvent` (59 lines) — 7200-tick event, smoke particles
- `HolyRainEvent` (80 lines) — 6000-tick event, heals players, smites undead
- `CorruptionStormEvent` (78 lines) — 6000-tick event, weakens players, buffs mobs
- `WorldEventRegistry.RUNTIME_EVENTS` — ConcurrentHashMap<String, DualityWorldEvent>
- `WorldEventRegistry.tickActiveEvents(ServerLevel)` — iterates `RUNTIME_EVENTS`, calls `tick()` on active events
- `WorldEventRegistry.triggerEvent(String, ServerLevel)` — calls `start()` on matching event

**Content:** 4 hardcoded implementations registered in `WorldEventRegistry` static initializer.

**Lifecycle:**
1. Static init → all 4 registered in `RUNTIME_EVENTS`
2. `triggerEvent(id, level)` → calls `event.start(level)`
3. `tickActiveEvents(level)` → calls `event.tick(level)` on active events
4. Duration expires → `tick()` calls `stop(level)` internally

**Problem:** `tickActiveEvents` has **zero callers**. No `@SubscribeEvent` for `ServerTickEvent` exists anywhere. The old system was designed to be ticked but is not wired to any tick source.

**Commands still work:** `/duality event start blood_moon` calls `WorldEventRegistry.triggerEvent("blood_moon", level)`, which calls `start()` successfully. The event becomes active. But without `tickActiveEvents` being called every server tick, the event never advances — particles, mob effects, and duration countdown never happen. It stays frozen at `ticksRemaining = 7200` forever.

**Collision with new system:** `blood_moon.json` exists in content. The new system loads it as a profile. Both systems have a "blood_moon" but they are completely independent — the JSON one is a `WorldEventProfile` in `PROFILES`, the hardcoded one is a `BloodMoonEvent` in `RUNTIME_EVENTS`. Commands try both.

**Assessment:** Fully implemented, never deployed. Either a work-in-progress replaced by the profile system, or the tick wiring was accidentally removed during a refactor.

---

## 3. Confirmed Defects

### 3.1 NPE — encounterEvents.remove(null) / presenceEvents.remove(null)

**File:** `WorldEventManager.java:165-166`

```java
private static void terminate(ActiveWorldEvent awe, WorldEventState terminalState) {
    WorldEventState old = awe.state;
    awe.state = terminalState;
    WorldEventContext ctx = awe.context;
    UUID id = ctx.getEventId();

    encounterEvents.remove(ctx.getEncounterId());  // NPE if null
    presenceEvents.remove(ctx.getPresenceId());    // NPE if null
    terminalTimestamps.put(id, System.currentTimeMillis());
    // ...
}
```

**Root cause:** `WorldEventContext.getEncounterId()` and `getPresenceId()` can be `null` (nullable per Builder defaults, lines 72-73 of `WorldEventContext.java`). `ConcurrentHashMap.remove(null)` throws `NullPointerException`.

**Blast radius:** Every world event that terminates **without** an encounter or presence ID — which is **all 3 periodic events** (`blood_moon`, `skeletal_siege`, `echo_storm`) and the `godlike_arrival` reactive event (triggered by `ThreatEvents.Assigned`, no encounter/presence).

**Trigger path:**
1. Periodic event fires → `create()` with null encounter/presence → stored in `events`
2. Duration expires → `onServerTick` calls `beginEnding()` → `terminate()`
3. Lines 165-166 attempt `remove(null)` → NPE
4. Server logs exception, event state corrupts, cleanup never completes

**Why it hasn't crashed yet:** Periodic events have not triggered in testing. The 3 reactive events that **do** have encounter/presence IDs (`presence_surge`, `encounter_eruption`) would succeed. Debug commands (`/duality event start blood_moon`) call the **old runtime system**, not the new one, so they bypass this code entirely.

**Repair:** Guard both removals:
```java
if (ctx.getEncounterId() != null) encounterEvents.remove(ctx.getEncounterId());
if (ctx.getPresenceId() != null) presenceEvents.remove(ctx.getPresenceId());
```

---

### 3.2 Dead Code — Old Runtime System Unreachable

**Files:** `DualityWorldEvent.java`, `BloodMoonEvent.java`, `EclipseEvent.java`, `HolyRainEvent.java`, `CorruptionStormEvent.java`

**Root cause:** `WorldEventRegistry.tickActiveEvents(ServerLevel)` is never called. No `@SubscribeEvent` listener exists for `ServerTickEvent` in any file that would invoke it.

**Blast radius:** The entire old runtime system is unreachable in production:
- `BloodMoonEvent.onTick` → mob empowerment, particles, Chronicle entries — never runs
- `EclipseEvent.onTick` → smoke particles — never runs  
- `HolyRainEvent.onTick` → player healing, undead smiting — never runs
- `CorruptionStormEvent.onTick` → player weakening, mob buffing — never runs
- Duration countdown → never happens, events stay frozen

**Why commands appear to work:** `/duality event start blood_moon` calls `triggerEvent`, which calls `event.start(level)`. `onStart` executes successfully (sends chat messages, fires particles, unlocks codex). The user sees the announcement and assumes the event is running. But the per-tick effects and duration expiry never happen.

**Two possible interpretations:**
1. **Work-in-progress** — the old system was superseded by the profile system during development and left orphaned.
2. **Accidental detachment** — a refactor removed the tick subscriber but left the implementations.

**Evidence for interpretation 1:**
- Profile system is more sophisticated (state machine, auto-wiring, metadata)
- Content collision (`blood_moon.json` exists, same display name)
- Profile system is production-ready except for the NPE

**Evidence for interpretation 2:**
- Old system is fully implemented with rich behavior (particles, mob effects, Chronicle entries, codex unlocks)
- 4 complete implementations suggest it was once production code
- No deprecation comments or "TODO: remove" markers

**Recommended action:** Treat as orphaned code. The profile system is the intended production path. The old system should either be:
- **Deleted** — if no content depends on its specific behavior
- **Migrated** — port the 4 implementations' unique logic (mob empowerment formulas, particle patterns, Chronicle text) into profile JSON + new event handlers, then delete the old classes

This is a **design decision**, not an engine defect. Flagged for Phase 3 or post-Sprint 35.

---

### 3.3 CRITICAL — Content reload listener registered on the client only

**File:** `content/ContentReloadListener.java:43`

```java
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ContentReloadListener {

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {   // server-side event
        event.addListener(new DualityContentListener());
```

`AddReloadListenerEvent` is fired by the **server** when it builds its `ReloadableServerResources`. `value = Dist.CLIENT` tells Forge to register this subscriber **only on the physical client**. On a dedicated server the class is never subscribed, so the listener is never added, so `apply()` never runs.

**Blast radius — this is the single widest defect in the audit.** Nothing in `duality/content/**` loads on a dedicated server:

| Registry | Populated on dedicated server? |
|---|---|
| `ContentRegistry` | **No** |
| `BossRegistry` | **No** |
| `LootRegistry` | **No** |
| `SoundRegistry` | **No** |
| `VFXRegistry` | **No** |
| `CombatFeelRegistry` | **No** |
| `UIRegistry` | **No** |
| `CodexRegistry` | **No** |
| `ThreatRegistry` | **No** |
| `ResonanceRegistry` | **No** |
| `EliteRegistry` | **No** |
| `WorldEventRegistry.PROFILES` | **No** |

Every world-event guard in `WorldEventManager` is written as `if (profile == null) return; // Content not loaded — skip gracefully`. On a dedicated server that guard is always taken, so **all three reactive triggers and all periodic triggers silently do nothing**. `evaluatePeriodicTriggers` iterates an empty `getAll()`.

**Why this was invisible in testing:** single-player runs an integrated server inside the physical client, so `Dist.CLIENT` is satisfied and everything loads normally. The defect only manifests on a dedicated server.

**Every other reload listener in the project is registered correctly** — `VisionBindingLoader`, `ProjectileLoader`, `SkillLoader`, `SkillAiLoader`, `BehaviorProfileReloadListener` all use `@Mod.EventBusSubscriber(modid = Duality.MOD_ID)`; `ResistanceReloadListener` and `ReactionReloadListener` use `(bus = Bus.FORGE)`. `ContentReloadListener` is the sole outlier.

**Repair:** drop `value = Dist.CLIENT` and the now-unused `Dist` import.

**Verified safe:** `apply()` calls `DefaultProfiles.registerAll()`, and `DefaultProfiles` lives in the `client` package. Its `@SubscribeEvent onClientSetup` is dist-filtered, but `registerAll()` is a plain static method that imports only `combatfeel.*`, `sound.*`, `ui.*`, `vfx.*` — all common packages — and contains no `net.minecraft.client` or `Minecraft.` reference anywhere in the file. Calling it from the server thread does not load client-only classes.

---

### 3.4 CRITICAL — `onPresenceCreated` creates without starting

**File:** `WorldEventManager.java:409-427`

```java
@SubscribeEvent
public static void onPresenceCreated(PresenceEvents.Created event) {
    ...
    WorldEventContext ctx = WorldEventContext.builder() ... .build();
    create(ctx);          // ← no start(eventId)
}
```

Its two siblings both start what they create:

```java
UUID eventId = create(ctx);
start(eventId);           // onEncounterStarted:450-451, onThreatAssigned:488-489
```

**Consequence — a permanent leak.** The event sits in `events` at `PREPARING` forever:
- `onServerTick` skips it (`if (awe.state != WorldEventState.ACTIVE) continue;` at line 234), so `elapsedTicks` never advances and duration expiry never fires.
- It is never terminal, so it never enters `terminalTimestamps` and the cleanup sweep never removes it.
- `presenceEvents` retains its mapping indefinitely.
- `WorldEventEvents.Started` never posts, so no VFX, sound, UI banner or codex hook ever runs for `presence_surge`.
- `isEventTypeActive` returns false for it, so the periodic anti-stacking guard does not even see it — but the map entry still grows.

Every DANGER-or-higher presence adds one permanently-stuck entry for the lifetime of the server.

**Repair:** match the sibling handlers — `UUID eventId = create(ctx); start(eventId);`

---

### 3.5 CRITICAL — `WorldEventRegistry.clear()` destroys the code-registered events

**File:** `WorldEventRegistry.java:18-24, 34-37`

```java
static {
    registerEvent(new BloodMoonEvent());
    registerEvent(new EclipseEvent());
    registerEvent(new HolyRainEvent());
    registerEvent(new CorruptionStormEvent());
}

public static void clear() {
    PROFILES.clear();
    RUNTIME_EVENTS.clear();      // ← only ever repopulated by static{}
}
```

`clear()` is called from `ContentReloadListener.apply()` on every resource reload. `PROFILES` is repopulated immediately afterward by `ContentLoader.load(...)`. `RUNTIME_EVENTS` is not — its only writer is the static initialiser, which runs **once per JVM**.

**Consequence:** after the first `/reload`, `RUNTIME_EVENTS` is empty for the rest of the session. `getRuntimeEvent` returns null, so `/duality event start blood_moon` reports *"No event found"*, and `listEvents` shows all four Living World events as `[INACTIVE]` with no way to start them.

This is a data/code lifetime confusion: `clear()` exists to drop **data-registered** content before a reload, but it also wipes **code-registered** content that no reload will restore.

**Repair:** `clear()` clears only `PROFILES`. This matches how the other registries behave — they hold only data-loaded entries.

---

### 3.6 HIGH — Unchecked `Mob` cast in `spawnWave`

**File:** `WorldEventManager.java:330`

```java
net.minecraft.world.entity.Mob mob = (net.minecraft.world.entity.Mob) type.create(level);
```

`waveMobType` is an arbitrary string from JSON. It is resolved through `ForgeRegistries.ENTITY_TYPES`, which will happily return `minecraft:arrow`, `minecraft:item`, `minecraft:boat` or any other non-`Mob` entity type. The null check on the following line catches a failed `create`, but nothing catches a successful create of a non-`Mob`.

**Consequence:** `ClassCastException` thrown out of `spawnWave` → `tickWaves` → `onServerTick`. That propagates into Forge's tick handler and, because the throw happens mid-loop, `awe.wavesSpawned++` never runs — so the same bad wave is retried on the very next tick. One typo in one JSON file produces an exception every tick for the rest of the event.

The boss guard immediately above (lines 300-306) shows the intended style: reject loudly with a log line naming the offending profile, and return.

**Repair:** `instanceof` guard with a `LOGGER.error` naming the profile, matching the boss-guard style.

---

### 3.7 MEDIUM — `abort()` on a PREPARING event posts `Ended` with no matching `Started`

**File:** `WorldEventManager.java:151-157` → `terminate()`

`abort()` accepts any non-terminal state, including `PREPARING`. `terminate()` then unconditionally posts `WorldEventEvents.Ended`. For an event that never reached `ACTIVE`, `Started` was never posted — so consumers receive an `Ended` for something they never began.

**Blast radius:** every `VFXManager`/`SoundManager`/`UIManager`/`ClientEventRouter` `onWorldEventEnded` handler that tears down state it expects `onWorldEventStarted` to have created. `onServerStop` aborts **all** events, and (per §3.4) every leaked `presence_surge` is `PREPARING`, so this fires on every shutdown that saw a DANGER presence.

**Assessment:** the state machine is correct in that `StateChanged(PREPARING → FAILED)` is accurate; the problem is `Ended` being posted for a lifecycle that never opened. Consumers written defensively (null-checks, `remove` on an absent key) tolerate it. Recorded rather than repaired — changing which events post `Ended` alters the contract every consumer is written against, which is a design change, not a defect fix. See §7.4.

---

### 3.8 MEDIUM — Trigger scheduling state survives server stop

**File:** `WorldEventManager.java:496-504`

```java
@SubscribeEvent
public static void onServerStop(ServerStoppedEvent event) {
    for (UUID id : new ArrayList<>(events.keySet())) abort(id, "Server stopping");
    events.clear();
    encounterEvents.clear();
    presenceEvents.clear();
    terminalTimestamps.clear();
    // periodicTickCounter and lastTriggerCheck are NOT reset
}
```

`periodicTickCounter` and `lastTriggerCheck` are static and outlive the server. In a single-player session where the player quits to title and loads a second world, `periodicTickCounter` continues from where the first world left off while `lastTriggerCheck` still holds stamps from that world.

**Consequence:** `periodicTickCounter - lastCheck` is already ≥ the trigger interval for every periodic profile, so **all three periodic events roll their chance on the first tick of the new world**, then settle into the correct cadence. A mild but real correctness bug: events fire at world-load instead of after their interval.

**Repair:** reset both in `onServerStop`, alongside the maps already cleared there.

---

### 3.9 LOW — `/duality event start` cannot start a profile event when the source has no level

**File:** `DebugCommands.java:257-301`

Two smaller issues in one command:

1. **Silent fall-through.** If a runtime event matches but `src.getLevel()` is null, the `if (src.getLevel() != null)` block is skipped and control falls into the profile branch — which then dereferences `src.getLevel().dimension()` at line 284 and NPEs. In practice `CommandSourceStack.getLevel()` is non-null for all real command sources, so this is latent rather than live.
2. **Matching asymmetry.** `startEvent` resolves profiles via `getByEventType(eventId)`, which compares against `profile.getEventType()`. `listEvents` prints `profile.getEventId().getPath()`. When a profile's `eventType` differs from its file name, the ID shown by `list` is not the ID `start` accepts.

**Assessment:** debug-command ergonomics in a file headed *"TEMPORARY DEBUG COMMANDS — REMOVE BEFORE RELEASE"*. Recorded, not repaired.

---

### 3.10 LOW — `listEvents` prints profiles under a "Runtime Events" header

**File:** `DebugCommands.java:205-219`

```java
// Runtime events (DualityWorldEvent instances)
var runtimeEvents = WorldEventRegistry.getAll();      // ← returns PROFILES, not RUNTIME_EVENTS
if (!runtimeEvents.isEmpty()) {
    src.sendSuccess(() -> Component.literal("── Runtime Events ──") ...
```

`getAll()` returns `PROFILES`. The variable name, the comment and the on-screen header all say "runtime". The actual runtime events are listed further down under "── Living World Events ──" from a hardcoded `String[] {"blood_moon","eclipse","holy_rain","corruption_storm"}`.

Mislabelled output only — and it is actively misleading during exactly this kind of audit. Recorded, not repaired (debug file, slated for deletion).

---

### 3.11 LOW — Unused import

**File:** `WorldEventManager.java:18`

```java
import net.minecraftforge.registries.ForgeRegistries;
```

`spawnWave` reaches `ForgeRegistries` by fully-qualified name at line 293, so the import is unused. **Repair:** remove it.

---

### 3.12 LOW — `terminalTimestamps` mixes wall-clock milliseconds with ticks

**File:** `WorldEventManager.java:167, 261`

```java
terminalTimestamps.put(id, System.currentTimeMillis());
...
if (now - entry.getValue() >= TERMINAL_RETENTION_TICKS * 50L) {
```

The field is documented as *"Game-time ticks when each terminal event reached its final state"* (line 62) but stores wall-clock milliseconds. The comparison compensates by converting ticks to ms at 50 ms/tick, so the arithmetic is correct — but it decouples retention from game time. Retention keeps counting while the server is paused or lagging, and a tick-rate change silently breaks the constant.

**Assessment:** works as written; the doc comment is wrong and the unit mixing is a maintenance hazard. Recorded, not repaired — moving to game time changes cleanup timing.

---

### 3.13 LOW — `WorldEventContext.state` is dead

**File:** `WorldEventContext.java:25, 51, 71, 83`

`WorldEventContext` carries a `state` field defaulting to `WorldEventState.INACTIVE`. Authoritative state lives in `ActiveWorldEvent.state`, which the manager mutates; the context is immutable and its copy is never updated. `getState()` has no callers outside the class.

**Consequence:** any future consumer that reads `ctx.getState()` gets `INACTIVE` for an event that is actually `ACTIVE`. A trap, not yet a bug.

**Assessment:** recorded, not repaired. Removing the field touches the public `Builder` API; leaving it is safe as long as nothing reads it. Flagged so a future consumer does not trust it.

---

## 4. Architecture Issues (Design Decisions, Not Defects)

### 4.1 Dual System Collision

**Problem:** Two independent "blood_moon" events exist:
- `blood_moon.json` → loads as `WorldEventProfile` in `PROFILES`, 4800 ticks, 6 zombie waves
- `BloodMoonEvent` → hardcoded in `RUNTIME_EVENTS`, 7200 ticks, mob empowerment logic

Commands (`/duality event start blood_moon`) try **both** systems:
```java
// DebugCommands.java:259-271
var runtimeEvent = WorldEventRegistry.getRuntimeEvent(eventId);
if (runtimeEvent != null) { /* ... start runtime event ... */ }

WorldEventProfile profile = WorldEventRegistry.getByEventType(eventId);
if (profile != null) { /* ... start profile event ... */ }
```

This is correct behavior given the dual system, but it is confusing. A user typing `/duality event start blood_moon` may start **two** independent events with the same name if both exist.

**Recommendation:** Choose one system. If keeping the profile system, delete the old implementations. If migrating logic, port it first.

---

### 4.2 Event Listener Wiring — Correct But Unconventional

**Finding:** `WorldEventEvents` consumers (`VFXManager`, `SoundManager`, `UIManager`, `CodexManager`, `ClientEventRouter`) all have `@SubscribeEvent` annotations and are wired correctly.

**Why this looked suspicious initially:** Grep for `@SubscribeEvent.*WorldEventEvents` returned zero matches because the annotation and the event type are on separate lines:
```java
@SubscribeEvent
public static void onWorldEventStarted(WorldEventEvents.Started event) { ... }
```

Searching for `WorldEventEvents.` alone found them all.

**Verdict:** Working as designed. Not a defect.

---

### 4.3 No Dedicated World Event Network Packet

**Finding:** The new system fires `WorldEventEvents` to server-side managers (`VFXManager`, `SoundManager`, etc.). Each manager decides what to send to clients via its own existing packet infrastructure. There is no `S2CWorldEventPacket` or equivalent.

**Assessment:** Architecturally sound. World events are a coordination layer, not a client-server protocol. VFX/Sound/UI each have their own client routers and packet types. Adding a dedicated world-event packet would duplicate work.

**Verdict:** Not a defect.

---

### 4.4 CodexManager Event Handlers Are Stubs

**File:** `CodexManager.java:304-314`

```java
@SubscribeEvent
public static void onWorldEventStarted(WorldEventEvents.Started event) {
    Duality.LOGGER.debug("Codex: world event started type={} — chronicle entry candidate",
            event.getContext().getEventType());
}

@SubscribeEvent
public static void onWorldEventEnded(WorldEventEvents.Ended event) {
    Duality.LOGGER.debug("Codex: world event ended type={} finalState={}",
            event.getContext().getEventType(), event.getFinalState());
}
```

Both log but do nothing. The old `BloodMoonEvent` directly called `CodexMemoryData.completeEntry("blood_moon", CodexCategory.CHRONICLE)` in `onStart`. The new system's events are wired but the handlers are not implemented.

**Assessment:** Content gap, not engine defect. The wiring is correct; the handlers need implementation. Sprint 35 is foundation stabilization, not content completion. Flagged for future sprint.

---

## 5. Investigated and Ruled Out

Suspected, checked in source, found **working**. Recorded so they are not re-investigated.

| Suspicion | Finding |
|---|---|
| Event listeners not wired | **False.** All 5 consumers have `@SubscribeEvent` and correct signatures. The initial grep missed them because the annotation sits on the line above the event type. |
| Network packets missing | **False.** No dedicated world-event packet exists, but VFX/Sound/UI managers dispatch to clients through their own existing channels. Architecturally intended — see §4.3. |
| JSON parsing broken | **False.** `ContentLoader.loadWorldEvent` (line 331) parses all 6 files correctly and registers via `WorldEventRegistry.register` (line 364). *Note: parsing is correct, but on a dedicated server it is never invoked — see §3.3.* |
| Periodic trigger logic broken | **False.** `evaluatePeriodicTriggers` is correct: per-profile interval stamps, chance roll, anti-stacking guard via `isEventTypeActive`, centre resolution with a logged failure path. *Its scheduling state does leak across server restarts — §3.8.* |
| Wave pacing broken | **False.** `tickWaves` computes `expectedWaves` from elapsed ticks and catches up in a loop, so a lag spike cannot skip a wave. Wave count is respected. |
| Elite routing missing on wave mobs | **False.** `spawnWave` calls `ForgeEventFactory.onFinalizeSpawn` with `MobSpawnType.EVENT` before `addFreshEntity`, so `MobRarityEvents`/`rollElite()` fire on wave mobs exactly as on natural spawns. |
| Boss mobs spawnable in waves | **False.** `WAVE_EXCLUDED_TYPES` blocks EnderDragon/WitherBoss/Warden with a loud `LOGGER.error` naming the profile. |
| Terminal cleanup not running | **False.** `onServerTick` sweeps `terminalTimestamps` past retention and removes from both maps. *Unit mixing noted in §3.12; arithmetic is correct.* |
| Rewards not granted | **False.** `terminate` with FINISHED generates loot from profile tags, posts `LootGenerated`, and unlocks the codex entry for every player inside the radius in the matching dimension. *Unreachable for periodic events until WE-1 is fixed — the NPE throws before this block.* |
| Reactive auto-wiring missing | **Partly false.** `onEncounterStarted` and `onThreatAssigned` create **and** start correctly. `onPresenceCreated` creates without starting — **this one is a real defect, §3.4.** |
| `finish()` path incorrect | **False.** `finish()` routes `ACTIVE → beginEnding() → terminate(FINISHED)`, re-reading the map entry after the transition. Terminal states are rejected up front. |
| Duration expiry broken | **False.** `onServerTick` increments `elapsedTicks` on ACTIVE events and calls `beginEnding` once `durationTicks` is reached. |

---

## 6. Files Read (Audit Only — No Modifications Yet)

| File | Lines | Purpose |
|---|---|---|
| `WorldEventManager.java` | 535 | Lifecycle state machine, auto-wiring, periodic triggers, wave spawning |
| `WorldEventAPI.java` | 118 | Public facade |
| `WorldEventRegistry.java` | 82 | Dual registry (PROFILES + RUNTIME_EVENTS) |
| `WorldEventProfile.java` | 147 | Immutable profile definitions |
| `WorldEventContext.java` | 95 | Immutable runtime context |
| `WorldEventState.java` | 37 | State enum |
| `WorldEventEvents.java` | 62 | Forge event classes |
| `DualityWorldEvent.java` | 53 | Old abstract base |
| `BloodMoonEvent.java` | 79 | Old implementation |
| `EclipseEvent.java` | 59 | Old implementation |
| `HolyRainEvent.java` | 80 | Old implementation |
| `CorruptionStormEvent.java` | 78 | Old implementation |
| `ContentLoader.java` | 385 | JSON parsing, `loadWorldEvent` at line 331 |
| `ContentReloadListener.java` | 152 | Reload hook, clears `WorldEventRegistry` |
| `DebugCommands.java` | 330+ | `/duality event` commands, operates on both systems |
| `VFXManager.java` | 295+ | Event consumer |
| `SoundManager.java` | 330+ | Event consumer |
| `UIManager.java` | 295+ | Event consumer |
| `CodexManager.java` | 325+ | Event consumer (stub handlers) |
| `ClientEventRouter.java` | 295+ | Event consumer (client-side) |

6 JSON content files inspected:
- `presence_surge.json`, `encounter_eruption.json`, `godlike_arrival.json` (reactive)
- `blood_moon.json`, `skeletal_siege.json`, `echo_storm.json` (periodic)

---

## 7. Repair Plan

Engine-only, per *"Repair only the engine."* Each entry is a minimal change against a cause confirmed in source above.

### 7.1 Repairs to apply

| ID | File | Change |
|---|---|---|
| WE-1 | `WorldEventManager.java:165-166` | Null-guard both `remove` calls in `terminate()` |
| WE-2 | `WorldEventManager.java:426` | `onPresenceCreated` starts what it creates, matching its two sibling handlers |
| WE-3 | `WorldEventManager.onServerTick` + `DualityWorldEvent` | Drive `WorldEventRegistry.tickActiveEvents` from the existing server tick, with a level guard on `DualityWorldEvent` |
| WE-4 | `WorldEventRegistry.clear()` | Clear only `PROFILES`; leave code-registered `RUNTIME_EVENTS` intact |
| WE-5 | `ContentReloadListener.java:43` | Remove `value = Dist.CLIENT` and the unused `Dist` import |
| WE-6 | `WorldEventManager.java:330` | `instanceof` guard before the `Mob` cast, logging the offending profile |
| WE-8 | `WorldEventManager.onServerStop` | Clear `lastTriggerCheck`, reset `periodicTickCounter` |
| WE-11 | `WorldEventManager.java:18` | Remove unused `ForgeRegistries` import |

**On WE-3:** `DualityWorldEvent.tick(ServerLevel)` takes a level, and `tickActiveEvents` would be called once per tick. Without a guard, an event started in the Overworld would tick in every dimension the driver visits — advancing `ticksRemaining` several times per tick and applying its effects in the wrong dimensions. The guard stores the level key on `start()` and returns early in `tick()` when the level does not match, so each event ticks exactly once, in its own dimension. This keeps the fix inside the existing architecture rather than adding a scheduler.

### 7.2 Recorded, not repaired

| ID | Why not repaired |
|---|---|
| WE-7 | Changing which lifecycle states post `Ended` alters the contract every consumer is written against — a design change |
| WE-9 / WE-10 | Ergonomics in `DebugCommands.java`, a file headed *"REMOVE BEFORE RELEASE"* |
| WE-12 | Arithmetic is correct as written; switching to game time changes cleanup timing |
| WE-13 | Removing `WorldEventContext.state` touches the public `Builder` API; flagged so no future consumer trusts it |

### 7.3 Old Runtime System (Design Decision Required)

Three options:

**Option A — Delete orphaned code:**
- Delete `DualityWorldEvent`, `BloodMoonEvent`, `EclipseEvent`, `HolyRainEvent`, `CorruptionStormEvent`
- Remove `RUNTIME_EVENTS` map and `tickActiveEvents`/`triggerEvent` methods from `WorldEventRegistry`
- Remove old-system branch from `/duality event start/stop` commands
- **Pro:** Simplifies codebase, eliminates collision
- **Con:** Loses rich behavior in old implementations (mob empowerment formulas, particle patterns, Chronicle text)

**Option B — Migrate logic, then delete:**
- Port unique behavior from 4 old implementations into new event handler implementations
- Write `VFXManager`/`SoundManager`/`CodexManager` handler bodies
- Update JSON profiles with ported config values
- Then apply Option A
- **Pro:** Preserves all behavior, no content loss
- **Con:** Requires content work (outside Sprint 35 scope)

**Option C — Wire old system to tick:**
- Add `@SubscribeEvent` for `ServerTickEvent` to `WorldEventRegistry` or new `WorldEventTicker` class
- Call `tickActiveEvents(level)` for each dimension
- Keep both systems running
- **Pro:** Minimal code change, no content loss
- **Con:** Maintains dual system collision, confusing architecture

**Recommended:** **Option C** for Sprint 35, as the WE-3 repair in §7.1.

The sprint instruction is *"restore every remaining core gameplay system"* and *"Repair only the engine."* Deleting four fully-implemented, content-complete events is a content decision, not an engine repair — and it is irreversible in a way that wiring a tick driver is not. Option C is the smaller, safer change: it restores behaviour that already exists and defers the delete-or-migrate call to a sprint that can weigh it properly. The dual-`blood_moon` collision (§4.1) remains, and is recorded for Sprint 36.

---

### 7.4 Dev Commands (Only After Engine Repairs)

Per Sprint 35 specification: *"Only after the engine is proven stable"* create:
- `/duality worldevent debug` — show internal state (active events, terminal timestamps, encounter/presence maps)
- `/duality worldevent force <event>` — *already exists* as `/duality event start <event>`
- `/duality worldevent stop` — stop all active events
- `/duality worldevent reload` — *already exists* via `/reload` (clears + reloads via `ContentReloadListener`)

**Assessment:** Commands mostly exist. Only `debug` and `stop all` are missing. Low priority — the existing `/duality event list/start/stop` commands are sufficient for validation.

---

## 8. Verification Criteria (Sprint 35 Phase 2)

| Criterion | Before repairs | Basis |
|---|---|---|
| Scheduler functional | **Working** | `evaluatePeriodicTriggers` verified correct (§5) |
| Trigger mechanisms work | **Partial** | Encounter + threat correct; presence never starts (§3.4) |
| Cleanup runs | **Broken** | Retention sweep is correct, but `terminate` NPEs before reaching it for periodic events (§3.1) |
| Rewards granted | **Blocked** | Logic correct; unreachable for periodic events behind the NPE (§3.1) |
| Networking functional | **Working** | Events → consumers → each consumer's own client channel (§4.3) |
| Save / Load | **Does not exist** | No NBT or `SavedData`; all state in static maps, `onServerStop` aborts everything. Runtime-only by design — recorded as a gap, not repaired (§10.2) |
| Content loads at all | **Broken on dedicated server** | `Dist.CLIENT` on a server-side event (§3.3) |
| Living World events run | **Broken** | No tick driver (§3.2) |

**Sidedness note.** Every defect in §3.1, §3.4, §3.5 and §3.6 reproduces in single-player. §3.3 reproduces **only** on a dedicated server — single-player runs an integrated server inside the physical client, which satisfies the `Dist.CLIENT` filter. A single-player-only test pass cannot detect it.

---

## 9. Next Steps

1. Apply the eight repairs in §7.1
2. Compile; fix any errors introduced
3. Re-verify each repaired path by inspection against the criteria in §8
4. Then, and only then, add the dev commands in §7.4 — per *"Only after the engine is proven stable"*
5. Proceed to Phase 3 — R5 relic damage scope, D3 defense bonus design

---

## 10. Recorded for Future Sprints (Out of Scope for Sprint 35)

1. **Dual-system resolution.** After WE-3 wires the tick driver, both systems run. `blood_moon` still exists twice — as a JSON profile and as `BloodMoonEvent` — with different durations and different behaviour. Choose one and migrate or delete the other (§4.1, §7.3 Options A/B).
2. **World event persistence.** No save/load exists. All state lives in static maps and `onServerStop` aborts every active event, so a restart mid-event loses it silently. May well be intentional for short events; a 7200-tick Blood Moon is a different matter.
3. **`CodexManager` world-event handlers are stubs** (§4.4) — wired correctly, log-only. The old `BloodMoonEvent` wrote Chronicle entries directly; the profile path does not yet.
4. **`WorldEventContext.state` is dead** (§3.13) — remove it, or start updating it, before anything reads it.
5. **`abort()` posts `Ended` without `Started`** (§3.7) — decide the intended contract and make consumers and manager agree.
6. **`terminalTimestamps` unit mixing** (§3.12) — field documented as ticks, stores milliseconds.
7. **Wave mob variety** — `waveMobType` is a single string. No mixed waves, no weighted pools.
8. **Content expansion** — 6 profiles exist. Deliberately out of scope: *"Do NOT immediately add new World Events."*
