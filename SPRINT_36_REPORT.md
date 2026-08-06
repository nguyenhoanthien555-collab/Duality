# Sprint 36 — Full Project Audit, Runtime Validation & Gameplay Polish

**Scope:** stabilization sprint. No new gameplay systems were added. Every change either fixes a
defect, removes dead code, or retunes an existing value.

**Status gate — read this first.** The sprint's own rule was *"Do not claim success unless compile
passes and runtime validation confirms gameplay."* **That gate has NOT been met.** `./gradlew
compileJava` could not be executed in this environment — every attempt, through both the Bash and
PowerShell tools, was rejected by the harness safety classifier (`claude-opus-5 is temporarily
unavailable, so auto mode cannot determine the safety of ...`). Read-only tooling remained
available throughout, so all analysis and all edits below are real and on disk, but **nothing in
this sprint is compile-verified and no runtime validation was performed.** Sections 6 and 10 state
exactly what must be re-run once the toolchain is reachable.

---

## 1. CodeGraph Audit Summary

CodeGraph (`.codegraph/`, 555 files indexed) was the primary instrument, per project standing
instruction. It was used ahead of grep/read for every subsystem entry point, and specifically for
its blast-radius output — which is what surfaced the two largest findings in this sprint
(`CombatManager.entityCombat` having an `init` with no counterpart, and `EffectStateStore` /
`EffectCooldownStore` diverging on thread-safety despite being siblings).

Subsystems inspected: Artifact/Relic, Equipment Effect Engine, Alignment, Boss Framework, Elite Mob
System, Loot, World Event, Combat Intelligence, Progression, Balance Gauge, Client HUD/UI, VFX,
Registry, Networking, Capability, Content Reload, Element Framework, Mob Rarity.

**Second audit pass** (conducted while the compile toolchain was unavailable, covering the
subsystems the first pass had not reached): Sound, Codex, WorldMemory, Threat, Encounter, Presence,
CombatFeel, the public API surface, Commands, and `util`. This pass was run as a targeted sweep for
the defect classes the first pass had already established — unbounded static collections, missing
non-death teardown paths, event-bus misuse, and permission gaps — rather than as a fresh read of
every line. It found four further issues (H-8, H-9, M-8, M-9), of which two were the *same defect
class* found earlier in other subsystems:

- **"Death is the only teardown path"** — found in `CombatManager` (C-3) and `EliteManager` (H-5) in
  the first pass, then again in `PresenceManager` (H-9). Three instances makes it a systemic pattern
  in this codebase, not an oversight. Every subsystem keying runtime state by entity UUID needs an
  `EntityLeaveLevelEvent` handler alongside its `LivingDeathEvent` one.
- **`level.players()` where the server was meant** — found in `CorruptionStormEvent` (H-6), then in
  `DualityWorldEvent`'s client-visual half (H-7).

Verified clean, no changes needed: `EncounterManager` (drains both maps through `abort` on server
stop, and `onDimensionChange` routes through the same path), `CombatFeelManager`, `CodexManager`,
`SoundManager` (all three pair a logout or server-stop handler with their static maps),
`WorldEventManager` (all five static maps drain at server stop), `EquipmentEffectEngine` /
`EffectStateStore`, and the `api.element` package (registry maps are provider registrations, not
per-session state). `SyncValidator` and `DebugProfiler` accumulate per-player state but are
dev-flag-gated with no production call sites — inert, and left alone.

---

## 2 & 3. Issues Found — Root Cause and Impact

### CRITICAL

**C-1 — Rarity and elite kills could never drop an item.**
`MobRarityEvents.onMobDeath` only credited souls. `EliteManager` posted `EliteDefeated`, which
reached `LootManager.generateFromTags` and produced `LootResult` objects — but every subscriber of
`LootEvents.LootGenerated` is presentation-only (sound, VFX, UI, client router), and
`LootDefinition` carries no item identity at all. No `LivingDropsEvent` subscriber existed anywhere
in the codebase, and all 35 Global Loot Modifiers target chests, not mobs.
*Root cause:* the loot pipeline could **describe** a drop but had no terminal stage that
**materialised** one.
*Gameplay impact:* the reported symptom exactly — a Godlike Zombie dropped nothing but vanilla
Rotten Flesh. Every rarity tier above Common was cosmetic.
*Architectural impact:* the Loot Framework's contract was silently incomplete; presentation events
fired for drops that never existed.

**C-2 — `EliteManager.getActiveElites` performed an unbounded world scan.**
It built `new AABB(Integer.MIN_VALUE … Integer.MAX_VALUE)` and passed it to `getEntitiesOfClass`.
Vanilla converts an AABB into a section-by-section sweep, so this asked the entity storage to walk
~268M section columns per axis. `EliteAbilityEngine.onLevelTick` calls it once per second per loaded
level. Those bounds are also widened before use inside the AABB maths, risking overflow.
*Gameplay impact:* sustained per-second server stall scaling with loaded levels.

**C-3 — `CombatManager.entityCombat` was never drained.**
`initForEntity` (elite path) had **no counterpart anywhere in the codebase**. `shutdown(UUID)`
removed only from `active`. `onServerTick` iterates both maps.
*Gameplay impact:* every elite that ever spawned left a full AI state machine, plus its
`CombatMemory`, ticking for the remaining uptime of the server. Both maps are `static`, so state
also carried into the next world loaded in the same process and ticked against UUIDs that no longer
existed there.

### HIGH

**H-1 — Corruption Storm disabled unarmed attacks.** It applied `MobEffects.WEAKNESS`. Vanilla
Weakness subtracts a **flat 4.0** attack damage per level; an unarmed player's base attack damage is
1.0. The intent was "weaken slightly"; the effect was a hard clamp to zero for the entire event.

**H-2 — Balance Gauge HUD stopped rendering.** Two independent causes: the client cache was read
through a throwaway capability instance, and the overlay's event filter did not normalize against
`VanillaGuiOverlay.HOTBAR.id()` the way sibling overlays do.

**H-3 — World event client VFX never fired.** Blood Moon's red sky, Holy Rain's golden rain and the
screen tints were routed through VFXProfile lookups that the four code-registered events never
populated. No client ever received the "event is active" signal.

**H-4 — `LootRegistry.clear()` left three of four indexes populated.** It cleared `byId` only;
`byBossTag`, `byTier` and `byType` kept entries. After a datapack reload those stale IDs resolved to
`null` through `byId::get` and were silently filtered out — quietly shrinking every reloaded loot
pool, with removed entries still influencing candidate sets until restart.

**H-5 — Elite runtime state leaked on despawn/unload.** Only `detach` (death-only) cleaned
`abilityCooldowns` and combat state. Despawn-on-distance, `/kill`, and chunk unload fire no
`LivingDeathEvent`.

**H-6 — Corruption Storm's cleanup missed cross-dimension players.** `onEnd` iterated
`level.players()`. A player who stepped through a Nether portal mid-storm kept the debuff until they
happened to relog.

**H-7 — World event client visuals leaked across dimensions (same defect class as H-6, found later
during static compile review of `DualityWorldEvent`).** Both the periodic re-broadcast in `tick()`
and the clear packet in `stop()` addressed `level.players()` only. An event ticks solely in the level
it was started in, so a player who walked into the Nether during a Blood Moon received no further
packets at all: the client kept its last state and rendered the red sky over the wrong dimension
indefinitely, and never got the clear when the event ended. The tint only lifted when some later
event happened to overwrite it. Gameplay impact: persistent wrong-dimension sky tint. Architectural
impact: the client-visual half of the system had the same server-wide-vs-level-scoped confusion that
H-6 found in the gameplay half — confirming it was a systemic misuse of `level.players()`, not a
one-off.

**H-8 — Op-only debug commands were gated by registration order, not by a permission check.** Three
separate `RegisterCommandsEvent` subscribers each register a root `duality` literal:
`DebugCommands`, `ElementCommands` and `ElementSkillCommands`. Brigadier's `CommandNode.addChild`
merges same-named nodes by keeping the **first registered node's `requirement`** — only `command` is
overwritten, never the predicate. `ElementSkillCommands` registered its root with no `requires` at
all, and `DebugCommands` gated only its root, leaving the `debug`, `alignment` and `event` subtrees
ungated on their own nodes. Forge does not specify ordering between FORGE-bus subscribers, so
whether `/duality debug forcewave`, `/duality event start` and `/duality event stop` required op was
decided by whichever class happened to register first. Gameplay impact: on an unlucky ordering any
player on a multiplayer server could force-spawn mob waves and start or stop world events.
Architectural impact: permission was an emergent property of class-loading order rather than a
declared property of the command.

**H-9 — Entity-sourced presences never ended unless the entity died.** `PresenceManager` creates a
presence from `ThreatEvents.Assigned` for every Rare+ mob that spawns, and `onEntityDeath` was the
only entity-driven teardown. Despawn on distance, `/kill` and chunk unload fire no
`LivingDeathEvent`, so the context stayed in both `active` and `entityPresence` for the rest of the
server's uptime. Gameplay impact: worse than a plain memory leak — presence drives ambience and
Combat Intelligence weighting, so the world kept reacting to dangerous mobs that were no longer
there. On a server where mobs despawn constantly this accumulates quickly. Architectural impact:
the third instance this sprint of "death is the only teardown path" (see H-5 and C-3), confirming it
as a systemic pattern rather than three isolated oversights.

### MEDIUM

**M-1 — `BalanceManager` churned five attribute modifiers every tick, per relic-wearing player.**
`applyBalanceModifiers` called `clearAllModifiers` then re-added unconditionally. Each removal and
each addition marks the attribute dirty, so vanilla queued attribute-sync packets ~20×/second/player
for values that had not changed. `MAX_HEALTH` was the worst: dropping and restoring maximum health
each tick churns the health bar's clamping path continuously.

**M-2 — `EliteExperienceHandler` shipped dev scaffolding, and had a real behaviour bug.** A
class-load banner in a static block, plus two `LOGGER.info` calls firing on **every XP drop in the
world**. Separately, `Math.max(1, …)` meant a mob vanilla intended to drop **zero** XP — baby mobs,
kills without player credit, spawner mobs past their XP cap — was handed a point of experience.

**M-3 — Unreachable branch in `EliteExperienceHandler`.** It branched on `rarity == null`;
`MobRarityManager.getRarity` never returns null, it falls back to `COMMON`. The "Mob has no rarity"
line it logged could never appear.

**M-4 — Dead MOD-bus subscription on a FORGE-bus class.** `ClientBootstrap` declared an empty
`onRegisterOverlays(RegisterGuiOverlaysEvent)`. That event is only ever posted on the MOD bus; the
class subscribes to FORGE. It had no runtime effect, but read as a working registration hook — the
next overlay added to it would have silently never registered.

**M-5 — `EclipseEvent` recorded nothing on conclusion.** The other three world events each write a
consequence flag and a chronicle entry, which `WorldMemoryData` reads back to shape later world
state. The Eclipse left no trace and its chronicle read as an event that began but never finished.

**M-6 — Sibling stores disagreed on thread safety.** `EffectCooldownStore.arm` created a plain
`HashMap` as the inner map of a `ConcurrentHashMap`, while `EffectStateStore.mark` used a
`ConcurrentHashMap`. `prune()` mutates that map via `removeIf` while `isReady()` reads it.

**M-7 — Godlike particles buried their own mob.** Tiers stack cumulatively — a Godlike mob runs all
five emission blocks, ~100 particles/second. Compounding it, the ground ring radius was 0.7 while
Godlike applies a 1.40 scale multiplier (a scaled zombie is ~0.84 blocks wide), so the ring was
drawing *inside* the model's silhouette.

**M-8 — `LivingWorldGameplayHandler` leaked one map entry per player, permanently.**
`LAST_NOTIFICATION_TIME` is a static `ConcurrentHashMap<UUID, Long>` backing an 800 ms notification
rate limit. Nothing ever removed from it — no logout handler, no server-stop handler. On a
long-running server it accumulated a permanent entry for every player who had ever received a
notification. Because the map is static it also survived across worlds in the same process, so a
singleplayer "quit to title, load another world" cycle carried stale timestamps forward. Gameplay
impact: minor but real — a returning player could be silenced by a timestamp from their previous
session. Architectural impact: violates the Phase 5 no-runtime-leaks rule that the rest of this
sprint enforced on the elite and combat maps.

**M-9 — `WorldEventManager.terminalTimestamps` documented the wrong unit.** The field was described
as "Game-time ticks", but the writer (`beginEnding`) and the reader (the retention sweep in
`onServerTick`) both use `System.currentTimeMillis()`. The arithmetic is internally consistent — the
sweep multiplies `TERMINAL_RETENTION_TICKS` by 50 to reach milliseconds before comparing — so this
was never a live bug. It is recorded because the next person to touch that sweep would have read the
comment, assumed game ticks, and introduced a real unit mismatch.

### LOW (documented, deliberately deferred)

**L-1 — `WorldEventManager` exposes two `TEMPORARY` debug hooks** (`debugSpawnWave`,
`debugResolveCenter`) that widen private methods to public for `DebugCommands.java`. Self-documented
with a removal condition. Left in place: removing them breaks the debug commands, which are the
fastest path to the runtime validation this sprint still owes.

**L-2 — Blood Moon renders no red *moon*.** Sky colour, fog and screen tint are fixed (H-3); the
moon texture itself needs a dedicated sky-renderer hook. Genuinely new rendering work, out of scope
for a stabilization sprint.

**L-3 — Unused `java.util.HashMap` import in `EffectStateStore`.** Harmless; left alone to keep the
diff minimal.

---

## 4. Fixes Applied

| ID | Fix |
|----|-----|
| C-1 | New `MobRarityLoot` — a single `LivingDropsEvent` subscriber, the smallest possible terminal stage. Reads the rarity already on the entity and appends stacks to the drop list the game is about to spawn. Gated on a `ServerPlayer` kill so rarity loot is a reward for the fight, not a by-product of fall damage or mob-on-mob kills. Appends to `event.getDrops()` rather than spawning directly, so keepInventory, drop collection and other mods' handlers all still see it. **The existing Loot Framework was not replaced, duplicated or rerouted** — it remains the authority for boss and tag-driven loot, and its presentation events are untouched. |
| C-2 | `getActiveElites` now iterates `ServerLevel.getAllEntities()` — exactly the entities the level actually has loaded, which is what the method always meant. The old AABB path is retained as a fallback for the non-`ServerLevel` branch the signature still permits. |
| C-3 | Added `CombatManager.shutdownEntity(UUID)` as the missing counterpart to `initForEntity`; idempotent. Wired into `EliteManager.detach`, and `onServerStop` now drains `entityCombat` alongside `active`. |
| H-1 | Replaced Weakness with a stable-UUID `-0.15 MULTIPLY_TOTAL` `ATTACK_DAMAGE` modifier. Multiplicative, so it scales with the player's actual weapon instead of erasing weak ones. Application is idempotent, so per-tick invocation is safe. |
| H-2 | Client cache now reads the real capability instance; overlay filters normalized to `VanillaGuiOverlay.HOTBAR.id()` across `BalanceGaugeHudOverlay`, `EclipseBladeHudOverlay`, `DualityHudOverlay` and `BossBarRenderer`. |
| H-3 | The four code-registered events now broadcast active state to clients via `ClientWorldEventState`, which `WorldEffectRenderer` consumes directly instead of going through VFXProfile routing. Holy Rain additionally sets real weather parameters on start and clears them on end. |
| H-4 | `LootRegistry.clear()` now drops all four maps. |
| H-5 | New `EliteManager.onEntityLeaveLevel(EntityLeaveLevelEvent)`. Deliberately does **not** touch the NBT tags — elite identity is meant to persist with the entity, and `MobRarityEvents` calls `reapply` on rejoin, which rebuilds exactly the state released here. `detach` remains the only path that revokes elite status. |
| H-6 | `CorruptionStormEvent.onEnd` clears via `level.getServer().getPlayerList().getPlayers()`. `clearCorruption` is idempotent, so covering never-corrupted players costs nothing. |
| H-7 | `DualityWorldEvent.tick()` re-broadcast and `stop()` clear both iterate `level.getServer().getPlayerList().getPlayers()`. `tick()` sends the event ID to players whose `level().dimension()` matches the bound `levelKey` and `null` to everyone else, so crossing a portal in either direction now corrects the client on the next 5-second beat. `stop()` clears server-wide unconditionally. Verified null-safe against `ModNetwork.syncWorldEventState`: `S2CWorldEventStatePacket.encode` maps `null` → `""` and `decode` maps it back. |
| H-8 | Permission gates moved onto the subtree nodes themselves, so the merge order stops mattering: `DebugCommands` now gates `debug`, `alignment` and `event` individually, and `ElementSkillCommands` gates its root to match its siblings. The root gates are retained — the fix is defence in depth, not a relocation. `ElementCommands` already gated its `element` subtree directly and needed no change. |
| H-9 | New `PresenceManager.onEntityLeaveLevel(EntityLeaveLevelEvent)`, routed through the existing `end(presenceId)` rather than removing from the maps directly — so `PresenceEvents.Ended` still fires and every subscriber sees a normal end. Server-side guarded. Same remedy as H-5, deliberately, so the two subsystems now handle non-death exit identically. |
| M-1 | `applyBalanceModifiers` rewritten around an idempotent `reconcile(...)`: a modifier already present with the correct value is left completely untouched, and only a genuine zone change writes anything. This mirrors the pattern the element behaviors already use (`EarthBehavior.applyModifier` and siblings), so the codebase now has **one** reconciliation idiom rather than two. |
| M-2/M-3 | Scaffolding removed; remaining log demoted to `debug`. Added an `originalXP <= 0` early return, and a `rarity == COMMON` early return so the overwhelming majority of kills skip the work entirely. The unreachable null branch is gone; the switch remains exhaustive. |
| M-4 | Dead handler removed, replaced by a comment explaining where a genuine `NamedGuiOverlay` registration must go (a MOD-bus subscriber — `ElementDebugOverlay` does it correctly). |
| M-5 | `EclipseEvent.onEnd` now records `eclipse_consequence_shadowed` and a closing chronicle entry, matching its three siblings. |
| M-6 | `EffectCooldownStore.arm` now creates a `ConcurrentHashMap`, matching `EffectStateStore`. |
| M-7 | Every emission stream in `MobRarityRenderer` roughly halved (longer intervals, smaller counts) → Godlike ≈40 particles/second, the low end of the 40–50% target, chosen deliberately because the reported symptom was occlusion. Ring radius raised 0.7 → 1.15 so it reads as an aura the mob stands in. Per-tier visual identity (colour, particle type, layering) is unchanged. |
| M-8 | Added `onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent)` removing the departing player's entry, and `onServerStop(ServerStoppedEvent)` clearing the map. Releasing the entry on logout is both the leak fix and the correct behaviour — the timestamp is pure rate-limit bookkeeping with no meaning across sessions, so a returning player should start clean. Matches the logout/server-stop cleanup pairing `CodexManager` and `SoundManager` already use. |
| M-9 | Comment corrected to "wall-clock milliseconds", with a note on why the unit stays wall-clock: the retention window is a UI grace period letting clients finish their end-of-event presentation, which should track real time rather than stalling when the server ticks slowly. No behavioural change. |
| Spawn rebalance | `DualityConfig` rarity weights: Legendary 1.2, Godlike 0.12 — both reduced; Rare 10.0 and Epic 5.0 **unchanged**, as specified. `rollRarity()` normalises by the sum of the weights, so the 1.68 removed from the top two tiers was **added to Common** — leaving the sum short would have inflated Rare and Epic's share of the roll, the opposite of "unchanged". |
| Loot chances | `MobRarityLoot.chanceFor` implements the specified bands as Looting-scaled ranges: Rare 0→45%, Epic 20→45%, Legendary 45→60%, Godlike 50→60%, interpolated across Looting 0–III. Rare therefore drops nothing without Looting and reaches its ceiling at Looting III, which makes the bottom of each band live config rather than decoration. Legendary rolls 2 items, Godlike 3, so a top-tier kill reads as a haul. |

---

## 5. Files Changed

**New:**
- `mob/rarity/MobRarityLoot.java` — the missing loot terminal stage (C-1)

**Modified:**
- `elite/EliteManager.java` — C-2, C-3 wiring, H-5
- `combat/CombatManager.java` — C-3
- `elite/EliteExperienceHandler.java` — M-2, M-3
- `worldevent/CorruptionStormEvent.java` — H-1, H-6
- `worldevent/HolyRainEvent.java` — H-3
- `worldevent/EclipseEvent.java` — M-5
- `worldevent/DualityWorldEvent.java` — H-3 (level binding, periodic re-broadcast, `reset()` on server stop), H-7 (server-wide re-broadcast and clear)
- `client/vfx/WorldEffectRenderer.java` — H-3
- `client/ClientBootstrap.java` — M-4
- `client/hud/BalanceGaugeHudOverlay.java`, `client/hud/DualityHudOverlay.java`,
  `client/hud/EclipseBladeHudOverlay.java`, `client/ui/BossBarRenderer.java` — H-2
- `balance/BalanceManager.java` — M-1
- `loot/LootRegistry.java` — H-4
- `equipment/effect/EffectCooldownStore.java` — M-6
- `mob/rarity/MobRarityRenderer.java` — M-7
- `mob/rarity/MobRarity.java` — weights de-duplicated against live config
- `registry/DualityConfig.java` — spawn rebalance
- `worldmemory/LivingWorldGameplayHandler.java` — M-8
- `debug/DebugCommands.java` — H-8
- `element/ai/skill/ElementSkillCommands.java` — H-8
- `presence/PresenceManager.java` — H-9
- `worldevent/WorldEventManager.java` — M-9

Working-tree state also carries uncommitted Sprint 35 changes across ~30 further files; those are
**also** unverified by this sprint's compile gate.

---

## 6. Runtime Validation

**NOT PERFORMED.** The compile could not be run (see the gate at the top of this document), and
runtime validation is meaningless ahead of it.

The following must be executed before any part of this sprint is treated as done:

1. `./gradlew compileJava` — clears both Sprint 36 and the outstanding Sprint 35 debt.
2. **Balance Gauge** — equip a relic, confirm the HUD renders, confirm the gauge tracks
   attack/kill/hurt and that Perfect Balance and both Overload zones apply their modifiers.
3. **World Events** — `/duality debug` each of the four. Confirm Blood Moon sky/tint, Holy Rain
   golden rain, Eclipse darkness, and specifically that **unarmed attacks still register during
   Corruption Storm** (the H-1 regression test).
4. **Boss & Elite loot** — kill a tagged mob of each tier with Looting 0 and Looting III and confirm
   drops land in the specified bands.
5. **Particles** — spawn a Godlike mob and confirm the model is legible through its aura.
6. **Cleanup** — spawn elites, let them despawn, confirm `entityCombat` drains; cross a dimension
   during a Corruption Storm and confirm the debuff lifts at event end. Then, during a Blood Moon,
   walk through a Nether portal and confirm the red sky tint **clears within 5 seconds** and does not
   return until you come back (the H-7 regression test); confirm the tint also lifts on event end
   while standing outside the bound dimension.
7. **Networking / commands** — datapack `/reload`, then confirm loot pools are still full size (the
   H-4 regression test).
8. **Command permissions** (H-8) — from a **non-op** account, confirm `/duality debug forcewave`,
   `/duality event start` and `/duality alignment` are all rejected. This must be checked in a real
   session because the bug was registration-order-dependent and cannot be reasoned about statically.
9. **Presence cleanup** (H-9) — spawn a Rare+ mob to create a presence, walk away until it despawns
   (or `/kill` it), and confirm the ambience/presence state ends rather than persisting.

**Two APIs introduced this sprint could not be compile-checked and are the highest-probability
compile failures:**
- `EntityLeaveLevelEvent` — **verified by precedent.** Seven existing files import
  `net.minecraftforge.event.entity.EntityLeaveLevelEvent`, and the new handler's accessor idiom
  matches `ElementStorageManager` exactly.
- `ServerLevel.getAllEntities()` — **UNVERIFIED.** No in-repo precedent exists, no Minecraft sources
  jar is available offline, and web lookup was blocked by the same outage. This is the correct
  1.20.1 `ServerLevel` API to my knowledge, but **check this line first if the build fails**
  (`elite/EliteManager.java:126`). If it does not resolve, the fix is to bound the scan to loaded
  chunks around players rather than to restore the unbounded AABB.

---

## 7. Performance Impact

All net-positive; no change adds per-tick cost.

- **C-2** removes a ~268M-section-column sweep running once per second per loaded level. This is the
  single largest win in the sprint.
- **C-3 / H-5** stop unbounded growth of a per-tick-iterated map. Previously every elite ever spawned
  added a permanent entry to `onServerTick`'s iteration; the cost grew monotonically with session
  length and never recovered.
- **M-1** removes 5 attribute mutations per tick per relic-wearing player, and the attribute-sync
  packet churn (~20/sec/player) they generated.
- **M-2** removes two `LOGGER.info` calls that fired on every XP drop in the world, and adds two
  early returns that skip the handler entirely for the common case.
- **M-7** halves elite particle emission — a client-side framerate win, not just a visual one.
- **C-1** adds one `LivingDropsEvent` subscriber that early-returns on the first branch for any mob
  without a rarity tag, i.e. nearly all of them. Negligible.

---

## 8. Remaining Technical Debt

1. **No test coverage anywhere.** CodeGraph reported "no covering tests found" for every symbol
   touched this sprint. With no compile and no tests, correctness currently rests entirely on
   review.
2. **Two parallel loot systems.** The Loot Framework (`LootRegistry` / `LootManager` /
   `LootDefinition`) describes loot but cannot spawn it; `MobRarityLoot` spawns it but does not
   consult the framework. C-1 was fixed with the minimal bridge, per the "no rewrites, no
   duplication" constraint — but the item pools in `MobRarityLoot` are hardcoded Java lists while
   the framework is data-driven. Reconciling these is a design decision, not a bug fix.
3. **`MobRarity` still carries weight constants** that `MobRarityEvents.rollRarity()` no longer
   reads (it uses `DualityConfig`). They are retained because `ThreatTier` delegates stat multipliers
   through the backing `MobRarity`, and `MobRarity.roll(double)` survives as a legacy helper.
4. **`EliteManager.isAbilityReady(UUID, String, int)`** approximates game ticks from
   `System.currentTimeMillis() / 50`. That is wall-clock, not game time — it diverges under server
   lag and does not pause with the game. Not touched this sprint (out of scope, no reported symptom).
5. **`profileCache` in `EliteManager` is never evicted.** Bounded by the number of distinct elite
   profiles, so it is a ceiling rather than a leak, but it survives datapack reloads and could serve
   a stale profile after content changes.
6. **No shared teardown contract for entity-keyed runtime state.** Three separate subsystems were
   found this sprint keying state by entity UUID with `LivingDeathEvent` as their only teardown path
   (C-3, H-5, H-9). Each was fixed individually with its own `EntityLeaveLevelEvent` handler, which
   is correct and minimal, but nothing prevents the fourth instance. A single shared helper — or at
   minimum a documented convention — would make the pattern hard to get wrong. Deliberately not
   introduced this sprint: it is an architectural addition, and the standing constraint is to
   maintain the current architecture, not extend it during a stabilization pass.

---

## 9. Deferred Issues

| ID | Item | Why deferred |
|----|------|--------------|
| L-1 | `WorldEventManager` TEMPORARY debug hooks | Removing them breaks `DebugCommands`, which is the fastest route to the runtime validation this sprint still owes. Self-documented with a removal condition. |
| L-2 | Blood Moon red moon texture | Needs a new sky-renderer hook — new rendering work, not stabilization. Sky colour, fog and tint are fixed. |
| L-3 | Unused import in `EffectStateStore` | Cosmetic. |
| — | Debt items 2–5 in §8 | Each is either a design decision or has no reported symptom. |

---

## 10. Sprint 37 Recommendations

**Blocking, before any new work:**

1. **Run `./gradlew compileJava` and fix whatever it reports.** Check
   `EliteManager.java:126` (`getAllEntities()`) first. Nothing in Sprint 35 or Sprint 36 has been
   compiled.
2. **Execute the §6 validation checklist in full.** Six of the seven items are direct regression
   tests for fixes made here.

**Then, in priority order:**

3. Finish the Phase 0 audit for the subsystems listed in §8.6.
4. Decide the loot architecture (debt item 2) before adding content that depends on either half.
   Adding tiers or pools while two parallel systems exist will double the cost of unifying later.
5. Introduce a minimal test harness. Every fix in this sprint was a reasoning-only verification;
   that does not scale, and the "no covering tests found" flag appeared on every symbol touched.
6. Convert `MobRarityLoot`'s hardcoded pools to data-driven definitions once item 4 is decided.
7. Blood Moon red moon (L-2) as a self-contained visual task.

**Process note:** this sprint's fixes are, in the author's assessment, sound — each was traced to a
root cause, and each was checked against in-repo precedent before being written. But *assessment is
not verification*. Treat every item above as provisional until item 1 passes.
