package com.ember.duality.element.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe cooldown manager tracking skill cooldown timers per entity.
 */
public final class ElementSkillCooldownManager {

    private static final Map<UUID, Map<ResourceLocation, Long>> COOLDOWNS = new ConcurrentHashMap<>();

    private ElementSkillCooldownManager() {}

    public static void setCooldown(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId, int ticks) {
        Objects.requireNonNull(entity, "Entity cannot be null");
        Objects.requireNonNull(skillId, "Skill ID cannot be null");

        if (ticks <= 0) {
            removeCooldown(entity, skillId);
            return;
        }

        long expireTick = entity.level().getGameTime() + ticks;
        COOLDOWNS.computeIfAbsent(entity.getUUID(), k -> new ConcurrentHashMap<>()).put(skillId, expireTick);

        ElementSkill skill = ElementSkillRegistry.lookup(skillId);
        if (skill != null) {
            MinecraftForge.EVENT_BUS.post(new ElementSkillEvents.SkillCooldownEvent(entity, skill, ticks));
        }
    }

    public static void setCooldown(@Nonnull LivingEntity entity, @Nonnull ElementSkill skill, int ticks) {
        Objects.requireNonNull(skill, "Skill cannot be null");
        setCooldown(entity, skill.getId(), ticks);
    }

    public static void removeCooldown(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId) {
        if (entity == null || skillId == null) return;
        Map<ResourceLocation, Long> map = COOLDOWNS.get(entity.getUUID());
        if (map != null) {
            map.remove(skillId);
        }
    }

    public static int getRemainingTicks(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId) {
        if (entity == null || skillId == null) return 0;
        Map<ResourceLocation, Long> map = COOLDOWNS.get(entity.getUUID());
        if (map == null) return 0;

        Long expireTick = map.get(skillId);
        if (expireTick == null) return 0;

        long currentTick = entity.level().getGameTime();
        long diff = expireTick - currentTick;
        if (diff <= 0) {
            map.remove(skillId);
            return 0;
        }
        return (int) diff;
    }

    public static boolean isCoolingDown(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId) {
        return getRemainingTicks(entity, skillId) > 0;
    }

    // Public API compatibility aliases
    public static boolean isOnCooldown(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId) {
        return isCoolingDown(entity, skillId);
    }

    public static long getRemainingCooldownTicks(@Nonnull LivingEntity entity, @Nonnull ResourceLocation skillId) {
        return getRemainingTicks(entity, skillId);
    }

    public static void clearEntity(@Nonnull UUID entityUuid) {
        if (entityUuid != null) {
            COOLDOWNS.remove(entityUuid);
        }
    }

    public static void clearAll() {
        COOLDOWNS.clear();
    }
}
