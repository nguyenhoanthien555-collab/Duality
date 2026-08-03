package com.ember.duality.loot;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Public API for the Loot Framework.
 *
 * All other systems interact with loot generation through this interface.
 * Never access LootManager or LootRegistry directly except for registration
 * (which happens at mod load time, not runtime).
 *
 * === USAGE ===
 * // Build context from a boss defeat
 * LootContext ctx = LootContext.builder()
 *     .bossProfile(profile)
 *     .threatTier(ThreatTier.LEGENDARY)
 *     .combatResult("VICTORY")
 *     .build();
 *
 * // Generate loot
 * List<LootResult> results = LootAPI.generate(ctx);
 *
 * // Preview what could drop
 * List<LootDefinition> preview = LootAPI.preview(ctx);
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 10_LOOT_FRAMEWORK.md §5-6 — Loot Identity, Boss Rewards
 */
public final class LootAPI {

    private LootAPI() {}

    // ===== GENERATION =====

    /**
     * Generate loot for a given context.
     * Evaluates conditions, rolls rewards, returns LootResults.
     * Fires LootEvents for each result.
     */
    public static List<LootResult> generate(LootContext context) {
        return LootManager.generate(context);
    }

    /**
     * Preview eligible loot without rolling.
     * Returns definitions that pass condition evaluation.
     * Useful for Codex entries, tooltips, and guide book content.
     */
    public static List<LootDefinition> preview(LootContext context) {
        return LootManager.preview(context);
    }

    // ===== CONDITION EVALUATION =====

    /**
     * Check if a single loot definition is eligible for a given context.
     * Returns null if all conditions pass, or a rejection reason string.
     */
    public static String evaluateConditions(LootDefinition def, LootContext ctx) {
        return LootManager.evaluateConditions(def, ctx);
    }

    // ===== DEFINITION LOOKUPS =====

    /** Get a loot definition by ID. */
    public static LootDefinition getDefinition(ResourceLocation lootId) {
        return LootRegistry.get(lootId);
    }

    /** Get all registered loot definitions. */
    public static Collection<LootDefinition> getDefinitions() {
        return LootRegistry.getAll();
    }

    /** Get all loot definitions for a specific tier. */
    public static List<LootDefinition> getDefinitionsByTier(LootTier tier) {
        return LootRegistry.getByTier(tier);
    }

    /** Get all loot definitions for a specific type. */
    public static List<LootDefinition> getDefinitionsByType(LootType type) {
        return LootRegistry.getByType(type);
    }

    /** Get all loot definitions at or above a given tier. */
    public static List<LootDefinition> getDefinitionsByTierAtLeast(LootTier minTier) {
        return LootRegistry.getByTierAtLeast(minTier);
    }

    // ===== CATEGORIZED QUERIES =====

    /** Get loot associated with a specific boss tag. */
    public static List<LootDefinition> getLootByBossTag(String bossTag) {
        return LootRegistry.getByBossTag(bossTag);
    }

    /** Get the default LootTier for a given ThreatTier. */
    public static LootTier getLootTier(ThreatTier threat) {
        return LootManager.threatToLootTier(threat);
    }

    /** Get all loot of a specific type. */
    public static List<LootDefinition> getLootByType(LootType type) {
        return LootRegistry.getByType(type);
    }

    /** Get all loot eligible at a given ThreatTier. */
    public static List<LootDefinition> getLootByThreat(ThreatTier threat) {
        LootTier maxLoot = LootManager.threatToLootTier(threat);
        return LootRegistry.getByTierAtLeast(LootTier.ORDINARY).stream()
                .filter(d -> maxLoot.isAtLeast(d.getTier()))
                .toList();
    }

    // ===== REGISTRY STATS =====

    /** Returns the total number of registered loot definitions. */
    public static int getDefinitionCount() {
        return LootRegistry.size();
    }
}
