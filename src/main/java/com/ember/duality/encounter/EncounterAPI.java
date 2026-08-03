package com.ember.duality.encounter;

import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/**
 * Public API for the Encounter Framework.
 *
 * All other systems query encounter state through this interface.
 * Never access EncounterManager directly.
 *
 * === USAGE ===
 * UUID encounterId = EncounterAPI.startBossEncounter(player, boss);
 * if (EncounterAPI.isInEncounter(player)) { ... }
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 05_ENCOUNTER_FRAMEWORK.md §15 — Interaction with Other Systems
 */
public final class EncounterAPI {

    private EncounterAPI() {}

    // ===== START ENCOUNTERS =====

    /** Start a boss encounter. Threat derived from entity via ThreatAPI. */
    public static UUID startBossEncounter(Player player, LivingEntity boss) {
        ThreatTier tier = ThreatAPI.getTier(boss);
        EncounterContext ctx = EncounterContext.builder()
                .encounterType(new ResourceLocation("duality", "boss"))
                .threatTier(tier)
                .origin(boss.blockPosition())
                .dimension(boss.level().dimension().location())
                .startTime(boss.level().getGameTime())
                .addParticipant(player.getUUID())
                .addEntity(boss.getUUID())
                .build();
        UUID id = EncounterManager.start(ctx);
        EncounterManager.activate(id);
        return id;
    }

    /** Start a generic encounter with full control over context. */
    public static UUID startEncounter(EncounterContext context) {
        return EncounterManager.start(context);
    }

    // ===== END ENCOUNTERS =====

    /** Mark an encounter as victorious. */
    public static void endVictory(UUID encounterId) {
        EncounterManager.victory(encounterId);
    }

    /** Mark an encounter as failed. */
    public static void endFailure(UUID encounterId) {
        EncounterManager.failure(encounterId);
    }

    /** Abort an encounter. */
    public static void abort(UUID encounterId, String reason) {
        EncounterManager.abort(encounterId, reason);
    }

    // ===== QUERIES =====

    /** Returns the encounter ID the player is currently in, or null. */
    public static UUID getActiveEncounter(Player player) {
        return EncounterManager.playerEncounter.get(player.getUUID());
    }

    /** Returns true if the player is currently in an encounter. */
    public static boolean isInEncounter(Player player) {
        return getActiveEncounter(player) != null;
    }

    /** Returns the current encounter state, or INACTIVE if not in one. */
    public static EncounterState getEncounterState(Player player) {
        UUID id = getActiveEncounter(player);
        if (id == null) return EncounterState.INACTIVE;
        EncounterManager.ActiveEncounter ae = EncounterManager.active.get(id);
        return ae != null ? ae.state : EncounterState.INACTIVE;
    }

    /** Returns the context for the player's active encounter, or null. */
    public static EncounterContext getEncounterContext(Player player) {
        UUID id = getActiveEncounter(player);
        if (id == null) return null;
        EncounterManager.ActiveEncounter ae = EncounterManager.active.get(id);
        return ae != null ? ae.context : null;
    }
}
