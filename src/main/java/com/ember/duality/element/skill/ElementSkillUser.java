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
 *
 * <p>Both predicates below now answer that rule literally, with no exception for Elemental Monsters. The
 * ban is enforced at these read predicates rather than at any grant site because spellcaster status is
 * persisted in entity NBT and would otherwise survive in every existing world.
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
     * Whether a non-player entity is permitted to cast player-style Elemental Skills. Always false.
     *
     * <p>This used to open for any mob carrying the Elemental Monster capability with its spellcaster flag
     * set at Epic or Legendary rarity. Hostile mobs are no longer permitted to cast at all, so the door is
     * closed here — at the single read predicate every cast path consults — rather than at the grant site.
     *
     * <p>The distinction matters because the grant is persistent. {@code ElementalMonsterCapability} writes
     * {@code duality:monster_spellcaster} into entity NBT, so every monster in every existing world already
     * carries the flag; a spawn-time change would only ever affect mobs spawned after the update and would
     * leave saved worlds casting forever. Closing the read instead means a persisted flag is simply never
     * honoured, and no migration, no NBT rewrite and no world scan is needed.
     *
     * <p>The method is kept rather than deleted, and kept where it was, so both consulting sites —
     * {@link ElementSkillExecutor} and {@code ElementalMonsterSpellcaster.validate} — keep asking one
     * authority instead of each growing its own copy of the rule. Everything upstream of it is left intact:
     * elements, intensities, rarity tiers, distance scaling and the element/alignment matchup are unchanged,
     * because those are what a monster <i>is</i>, not what it may cast.
     *
     * <p>{@link #isSkillUser} is deliberately untouched: players are unaffected by this.
     */
    public static boolean isMonsterSkillUser(@Nullable LivingEntity entity) {
        return false;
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
