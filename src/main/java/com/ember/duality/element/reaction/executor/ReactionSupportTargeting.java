package com.ember.duality.element.reaction.executor;

import com.ember.duality.item.WeaponTargeting;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

/**
 * Shared ally/hostile classification for support-capable elemental reactions
 * ({@link SanctumReaction}, {@link VerdanceReaction}, {@link PurifyReaction}).
 *
 * <p>Ensures players and their allies receive buffs, healing, and cleansing with zero damage,
 * while hostile mobs never receive healing or armor buffs from support reactions.
 */
public final class ReactionSupportTargeting {

    private ReactionSupportTargeting() {}

    /**
     * Returns {@code true} when {@code target} should receive beneficial support effects
     * (and {@code 0.0} reaction damage) from a support reaction authored by {@code author}.
     */
    public static boolean isSupportAlly(@Nullable LivingEntity author, @Nullable LivingEntity target) {
        if (target == null) return false;
        if (target instanceof Player) return true;
        if (author instanceof Player player && WeaponTargeting.isAlly(player, target)) return true;
        if (author != null && (target == author || target.isAlliedTo(author) || author.isAlliedTo(target))) {
            return true;
        }
        return false;
    }
}
