package com.ember.duality.presence;

import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.*;

/**
 * Public API for the Presence Framework.
 *
 * All systems query presence state through this interface.
 * Never access PresenceManager directly.
 *
 * === USAGE ===
 * PresenceLevel level = PresenceAPI.getPresenceAt(player);
 * if (level.isAtLeast(PresenceLevel.DANGER)) { ... }
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 04_THREAT_FRAMEWORK.md §7 — Presence Framework
 */
public final class PresenceAPI {

    private PresenceAPI() {}

    // ===== CREATE / REMOVE =====

    /** Register a new presence. Returns the presence ID. */
    public static UUID createPresence(PresenceContext context) {
        return PresenceManager.create(context);
    }

    /** End a presence by ID. */
    public static void removePresence(UUID presenceId) {
        PresenceManager.end(presenceId);
    }

    // ===== QUERIES =====

    /** Get all active presences in a dimension. */
    public static List<PresenceContext> getPresencesIn(Level level) {
        String dim = level.dimension().location().toString();
        return PresenceManager.active.values().stream()
                .filter(p -> p.getDimension().toString().equals(dim))
                .toList();
    }

    /** Get the highest PresenceLevel affecting a position in a dimension. */
    public static PresenceLevel getPresenceAt(Level level, BlockPos pos) {
        PresenceLevel highest = PresenceLevel.CALM;
        for (PresenceContext ctx : getPresencesIn(level)) {
            if (ctx.getOrigin().distSqr(pos) <= ctx.getRadius() * ctx.getRadius()) {
                if (ctx.getLevel().isAtLeast(highest)) {
                    highest = ctx.getLevel();
                }
            }
        }
        return highest;
    }

    /** Get the highest PresenceLevel affecting a player. */
    public static PresenceLevel getPresenceAt(Player player) {
        return getPresenceAt(player.level(), player.blockPosition());
    }

    /** Returns true if the player is within any presence influence. */
    public static boolean isInPresence(Player player) {
        return getPresenceAt(player) != PresenceLevel.CALM;
    }

    /** Returns all PresenceContexts affecting a position. */
    public static List<PresenceContext> getPresencesAt(Level level, BlockPos pos) {
        return getPresencesIn(level).stream()
                .filter(p -> p.getOrigin().distSqr(pos) <= p.getRadius() * p.getRadius())
                .toList();
    }

    /** Get the presence associated with a specific entity, or null. */
    public static PresenceContext getEntityPresence(LivingEntity entity) {
        UUID presenceId = PresenceManager.entityPresence.get(entity.getUUID());
        return presenceId != null ? PresenceManager.active.get(presenceId) : null;
    }

    /** Create presence directly from a high-Threat entity. */
    public static UUID createEntityPresence(LivingEntity entity) {
        ThreatTier tier = ThreatAPI.getTier(entity);
        PresenceLevel level = PresenceLevel.fromThreatTier(tier);
        if (level == PresenceLevel.CALM) return null;

        PresenceContext ctx = PresenceContext.builder()
                .level(level)
                .threatTier(tier)
                .sourceEntity(entity)
                .origin(entity.blockPosition())
                .dimension(entity.level().dimension().location())
                .radius(switch (level) {
                    case UNEASY -> 12.0;
                    case DANGER -> 20.0;
                    case OVERWHELMING -> 48.0;
                    default -> 0.0;
                })
                .createdAt(entity.level().getGameTime())
                .build();
        return createPresence(ctx);
    }
}
