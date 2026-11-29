package com.ember.duality.boss;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.*;

/**
 * Public API for the Boss Framework.
 *
 * All other systems query boss state through this interface.
 * Never access BossManager directly. Never query entities directly
 * to determine if they are bosses — use this API.
 *
 * === USAGE ===
 * // Check if an entity is a boss
 * if (BossAPI.isBoss(entity)) {
 *     BossContext ctx = BossAPI.getContext(entity);
 *     BossState state = BossAPI.getState(entity);
 * }
 *
 * // Find nearby bosses
 * BossContext nearest = BossAPI.getNearestBoss(player, 64.0);
 * if (nearest != null && BossAPI.isBossNearby(player, 32.0)) { ... }
 *
 * // Get all active bosses
 * for (BossContext ctx : BossAPI.getActiveBosses()) { ... }
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 09_THE_ARBITER.md §5 — Encounter Structure
 */
public final class BossAPI {

    private BossAPI() {}

    // ===== BOSS IDENTIFICATION =====

    /** Returns true if the entity is a registered boss type. */
    public static boolean isBoss(LivingEntity entity) {
        return BossRegistry.isBoss(entity);
    }

    /** Returns true if the given UUID belongs to an active boss. */
    public static boolean isActiveBoss(UUID entityUuid) {
        return BossManager.isActive(entityUuid);
    }

    /** Returns true if the entity is both a registered boss type AND currently active. */
    public static boolean isActiveBoss(LivingEntity entity) {
        return BossRegistry.isBoss(entity) && BossManager.isActive(entity.getUUID());
    }

    // ===== CONTEXT & STATE =====

    /** Get the full BossContext for an active boss by UUID. */
    public static BossContext getContext(UUID bossUuid) {
        return BossManager.getContext(bossUuid);
    }

    /** Get the full BossContext for an active boss entity. */
    public static BossContext getContext(LivingEntity entity) {
        return BossManager.getContext(entity.getUUID());
    }

    /** Get the boss profile for an entity (from registry, even if not active). */
    public static BossProfile getProfile(LivingEntity entity) {
        return BossRegistry.get(entity);
    }

    /** Get the boss profile by ID. */
    public static BossProfile getProfile(ResourceLocation bossId) {
        return BossRegistry.get(bossId);
    }

    /** Get the current BossState for an active boss. */
    public static BossState getState(LivingEntity entity) {
        BossContext ctx = BossManager.getContext(entity.getUUID());
        return ctx != null ? ctx.getState() : BossState.IDLE;
    }

    /** Get the current BossPhase for an active boss. */
    public static ResourceLocation getPhase(LivingEntity entity) {
        BossContext ctx = BossManager.getContext(entity.getUUID());
        return ctx != null ? ctx.getPhase() : BossPhase.PHASE_1;
    }

    /** Get the ThreatTier for an active boss. */
    public static ThreatTier getThreatTier(LivingEntity entity) {
        BossContext ctx = BossManager.getContext(entity.getUUID());
        return ctx != null ? ctx.getThreatTier() : ThreatTier.COMMON;
    }

    /** Get the set of participants fighting this boss. */
    public static Set<UUID> getParticipants(LivingEntity entity) {
        BossContext ctx = BossManager.getContext(entity.getUUID());
        return ctx != null ? ctx.getParticipants() : Collections.emptySet();
    }

    // ===== ENCOUNTER BINDING =====

    /**
     * Ties an active boss to the encounter it belongs to.
     *
     * The id is the caller's to define — a fixed dungeon arena, a world event,
     * a ritual — and rides along on the BossContext, so anything reacting to
     * BossEvents can tell which encounter a transition came from.
     *
     * No-ops if the entity is not a currently active boss.
     */
    public static void bindEncounter(LivingEntity entity, UUID encounterId) {
        BossManager.setEncounter(entity.getUUID(), encounterId);
    }

    // ===== SPATIAL QUERIES =====

    /** Get the nearest active boss to a player within a radius, or null. */
    public static BossContext getNearestBoss(Player player, double radius) {
        BossContext nearest = null;
        double nearestDist = radius * radius;

        for (BossContext ctx : BossManager.getAllContexts()) {
            if (!ctx.getState().isActive()) continue;
            if (!ctx.getDimension().equals(player.level().dimension().location())) continue;

            double dist = ctx.getPosition().distSqr(player.blockPosition());
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = ctx;
            }
        }
        return nearest;
    }

    /** Get the boss the player is currently fighting (participant match). */
    public static BossContext getCurrentBoss(Player player) {
        UUID pid = player.getUUID();
        for (BossContext ctx : BossManager.getAllContexts()) {
            if (ctx.getParticipants().contains(pid) && ctx.getState().isInCombat()) {
                return ctx;
            }
        }
        return null;
    }

    /** Returns true if any active boss is within the given radius. */
    public static boolean isBossNearby(Player player, double radius) {
        return getNearestBoss(player, radius) != null;
    }

    // ===== COLLECTION QUERIES =====

    /** Returns all active (non-terminal) boss contexts. */
    public static List<BossContext> getActiveBosses() {
        return BossManager.getAllContexts().stream()
                .filter(ctx -> ctx.getState().isActive())
                .toList();
    }

    /** Returns all active bosses in a given dimension. */
    public static List<BossContext> getActiveBossesIn(ResourceLocation dimension) {
        return BossManager.getAllContexts().stream()
                .filter(ctx -> ctx.getState().isActive())
                .filter(ctx -> ctx.getDimension().equals(dimension))
                .toList();
    }

    /** Returns all active bosses in a level. */
    public static List<BossContext> getActiveBossesIn(Level level) {
        return getActiveBossesIn(level.dimension().location());
    }

    /** Returns the count of active bosses. */
    public static int getActiveBossCount() {
        return (int) BossManager.getAllContexts().stream()
                .filter(ctx -> ctx.getState().isActive())
                .count();
    }
}
