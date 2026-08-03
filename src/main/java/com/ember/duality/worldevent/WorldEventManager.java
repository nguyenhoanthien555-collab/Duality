package com.ember.duality.worldevent;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.loot.LootManager;
import com.ember.duality.loot.LootResult;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.threat.ThreatEvents;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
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
 * - PresenceEvents.Created → trigger world events for overwhelming presence
 * - EncounterEvents.Started → trigger world events for encounters
 * - EncounterEvents.Ended → finish encounter-driven world events
 * - ThreatEvents.Assigned → trigger world events for Godlike entities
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

    /** Game-time ticks when each terminal event reached its final state. */
    static final Map<UUID, Long> terminalTimestamps = new ConcurrentHashMap<>();

    /** Ticks to retain a terminal event before cleanup. */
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

        encounterEvents.remove(ctx.getEncounterId());
        presenceEvents.remove(ctx.getPresenceId());
        terminalTimestamps.put(id, System.currentTimeMillis());

        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.StateChanged(ctx, old, terminalState));
        MinecraftForge.EVENT_BUS.post(new WorldEventEvents.Ended(ctx, terminalState));

        // Loot + Codex completion wiring for successful events
        if (terminalState == WorldEventState.FINISHED) {
            String profileIdStr = ctx.getMetadata("profile_id", String.class);
            if (profileIdStr != null) {
                WorldEventProfile profile = WorldEventRegistry.get(new ResourceLocation(profileIdStr));
                if (profile != null) {
                    // Loot
                    if (!profile.getLootTags().isEmpty()) {
                        List<LootResult> results = LootManager.generateFromTags(
                                profile.getLootTags(), profile.getThreatTier());
                        for (LootResult result : results) {
                            MinecraftForge.EVENT_BUS.post(
                                    new com.ember.duality.loot.LootEvents.LootGenerated(result, null));
                        }
                    }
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

        // Boss-type guard — loudly reject, don't silently spawn
        for (Class<?> excluded : WAVE_EXCLUDED_TYPES) {
            if (excluded.isAssignableFrom(type.getBaseClass()) || excluded == type.getBaseClass()) {
                Duality.LOGGER.error("WorldEvent wave REJECTED: mob type {} is excluded (boss). "
                        + "Profile '{}' waveMobType config.", mobType, awe.context.getEventType());
                return;
            }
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

        net.minecraft.core.BlockPos center = awe.context.getCenter();
        for (int i = 0; i < count; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dist = awe.context.getRadius() * (0.3 + level.random.nextDouble() * 0.7);
            double x = center.getX() + Math.cos(angle) * dist;
            double z = center.getZ() + Math.sin(angle) * dist;
            double y = center.getY();

            net.minecraft.world.entity.Mob mob = (net.minecraft.world.entity.Mob) type.create(level);
            if (mob != null) {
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

    /** Overwhelming presence triggers a world event. */
    @SubscribeEvent
    public static void onPresenceCreated(PresenceEvents.Created event) {
        if (event.getContext().getLevel().ordinal() < 2) return; // DANGER or higher only

        WorldEventProfile profile = WorldEventRegistry.getByEventType("presence_surge");
        if (profile == null) return; // Content not loaded — skip gracefully

        WorldEventContext ctx = WorldEventContext.builder()
                .eventType(profile.getEventId())
                .presenceId(event.getContext().getPresenceId())
                .threatTier(event.getContext().getThreatTier())
                .dimension(event.getContext().getDimension())
                .center(event.getContext().getOrigin())
                .radius(event.getContext().getRadius())
                .startTime(System.currentTimeMillis())
                .putMetadata("profile_id", profile.getEventId().toString())
                .putMetadata("presence_level", event.getContext().getLevel().name())
                .build();
        create(ctx);
    }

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
