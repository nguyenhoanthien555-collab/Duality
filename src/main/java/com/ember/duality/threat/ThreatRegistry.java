package com.ember.duality.threat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;

import java.util.HashMap;
import java.util.Map;

/**
 * Central registry for predefined ThreatTier classifications.
 *
 * Vanilla bosses receive fixed ThreatTiers as specified by 04_THREAT_FRAMEWORK.md Ã‚Â§5.2:
 *   Warden Ã¢â€ â€™ Legendary
 *   Wither Ã¢â€ â€™ Legendary
 *   Ender Dragon Ã¢â€ â€™ Legendary
 *
 * Future bosses register their ThreatTier here during mod initialization.
 *
 * This registry eliminates scattered instanceof checks. All Threat queries
 * go through ThreatAPI Ã¢â€ â€™ ThreatRegistry.
 */
public final class ThreatRegistry {

    private static final Map<Class<? extends LivingEntity>, ThreatTier> PREDEFINED = new HashMap<>();

    static {
        PREDEFINED.put(Warden.class, ThreatTier.LEGENDARY);
        PREDEFINED.put(WitherBoss.class, ThreatTier.LEGENDARY);
        PREDEFINED.put(EnderDragon.class, ThreatTier.LEGENDARY);
    }

    private ThreatRegistry() {}

    /**
     * Register a predefined ThreatTier for an entity class.
     * Called during mod initialization for custom bosses.
     */
    public static void register(Class<? extends LivingEntity> entityClass, ThreatTier tier) {
        PREDEFINED.put(entityClass, tier);
    }

    /**
     * Get the predefined ThreatTier for an entity class, or null if not predefined.
     */
    public static ThreatTier getPredefined(Class<? extends LivingEntity> entityClass) {
        for (Map.Entry<Class<? extends LivingEntity>, ThreatTier> entry : PREDEFINED.entrySet()) {
            if (entry.getKey().isAssignableFrom(entityClass)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Get the predefined ThreatTier for an entity instance, or null if not predefined.
     */
    public static ThreatTier getPredefined(LivingEntity entity) {
        return getPredefined(entity.getClass());
    }

    /**
     * Returns true if the entity has a predefined (boss) ThreatTier.
     */
    public static boolean isPredefined(LivingEntity entity) {
        return getPredefined(entity) != null;
    }
    public static void clear() { PREDEFINED.clear(); }

}
