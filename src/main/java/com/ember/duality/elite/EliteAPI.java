package com.ember.duality.elite;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/**
 * Public API for the Elite Mob System.
 *
 * All other systems query elite state through this interface.
 * Never access EliteManager directly.
 */
public final class EliteAPI {

    private EliteAPI() {}

    /** Returns true if the entity is an active elite. */
    public static boolean isElite(LivingEntity entity) {
        return EliteManager.isElite(entity);
    }

    /** Get the EliteProfile for an entity, or null. */
    public static EliteProfile getProfile(LivingEntity entity) {
        return EliteManager.getProfile(entity);
    }

    /** Get a registered EliteProfile by ID. */
    public static EliteProfile getProfile(ResourceLocation eliteId) {
        return EliteRegistry.get(eliteId);
    }

    /** Check if an ability is ready for this elite. */
    public static boolean isAbilityReady(LivingEntity entity, String abilityId, int cooldownTicks) {
        return EliteManager.isAbilityReady(entity, abilityId, cooldownTicks);
    }

    /** Mark an ability as used. */
    public static void useAbility(LivingEntity entity, String abilityId, int cooldownTicks) {
        EliteManager.useAbility(entity, abilityId, cooldownTicks);
    }

    /** Mark an ability as used by entity UUID. Requires game time. */
    public static void useAbility(UUID entityId, String abilityId, long gameTime, int cooldownTicks) {
        EliteManager.useAbility(entityId, abilityId, gameTime, cooldownTicks);
    }
    /** Check ability readiness by UUID. Requires game time. */
    public static boolean isAbilityReady(UUID entityId, String abilityId, long gameTime) {
        return EliteManager.isAbilityReady(entityId, abilityId, gameTime);
    }
    /** Fallback: use approximate ticks from system time. */
    public static boolean isAbilityReady(UUID entityId, String abilityId, int cooldownTicks) {
        return EliteManager.isAbilityReady(entityId, abilityId, cooldownTicks);
    }
    /** Fallback: use approximate ticks from system time. */
    public static void useAbility(UUID entityId, String abilityId, int cooldownTicks) {
        EliteManager.useAbility(entityId, abilityId, cooldownTicks);
    }

    /** Fire an ability use event for VFX/Sound/Feel triggers. */
    public static void fireAbilityUsed(LivingEntity entity, EliteProfile profile, String abilityId) {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new EliteEvents.EliteAbilityUsed(entity, profile, abilityId));
    }

    /** Get all active elites in a level. */
    public static List<LivingEntity> getActiveElites(net.minecraft.world.level.Level level) {
        return EliteManager.getActiveElites(level);
    }
}
