package com.ember.duality.threat;

import com.ember.duality.mob.rarity.MobRarityManager;
import net.minecraft.world.entity.LivingEntity;

/**
 * Public API for the Threat Framework.
 *
 * This is the ONLY interface other systems should use to query entity Threat.
 * Internal implementation (MobRarity, NBT storage) is hidden behind this API.
 *
 * === USAGE ===
 * ThreatTier tier = ThreatAPI.getTier(entity);
 * if (tier.isAtLeast(ThreatTier.LEGENDARY)) {
 *     // React to high-Threat entity
 * }
 *
 * === DESIGN BIBLE REFERENCE ===
 * 04_THREAT_FRAMEWORK.md §8 — Threat as Shared Information
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 */
public final class ThreatAPI {

    private ThreatAPI() {}

    /**
     * Get the ThreatTier for any living entity.
     *
     * Resolution order:
     * 1. Check predefined registry (boss entities)
     * 2. Check NBT-persisted rarity (MobRarityManager)
     * 3. Default to COMMON
     *
     * Never returns null.
     */
    public static ThreatTier getTier(LivingEntity entity) {
        // 1. Predefined boss classification
        ThreatTier predefined = ThreatRegistry.getPredefined(entity);
        if (predefined != null) return predefined;

        // 2. NBT-persisted rarity from MobRarity system
        if (MobRarityManager.hasRarity(entity)) {
            return ThreatTier.fromMobRarity(MobRarityManager.getRarity(entity));
        }

        // 3. Default
        return ThreatTier.COMMON;
    }

    /**
     * Returns true if the entity's ThreatTier is at least the given tier.
     */
    public static boolean isAtLeast(LivingEntity entity, ThreatTier tier) {
        return getTier(entity).isAtLeast(tier);
    }

    /**
     * Returns true if the entity has a predefined (boss/designed) ThreatTier
     * rather than a procedurally-rolled one.
     */
    public static boolean isPredefined(LivingEntity entity) {
        return ThreatRegistry.isPredefined(entity);
    }

    /**
     * Returns true if this ThreatTier should trigger global notifications.
     * Legendary and Godlike entities announce their presence.
     */
    public static boolean shouldNotify(ThreatTier tier) {
        return tier.isAtLeast(ThreatTier.LEGENDARY);
    }

    /**
     * Returns true if this entity's Threat warrants Relic dialogue.
     * Epic+ entities may trigger Relic observations.
     */
    public static boolean warrantsRelicDialogue(LivingEntity entity) {
        return getTier(entity).isAtLeast(ThreatTier.EPIC);
    }
}
