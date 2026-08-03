package com.ember.duality.codex;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/**
 * Public API for the Living Codex Framework.
 *
 * All other systems interact with the Codex through this interface.
 * Never access CodexManager directly.
 *
 * === USAGE ===
 * // Unlock a new entry
 * CodexAPI.unlock(player, "bestiary.warden", CodexDiscoveryState.DISCOVERED,
 *     "first_encounter", ThreatTier.LEGENDARY);
 *
 * // Query state
 * if (CodexAPI.hasDiscovered(player, "boss.ender_dragon")) { ... }
 * CodexDiscoveryState state = CodexAPI.getDiscoveryState(player, "bestiary.zombie");
 *
 * // Get all entries
 * for (CodexEntry e : CodexAPI.getEntries(player)) { ... }
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 06_LIVING_CODEX.md §4 — Discovery — How Knowledge Is Earned
 */
public final class CodexAPI {

    private CodexAPI() {}

    // ===== UNLOCK / PROGRESS =====

    /**
     * Unlock or advance a Codex entry for a player.
     *
     * @param player      The player earning the knowledge
     * @param entryId     The registered entry ID (e.g. "bestiary.warden")
     * @param state       The target discovery state
     * @param sourceEvent Human-readable trigger description
     * @param threatTier  Related Threat Tier, or null
     * @return The updated CodexEntry, or null if no change occurred
     */
    public static CodexEntry unlock(Player player, String entryId, CodexDiscoveryState state,
                                     String sourceEvent, ThreatTier threatTier) {
        return CodexManager.unlock(player, entryId, state, sourceEvent, threatTier, null);
    }

    /**
     * Unlock or advance a Codex entry with an associated encounter.
     *
     * @param player      The player earning the knowledge
     * @param entryId     The registered entry ID
     * @param state       The target discovery state
     * @param sourceEvent Human-readable trigger description
     * @param threatTier  Related Threat Tier, or null
     * @param encounterId Related encounter UUID, or null
     * @return The updated CodexEntry, or null if no change occurred
     */
    public static CodexEntry unlock(Player player, String entryId, CodexDiscoveryState state,
                                     String sourceEvent, ThreatTier threatTier, UUID encounterId) {
        return CodexManager.unlock(player, entryId, state, sourceEvent, threatTier, encounterId);
    }

    /** Progress an entry by one depth level. Convenience method. */
    public static CodexEntry progress(Player player, String entryId, String sourceEvent) {
        return CodexManager.progress(player, entryId, sourceEvent);
    }

    // ===== QUERIES =====

    /** Returns true if the player has discovered this entry at any depth. */
    public static boolean hasDiscovered(Player player, String entryId) {
        return CodexManager.hasDiscovered(player, entryId);
    }

    /** Returns the current discovery state for an entry. */
    public static CodexDiscoveryState getDiscoveryState(Player player, String entryId) {
        return CodexManager.getState(player, entryId);
    }

    /** Returns the full CodexEntry for a specific entry, or null. */
    public static CodexEntry getEntry(Player player, String entryId) {
        return CodexManager.getEntry(player, entryId);
    }

    /** Returns all discovered entries for the player. */
    public static Collection<CodexEntry> getEntries(Player player) {
        return CodexManager.getAllEntries(player);
    }

    /** Returns entries in a specific category. */
    public static List<CodexEntry> getEntriesByCategory(Player player, net.minecraft.resources.ResourceLocation category) {
        return CodexManager.getAllEntries(player).stream()
                .filter(e -> category.equals(e.getCategory()))
                .toList();
    }

    /** Returns the count of discovered entries. */
    public static int getDiscoveredCount(Player player) {
        return CodexManager.getAllEntries(player).size();
    }

    /** Returns the count of entries at or above a given state. */
    public static int getCountAtOrAbove(Player player, CodexDiscoveryState state) {
        return (int) CodexManager.getAllEntries(player).stream()
                .filter(e -> e.getState().isAtLeast(state))
                .count();
    }
}
