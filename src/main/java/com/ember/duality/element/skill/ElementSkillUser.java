package com.ember.duality.element.skill;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.monster.ElementalMonsterApi;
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
     * Whether a non-player entity is permitted to cast as an Elemental Monster.
     *
     * <p>A separate permission from {@link #isSkillUser}, not a relaxation of it. That method's invariant —
     * only a Player passes — is what stops an arbitrary mob from reaching the player charm pipeline, and it
     * is deliberately left exactly as it was. This is a second, narrower door: it opens only for an entity
     * that carries the Elemental Monster capability with the spellcaster flag set <i>and</i> currently holds
     * an Epic or Legendary rarity, which is the tier gate from the specification. Every other mob, boss and
     * LivingEntity still fails both checks and remains banned.
     *
     * <p>A Player never passes here. Players have their own permission, and letting one satisfy both would
     * make it ambiguous which gate a cast came through.
     */
    public static boolean isMonsterSkillUser(@Nullable LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return false;
        if (entity instanceof Player) return false;
        if (ElementConfig.enableElementalMonsters != null && !ElementConfig.enableElementalMonsters.get()) {
            return false;
        }
        return ElementalMonsterApi.isSpellcaster(entity);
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
