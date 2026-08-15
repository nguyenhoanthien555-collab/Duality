package com.ember.duality.element.skill;

import com.ember.duality.Duality;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

/**
 * Authority for verifying whether an entity has skill-casting permissions.
 *
 * <p>Design Rule:
 * <ul>
 *   <li><b>Players ONLY:</b> Only players are permitted to execute player elemental skills.</li>
 *   <li><b>Mobs / Bosses / LivingEntities:</b> STRICTLY BANNED from casting player elemental skills under all circumstances.</li>
 * </ul>
 */
public final class ElementSkillUser {

    private ElementSkillUser() {}

    /**
     * Checks if the specified entity is permitted to cast/execute ElementSkills.
     * Absolute Invariant: ONLY Player instances return true.
     */
    public static boolean isSkillUser(@Nullable LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return false;

        // ONLY Players are permitted to execute player elemental/charm skills.
        return entity instanceof Player;
    }

    /**
     * Logs a debug warning when an unauthorized mob attempts skill execution.
     */
    public static void logBlockedAttempt(@Nullable LivingEntity entity, @Nullable String skillOrReason) {
        if (entity == null) return;
        String entityName = entity.getName().getString();
        String entityType = entity.getType().getDescriptionId();
        Duality.LOGGER.warn("[ElementSkillGuard] Blocked skill cast attempt by non-player entity '{}' ({})! Reason: {}",
                entityName, entityType, skillOrReason != null ? skillOrReason : "Mobs are strictly banned from casting player elemental skills.");
    }
}
