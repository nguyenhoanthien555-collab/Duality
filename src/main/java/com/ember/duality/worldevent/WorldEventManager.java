package com.ember.duality.worldevent;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.threat.ThreatEvents;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Single authority for world event lifecycle management.
 *
 * Responsibilities:
 * - Creating events (INACTIVE → PREPARING)
 * - Starting events (PREPARING → ACTIVE)
 * - Finishing events (ACTIVE → ENDING → FINISHED)
 * - Aborting events (any → FAILED)
 * - Cleaning up terminal events
 * - Firing WorldEventEvents on every state transition
 *
 * Auto-wired to:
 * - EncounterEvents.Started → trigger world events for encounters
 * - EncounterEvents.Ended → finish encounter-driven world events
 * - ThreatEvents.Assigned → trigger world events for Godlike entities
 * (The PresenceEvents.Created bridge was removed 2026-09-14 at the owner's request —
 * see the AUTO-CREATION FROM PRESENCE EVENTS note below.)
 *
 * Does NOT handle: weather, particles, music, fog, dialogue, rewards,
 * loot, boss mechanics, shaders, screen shake, or any visual output.
 * Those systems subscribe to WorldEventEvents.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 08_WORLD_EVENTS.md §4 — Global Events
 * 01_CORE_FRAMEWORK.md §5-6 — Event-Driven Architecture & Data Ownership
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class WorldEventManager {

    /** All events keyed by event ID. Terminal events hang around until cleanup. */
    static final Map<UUID, ActiveWorldEvent> events = new ConcurrentHashMap<>();

    /** Encounter ID → world event ID. */
    static final Map<UUID, UUID> encounterEvents = new ConcurrentHashMap<>();

    /** Presence ID → world event ID. */
    static final Map<UUID, UUID> presenceEvents = new ConcurrentHashMap<>();

    /**
     * Wall-clock milliseconds when each terminal event reached its final state.
     *
     * <p>Sprint 36: this was documented as game-time ticks, but both the writer ({@link #beginEnding})
     * and the reader (the retention sweep in {@link #onServerTick}) use
     * {@code System.currentTimeMillis()}. The arithmetic is consistent — the sweep converts
     * {@link #TERMINAL_RETENTION_TICKS} to milliseconds before comparing — so this was a comment
     * defect only. Corrected rather than switching the unit: retention here is a UI grace period for
     * clients to finish their end-of-event presentation, which should track real time and not stall
     * when the server ticks slowly.
     */
    static final Map<UUID, Long> terminalTimestamps = new ConcurrentHashMap<>();

    /** Retention window for a terminal event, expressed in ticks; converted to ms at the comparison. */
    private static final long TERMINAL_RETENTION_TICKS = 200L; // 10 seconds

    /** Tick counter for periodic trigger evaluation. */
    private static int periodicTickCounter;

    /** Per-profile trigger check counter: profile ID → last evaluated tick. */
    private static final Map<ResourceLocation, Integer> lastTriggerCheck = new ConcurrentHashMap<>();

    /** Entity classes excluded from wave spawning. */
    private static final Set<Class<?>> WAVE_EXCLUDED_TYPES = Set.of(
            net.minecraft.world.entity.boss.enderdragon.EnderDragon.class,
            net.minecraft.world.entity.boss.wither.WitherBoss.class,
            net.minecraft.world.entity.monster.warden.Warden.class
    );

    private WorldEventManager() {}

    // ===== LIFECYCLE =====

    /**
     * Register a new world event in PREPARING state.
     * Fires WorldEventEvents.Created.
     * Returns the event ID.
     */
    public static UUID create(WorldEventContext context) {
        UUID id = context.getEventId();
        ActiveWorldEvent awe = new ActiveWorldEvent(context, WorldEventState.PREPARING);
        events.put(id, awe);

        if (context.getEncounterId() != null) {
            encounterEvents.put(context.getEncounterId(), id);
        }
        if (context.getPresenceId() != null) {
            presenceEvents.put(context.getPresenceId(), id);
        }

        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.Created(context));
        Duality.LOGGER.debug("WorldEvent created: {} type={} threat={}",
                id, context.getEventType(), context.getThreatTier());
        return id;
    }

    /** Transition PREPARING → ACTIVE. Fires Started + StateChanged. */
    public static void start(UUID eventId) {
        ActiveWorldEvent awe = events.get(eventId);
        if (awe == null || awe.state != WorldEventState.PREPARING) return;

        WorldEventState old = awe.state;
        awe.state = WorldEventState.ACTIVE;
        WorldEventContext ctx = awe.context;

        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.StateChanged(ctx, old, WorldEventState.ACTIVE));
        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.Started(ctx));
        Duality.LOGGER.debug("WorldEvent started: {}", eventId);
    }

    /** Begin ending sequence: ACTIVE → ENDING. Fires StateChanged. */
    public static void beginEnding(UUID eventId) {
        ActiveWorldEvent awe = events.get(eventId);
        if (awe == null || awe.state != WorldEventState.ACTIVE) return;

        WorldEventState old = awe.state;
        awe.state = WorldEventState.ENDING;
        WorldEventContext ctx = awe.context;

        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.StateChanged(ctx, old, WorldEventState.ENDING));
        Duality.LOGGER.debug("WorldEvent ending: {}", eventId);
    }

    /** Complete normally: transitions to FINISHED. Fires StateChanged + Ended. */
    public static void finish(UUID eventId) {
        ActiveWorldEvent awe = events.get(eventId);
        if (awe == null) return;
        if (awe.state.isTerminal()) return;

        // If still active, go through ENDING first
        if (awe.state == WorldEventState.ACTIVE) {
            beginEnding(eventId);
            awe = events.get(eventId);
        }

        terminate(awe, WorldEventState.FINISHED);
    }

    /** Abort externally: transitions to FAILED. Fires StateChanged + Ended. */
    public static void abort(UUID eventId, String reason) {
        ActiveWorldEvent awe = events.get(eventId);
        if (awe == null || awe.state.isTerminal()) return;

        Duality.LOGGER.debug("WorldEvent aborted: {} reason={}", eventId, reason);
        terminate(awe, WorldEventState.FAILED);
    }

    private static void terminate(ActiveWorldEvent awe, WorldEventState terminalState) {
        WorldEventState old = awe.state;
        awe.state = terminalState;
        WorldEventContext ctx = awe.context;
        UUID id = ctx.getEventId();

        // Both ids are nullable: only encounter- and presence-driven events carry them. Periodic
        // events and godlike_arrival carry neither, and ConcurrentHashMap.remove(null) throws.
        if (ctx.getEncounterId() != null) encounterEvents.remove(ctx.getEncounterId());
        if (ctx.getPresenceId() != null) presenceEvents.remove(ctx.getPresenceId());
        terminalTimestamps.put(id, System.currentTimeMillis());

        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.StateChanged(ctx, old, terminalState));
        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.Ended(ctx, terminalState));

        // Loot + Codex completion wiring for successful events
        if (terminalState == WorldEventState.FINISHED) {
            String profileIdStr = ctx.getMetadata("profile_id", String.class);
            if (profileIdStr != null) {
                WorldEventProfile profile = WorldEventRegistry.get(new ResourceLocation(profileIdStr));
                if (profile != null) {
                    // Codex — unlock for all players within the event radius
                    if (profile.getCodexEntryId() != null && !profile.getCodexEntryId().isEmpty()) {
                        net.minecraft.server.MinecraftServer server =
                                ServerLifecycleHooks.getCurrentServer();
                        if (server != null) {
                            for (net.minecraft.server.level.ServerLevel sl : server.getAllLevels()) {
                                if (sl.dimension().location().equals(ctx.getDimension())) {
                                    for (net.minecraft.server.level.ServerPlayer sp :
                                            sl.getPlayers(p -> p.distanceToSqr(
                                                    ctx.getCenter().getX(), ctx.getCenter().getY(),
                                                    ctx.getCenter().getZ()) <= ctx.getRadius() * ctx.getRadius())) {
                                        CodexAPI.unlock(sp, profile.getCodexEntryId(),
                                                CodexDiscoveryState.DISCOVERED,
                                                "world_event_completed", profile.getThreatTier());
                                    }
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }

        Duality.LOGGER.debug("WorldEvent terminated: {} state={}", id, terminalState);
    }

    // ===== TICK-DRIVEN UPDATES =====

    /** Handle duration-based transitions, wave spawning, and cleanup. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        periodicTickCounter++;
        evaluatePeriodicTriggers();
        tickRuntimeEvents();

        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, ActiveWorldEvent> entry : events.entrySet()) {
            ActiveWorldEvent awe = entry.getValue();
            UUID eventId = entry.getKey();

            if (awe.state == WorldEventState.ENDING) {
                terminate(awe, WorldEventState.FINISHED);
                continue;
            }

            if (awe.state != WorldEventState.ACTIVE) continue;

            awe.elapsedTicks++;

            // Look up profile for duration/wave data
            String profileIdStr = awe.context.getMetadata("profile_id", String.class);
            WorldEventProfile profile = null;
            if (profileIdStr != null) {
                profile = WorldEventRegistry.get(new ResourceLocation(profileIdStr));
            }

            // Duration expiry: ACTIVE → ENDING
            if (profile != null && profile.getDurationTicks() > 0
                    && awe.elapsedTicks >= profile.getDurationTicks()) {
                beginEnding(eventId);
                continue;
            }

            // Wave spawning
            if (profile != null && profile.getWaveConfig().hasWaves()) {
                tickWaves(awe, profile.getWaveConfig());
            }
        }

        // Cleanup terminal events past retention
        List<UUID> toRemove = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : terminalTimestamps.entrySet()) {
            if (now - entry.getValue() >= TERMINAL_RETENTION_TICKS * 50L) {
                toRemove.add(entry.getKey());
            }
        }
        for (UUID id : toRemove) {
            events.remove(id);
            terminalTimestamps.remove(id);
        }
    }

    /**
     * Drive the code-registered Living World events.
     *
     * <p>{@link WorldEventRegistry#tickActiveEvents} had no caller anywhere, so
     * {@link DualityWorldEvent#tick} never ran: the four events started, announced themselves, and
     * then froze — no per-tick effects, no duration countdown, no end. This is their tick source.
     *
     * <p>Each active event is ticked once, in the level it was started in. {@code tick} takes a
     * level, so ticking every dimension would advance one event several times per server tick and
     * apply its effects where it is not running.
     */
    private static void tickRuntimeEvents() {
        net.minecraft.server.MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (net.minecraft.server.level.ServerLevel sl : server.getAllLevels()) {
            WorldEventRegistry.tickActiveEvents(sl);
        }
    }

    private static void tickWaves(ActiveWorldEvent awe, WorldEventProfile.WaveConfig waves) {
        if (awe.wavesSpawned >= waves.waveCount()) return;

        int ticksPerWave = waves.intervalTicks();
        if (ticksPerWave <= 0) ticksPerWave = 200; // default 10 seconds

        int expectedWaves = awe.elapsedTicks / ticksPerWave;
        expectedWaves = Math.min(expectedWaves, waves.waveCount());

        while (awe.wavesSpawned < expectedWaves) {
            spawnWave(awe, waves);
            awe.wavesSpawned++;
        }
    }

    private static void spawnWave(ActiveWorldEvent awe, WorldEventProfile.WaveConfig waves) {
        String mobType = waves.mobType();
        int count = waves.mobCount();
        if (mobType == null || mobType.isEmpty() || count <= 0) return;

        ResourceLocation mobRl = new ResourceLocation(mobType);
        net.minecraft.world.entity.EntityType<?> type =
                net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(mobRl);
        if (type == null) {
            Duality.LOGGER.warn("WorldEvent wave: unknown mob type {}", mobType);
            return;
        }

        net.minecraft.server.level.ServerLevel level = null;
        net.minecraft.server.MinecraftServer server =
                net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (net.minecraft.server.level.ServerLevel sl : server.getAllLevels()) {
                if (sl.dimension().location().equals(awe.context.getDimension())) {
                    level = sl;
                    break;
                }
            }
        }

        if (level == null) return;

        // Forge's getBaseClass() is a stub - it returns Entity.class, the erased generic bound,
        // for every entity type, so class checks against it see nothing (this seam rejected
        // every wave mob in the game, blood moon zombies included). Probe a real instance
        // instead: its runtime class is what the guards below actually want.
        net.minecraft.world.entity.Entity probe = type.create(level);
        Class<?> actualClass = probe != null ? probe.getClass() : null;

        // Boss-type guard — loudly reject, don't silently spawn
        if (actualClass != null) {
            for (Class<?> excluded : WAVE_EXCLUDED_TYPES) {
                if (excluded.isAssignableFrom(actualClass) || excluded == actualClass) {
                    if (probe != null) probe.discard();
                    Duality.LOGGER.error("WorldEvent wave REJECTED: mob type {} is excluded (boss). "
                            + "Profile '{}' waveMobType config.", mobType, awe.context.getEventType());
                    return;
                }
            }
        }

        // waveMobType is arbitrary JSON. A non-Mob entity type (an arrow, an item, a boat) resolves
        // fine above and would throw ClassCastException out of the server tick on every tick, since
        // wavesSpawned is only incremented after a successful return. Reject it like the boss guard.
        if (actualClass == null
                || !net.minecraft.world.entity.Mob.class.isAssignableFrom(actualClass)) {
            if (probe != null) probe.discard();
            Duality.LOGGER.error("WorldEvent wave REJECTED: mob type {} is not a Mob. "
                    + "Profile '{}' waveMobType config.", mobType, awe.context.getEventType());
            return;
        }

        net.minecraft.core.BlockPos center = awe.context.getCenter();
        for (int i = 0; i < count; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dist = awe.context.getRadius() * (0.3 + level.random.nextDouble() * 0.7);
            double x = center.getX() + Math.cos(angle) * dist;
            double z = center.getZ() + Math.sin(angle) * dist;
            int bx = net.minecraft.util.Mth.floor(x);
            int bz = net.minecraft.util.Mth.floor(z);
            int surfaceY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
            double y = center.getY();
            if (Math.abs(surfaceY - center.getY()) <= 24) {
                y = surfaceY;
            } else {
                for (int dy = -6; dy <= 6; dy++) {
                    var pos = new net.minecraft.core.BlockPos(bx, center.getY() + dy, bz);
                    if (level.getBlockState(pos.below()).isSolidRender(level, pos.below())
                            && level.getBlockState(pos).isAir()
                            && level.getBlockState(pos.above()).isAir()) {
                        y = pos.getY();
                        break;
                    }
                }
            }

            net.minecraft.world.entity.Entity created = type.create(level);
            if (created instanceof net.minecraft.world.entity.Mob mob) {
                mob.moveTo(x, y, z, level.random.nextFloat() * 360f, 0f);
                // Route through Forge spawn event so MobRarityEvents/rollElite() fire
                net.minecraftforge.event.ForgeEventFactory.onFinalizeSpawn(mob, level,
                        level.getCurrentDifficultyAt(mob.blockPosition()),
                        net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
                level.addFreshEntity(mob);
            }
        }
        Duality.LOGGER.debug("WorldEvent wave {} spawned: {}x {}",
                awe.wavesSpawned + 1, count, mobType);
    }

    private static void evaluatePeriodicTriggers() {
        for (WorldEventProfile profile : WorldEventRegistry.getAll()) {
            if (!"periodic".equals(profile.getTriggerType())) continue;
            if (profile.getTriggerIntervalTicks() <= 0) continue;

            ResourceLocation id = profile.getEventId();
            int lastCheck = lastTriggerCheck.getOrDefault(id, 0);
            if (periodicTickCounter - lastCheck < profile.getTriggerIntervalTicks()) continue;

            lastTriggerCheck.put(id, periodicTickCounter);

            // Prevent stacking — don't fire if already active
            if (WorldEventAPI.isEventTypeActive(profile.getEventId())) continue;

            double roll = ThreadLocalRandom.current().nextDouble();
            if (roll >= profile.getTriggerChance()) continue;

            net.minecraft.core.BlockPos center = resolveCenter(profile);
            if (center == null) {
                Duality.LOGGER.warn("Periodic event {}: could not resolve center (strategy={})",
                        id, profile.getCenterStrategy());
                continue;
            }

            WorldEventContext ctx = WorldEventContext.builder()
                    .eventType(profile.getEventId())
                    .threatTier(profile.getThreatTier())
                    .dimension(new ResourceLocation("overworld"))
                    .center(center)
                    .radius(profile.getRadius())
                    .startTime(System.currentTimeMillis())
                    .putMetadata("profile_id", profile.getEventId().toString())
                    .build();
            UUID eventId = create(ctx);
            start(eventId);
            Duality.LOGGER.info("Periodic world event triggered: {} at {}", id, center);
        }
    }

    private static net.minecraft.core.BlockPos resolveCenter(WorldEventProfile profile) {
        String strategy = profile.getCenterStrategy();
        net.minecraft.server.MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;

        if ("world_spawn".equals(strategy)) {
            net.minecraft.server.level.ServerLevel overworld = server.getLevel(
                    net.minecraft.world.level.Level.OVERWORLD);
            if (overworld == null) return null;
            return overworld.getSharedSpawnPos();
        }
        // "player_random" (default): pick a random online player in the overworld
        for (net.minecraft.server.level.ServerLevel sl : server.getAllLevels()) {
            if (sl.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
                java.util.List<net.minecraft.server.level.ServerPlayer> players = sl.players();
                if (players.isEmpty()) return sl.getSharedSpawnPos();
                return players.get(ThreadLocalRandom.current().nextInt(players.size())).blockPosition();
            }
        }
        return new net.minecraft.core.BlockPos(0, 64, 0);
    }

    // ===== AUTO-CREATION FROM PRESENCE EVENTS =====
    //
    // Removed 2026-09-14 at the owner's request: this bridge turned every DANGER+ Presence
    // (which every EPIC/LEGENDARY natural spawn creates) into a full presence_surge world
    // event — toast, storm sound and blood-moon VFX, three of them in the owner's first 73
    // seconds of play. The Presence system itself stays (internal threat sensing and the
    // codex bookkeeping read it); it just no longer surfaces as world events.

    // ===== AUTO-CREATION FROM ENCOUNTER EVENTS =====

    /** Legendary+ encounters create world events automatically. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        if (!event.getContext().getThreatTier().isAtLeast(ThreatTier.LEGENDARY)) return;

        WorldEventProfile profile = WorldEventRegistry.getByEventType("encounter_eruption");
        if (profile == null) return; // Content not loaded — skip gracefully

        WorldEventContext ctx = WorldEventContext.builder()
                .eventType(profile.getEventId())
                .encounterId(event.getContext().getEncounterId())
                .threatTier(event.getContext().getThreatTier())
                .dimension(event.getContext().getDimension())
                .center(event.getContext().getOrigin())
                .radius(64.0)
                .startTime(System.currentTimeMillis())
                .putMetadata("profile_id", profile.getEventId().toString())
                .putMetadata("encounter_type", event.getContext().getEncounterType().toString())
                .build();
        UUID eventId = create(ctx);
        start(eventId);
    }

    /** When an encounter ends, finish or abort its world event. */
    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        UUID worldEventId = encounterEvents.get(event.getContext().getEncounterId());
        if (worldEventId == null) return;

        if (event.isVictory()) {
            finish(worldEventId);
        } else {
            abort(worldEventId, "Encounter ended in " + event.getFinalState());
        }
    }

    // ===== AUTO-CREATION FROM THREAT EVENTS =====

    /** Godlike entity spawns trigger a world event. */
    @SubscribeEvent
    public static void onThreatAssigned(ThreatEvents.Assigned event) {
        if (event.getThreatTier() != ThreatTier.GODLIKE) return;

        WorldEventProfile profile = WorldEventRegistry.getByEventType("godlike_arrival");
        if (profile == null) return; // Content not loaded — skip gracefully

        WorldEventContext ctx = WorldEventContext.builder()
                .eventType(profile.getEventId())
                .threatTier(ThreatTier.GODLIKE)
                .dimension(event.getEntity().level().dimension().location())
                .center(event.getEntity().blockPosition())
                .radius(128.0)
                .startTime(System.currentTimeMillis())
                .putMetadata("profile_id", profile.getEventId().toString())
                .putMetadata("entity_name", event.getEntity().getName().getString())
                .putMetadata("entity_uuid", event.getEntity().getUUID().toString())
                .build();
        UUID eventId = create(ctx);
        start(eventId);
    }

    // ===== AUTO-CLEANUP =====

    /** Clean up all events on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (UUID id : new ArrayList<>(events.keySet())) {
            abort(id, "Server stopping");
        }
        events.clear();
        encounterEvents.clear();
        presenceEvents.clear();
        terminalTimestamps.clear();

        // Both are static and outlive the server. Left stale, periodicTickCounter continues from the
        // previous world while lastTriggerCheck still holds its stamps, so every periodic profile is
        // already past its interval and rolls on the first tick of the next world loaded.
        lastTriggerCheck.clear();
        periodicTickCounter = 0;

        // Same reasoning for the code-registered events, which are static instances.
        WorldEventRegistry.resetRuntimeEvents();
    }

    // ===== TEMPORARY DEBUG HOOKS — REMOVE WITH DebugCommands.java =====
    // Exposes private methods for live-verification testing only.
    // These should be reverted to private when DebugCommands.java is deleted.

    /** TEMPORARY: Expose spawnWave for the /duality debug forcewave command. */
    public static void debugSpawnWave(WorldEventContext ctx, WorldEventProfile.WaveConfig waves) {
        ActiveWorldEvent awe = new ActiveWorldEvent(ctx, WorldEventState.ACTIVE);
        spawnWave(awe, waves);
    }

    /** TEMPORARY: Expose resolveCenter for the /duality debug forceperiodic command. */
    public static net.minecraft.core.BlockPos debugResolveCenter(WorldEventProfile profile) {
        return resolveCenter(profile);
    }

    // ===== INNER TYPE =====

    static class ActiveWorldEvent {
        final WorldEventContext context;
        WorldEventState state;
        int elapsedTicks;
        int wavesSpawned;

        ActiveWorldEvent(WorldEventContext context, WorldEventState state) {
            this.context = context;
            this.state = state;
        }
    }
}
