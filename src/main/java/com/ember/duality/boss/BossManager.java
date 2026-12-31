package com.ember.duality.boss;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for boss lifecycle management.
 *
 * Responsibilities:
 * - Registering active boss instances
 * - State transitions (SPAWNING â†’ IDLE â†’ ENGAGED â†’ ... â†’ DEFEATED â†’ DESPAWNING)
 * - Phase transitions (PHASE_1 â†’ PHASE_2 â†’ PHASE_3 â†’ FINAL)
 * - Publishing BossEvents on every state and phase change
 * - Cleanup on boss death, encounter end, server stop
 *
 * Does NOT handle: combat AI, attack execution, animations, particles,
 * music playback, loot generation, dialogue, or any boss-specific behavior.
 * Those systems subscribe to BossEvents.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md Â§5-6 â€” Encounter Structure, Phase Design
 * 01_CORE_FRAMEWORK.md Â§5-6 â€” Event-Driven Architecture, Data Ownership
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class BossManager {

    /** Boss entity UUID â†’ active boss state. */
    static final Map<UUID, ActiveBoss> active = new ConcurrentHashMap<>();

    /** Defeated boss timestamps (game ticks) for retention-then-cleanup. */
    private static final Map<UUID, Long> defeatedTimestamps = new ConcurrentHashMap<>();
    private static final long TERMINAL_RETENTION_TICKS = 200; // 10 seconds in ticks

    private BossManager() {}

    // ===== LIFECYCLE =====

    /** Register a boss as active. Fires BossSpawned. Idempotent â€” skips if already registered. */
    public static void spawn(BossContext context) {
        UUID id = context.getBossUuid();
        if (active.containsKey(id)) return;

        ActiveBoss ab = new ActiveBoss(context);
        active.put(id, ab);

        MinecraftForge.EVENT_BUS.post(new BossEvents.BossSpawned(context));
        Duality.LOGGER.debug("Boss spawned: {} profile={}", id, context.getProfile().getBossId());
    }

    /** Transition boss to a new state. Fires BossStateChanged + specific event. */
    public static void setState(UUID bossUuid, BossState newState) {
        ActiveBoss ab = active.get(bossUuid);
        if (ab == null) return;
        BossState old = ab.context.getState();
        if (old == newState) return;

        BossContext newCtx = ab.context.toBuilder().state(newState).build();
        ab.context = newCtx;

        MinecraftForge.EVENT_BUS.post(new BossEvents.BossStateChanged(newCtx, old, newState));
        Duality.LOGGER.debug("Boss state: {} {}â†’{}", bossUuid, old, newState);

        // Fire specific transition events
        switch (newState) {
            case ENGAGED -> MinecraftForge.EVENT_BUS.post(new BossEvents.BossEncounterStarted(newCtx));
            case ENRAGED -> MinecraftForge.EVENT_BUS.post(new BossEvents.BossEnraged(newCtx, "threshold"));
            case DEFEATED -> MinecraftForge.EVENT_BUS.post(new BossEvents.BossDefeated(newCtx));
            case DESPAWNING -> {}
        }
    }

    /** Transition boss to a new phase. Fires BossPhaseChanged. */
    public static void setPhase(UUID bossUuid, ResourceLocation newPhase) {
        ActiveBoss ab = active.get(bossUuid);
        if (ab == null) return;
        ResourceLocation old = ab.context.getPhase();
        if (old.equals(newPhase)) return;

        BossContext newCtx = ab.context.toBuilder().phase(newPhase).build();
        ab.context = newCtx;

        MinecraftForge.EVENT_BUS.post(new BossEvents.BossPhaseChanged(newCtx, old, newPhase));
        Duality.LOGGER.debug("Boss phase: {} {}â†’{}", bossUuid, old, newPhase);

        // Auto-set TRANSITION state during phase changes
        if (ab.context.getState() == BossState.ENGAGED || ab.context.getState() == BossState.ENRAGED) {
            setState(bossUuid, BossState.TRANSITION);
        }
    }

    /** Update boss HP in the context. */
    public static void setHp(UUID bossUuid, float currentHp, float maxHp) {
        ActiveBoss ab = active.get(bossUuid);
        if (ab == null) return;
        ab.context = ab.context.toBuilder().currentHp(currentHp).maxHp(maxHp).build();
    }

    /** Record an encounter ID association. */
    public static void setEncounter(UUID bossUuid, UUID encounterId) {
        ActiveBoss ab = active.get(bossUuid);
        if (ab == null) return;
        ab.context = ab.context.toBuilder().encounterId(encounterId).build();
    }

    /** Add a participant to the boss context. */
    public static void addParticipant(UUID bossUuid, UUID playerId) {
        ActiveBoss ab = active.get(bossUuid);
        if (ab == null) return;
        Set<UUID> updated = new HashSet<>(ab.context.getParticipants());
        updated.add(playerId);
        ab.context = ab.context.toBuilder().participants(updated).build();
    }

    /** Remove a boss instance. Fires BossDespawned. */
    public static void despawn(UUID bossUuid, String reason) {
        ActiveBoss ab = active.remove(bossUuid);
        if (ab == null) return;

        // Transition to DESPAWNING first
        BossContext finalCtx = ab.context.toBuilder().state(BossState.DESPAWNING).build();
        MinecraftForge.EVENT_BUS.post(new BossEvents.BossStateChanged(finalCtx, ab.context.getState(), BossState.DESPAWNING));
        MinecraftForge.EVENT_BUS.post(new BossEvents.BossDespawned(finalCtx, reason));
        Duality.LOGGER.debug("Boss despawned: {} reason={}", bossUuid, reason);
    }

    // ===== QUERIES =====

    /** Get the full context for an active boss, or null. */
    public static BossContext getContext(UUID bossUuid) {
        ActiveBoss ab = active.get(bossUuid);
        return ab != null ? ab.context : null;
    }

    /** Get all active boss contexts. */
    public static List<BossContext> getAllContexts() {
        return active.values().stream().map(ab -> ab.context).toList();
    }

    /** Returns true if the entity UUID belongs to an active boss. */
    public static boolean isActive(UUID bossUuid) {
        return active.containsKey(bossUuid);
    }

    // ===== AUTO-WIRING =====

    /** Auto-wire boss to encounter. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        // Find boss entities in the encounter and link them
        for (UUID entityId : event.getContext().getEntityIds()) {
            ActiveBoss ab = active.get(entityId);
            if (ab != null) {
                setEncounter(entityId, event.getContext().getEncounterId());
                // Add participants
                for (UUID pid : event.getContext().getParticipantIds()) {
                    addParticipant(entityId, pid);
                }
                // Transition to ENGAGED
                if (ab.context.getState() == BossState.IDLE) {
                    setState(entityId, BossState.ENGAGED);
                }
            }
        }
    }

    /** Auto-defeat bosses when their entity dies. */
    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        LivingEntity entity = event.getEntity();
        ActiveBoss ab = active.get(entity.getUUID());
        if (ab != null && ab.context.getState().isActive()) {
            // Ensure killer and nearby non-spectator players are credited as participants before
            // BossDefeated fires so vanilla bosses (Wither/Dragon/Warden) always credit progression.
            if (event.getSource().getEntity() instanceof ServerPlayer killer) {
                addParticipant(entity.getUUID(), killer.getUUID());
            } else if (event.getSource().getDirectEntity() instanceof ServerPlayer directKiller) {
                addParticipant(entity.getUUID(), directKiller.getUUID());
            }
            if (entity.level() instanceof ServerLevel sl) {
                for (Player p : sl.players()) {
                    if (!p.isSpectator() && p.distanceToSqr(entity) < 64 * 64) {
                        addParticipant(entity.getUUID(), p.getUUID());
                    }
                }
            }
            setState(entity.getUUID(), BossState.DEFEATED);
            defeatedTimestamps.put(entity.getUUID(), entity.level().getGameTime());

            // Codex auto-unlock for nearby players
            if (entity.level() instanceof ServerLevel sl) {
                String bossId = ab.context.getProfile().getBossId().getPath();
                for (Player p : sl.players()) {
                    if (p.distanceToSqr(entity) < 64 * 64) {
                        CodexAPI.unlock(p, "bestiary." + bossId, CodexDiscoveryState.DISCOVERED,
                                "boss_kill", ab.context.getThreatTier());
                    }
                }
                // Loot beam
                double x = entity.getX(), y = entity.getY(), z = entity.getZ();
                for (int i = 0; i < 35; i++) {
                    sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            x + (Math.random()-0.5)*2, y + i*0.08, z + (Math.random()-0.5)*2,
                            1, 0, 0.1, 0, 0);
                }
                for (int i = 0; i < 20; i++) {
                    sl.sendParticles(ParticleTypes.END_ROD,
                            x, y + i*0.15, z, 1, 0.1, 0.05, 0.1, 0);
                }
                sl.playSound(null, entity.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 0.7f);

                // Spawn guaranteed unique boss crafting material
                if (entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss) {
                    entity.spawnAtLocation(com.ember.duality.registry.ModItems.WITHERED_HEART.get());
                } else if (entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) {
                    entity.spawnAtLocation(com.ember.duality.registry.ModItems.DRAGON_SOUL.get());
                } else if (entity instanceof net.minecraft.world.entity.monster.warden.Warden) {
                    entity.spawnAtLocation(com.ember.duality.registry.ModItems.ECHO_CORE.get());
                } else if (entity instanceof ArbiterProxyEntity) {
                    // Doc 09 §13.1: the TRANSCENDENT trio, every one of them, every time — the
                    // gate makes "every time" exactly once per world, so there is no repeat-kill
                    // branch to write and no currency to mint. One Fragment, one Memory, one
                    // Essence: single existence (§13.1) is the drop rule itself.
                    entity.spawnAtLocation(com.ember.duality.registry.ModItems.ARBITERS_FRAGMENT.get());
                    entity.spawnAtLocation(com.ember.duality.registry.ModItems.MEMORY_OF_THE_FIRST.get());
                    entity.spawnAtLocation(com.ember.duality.registry.ModItems.TRANSCENDENT_ESSENCE.get());
                }
            }
        }
    }

    /** Clean up boss entries when entity leaves the level (chunk unload, dimension change). */
    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        UUID id = event.getEntity().getUUID();
        ActiveBoss ab = active.get(id);
        if (ab == null) return;
        if (ab.context.getState().isTerminal()) return;

        // Boss left the level alive â€” despawn gracefully
        despawn(id, "entity_left_level");
        Duality.LOGGER.debug("BossManager: boss {} left level â€” despawned", id);
    }

    /** Periodic cleanup of defeated boss entries. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        long now = event.getServer().getTickCount();
        List<UUID> expired = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : defeatedTimestamps.entrySet()) {
            if (now - entry.getValue() >= TERMINAL_RETENTION_TICKS) {
                expired.add(entry.getKey());
            }
        }
        for (UUID id : expired) {
            defeatedTimestamps.remove(id);
            ActiveBoss ab = active.get(id);
            if (ab != null && ab.context.getState().isTerminal()) {
                despawn(id, "retention_expired");
            }
        }
    }

    /** Clean up all bosses on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (UUID id : new ArrayList<>(active.keySet())) {
            despawn(id, "Server stopping");
        }
        active.clear();
    }

    // ===== INNER TYPE =====

    static class ActiveBoss {
        BossContext context;

        ActiveBoss(BossContext context) {
            this.context = context;
        }
    }

}
