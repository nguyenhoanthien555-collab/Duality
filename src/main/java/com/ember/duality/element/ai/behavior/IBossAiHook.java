package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ai.ElementDecision;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import javax.annotation.Nonnull;

/**
 * Extension hook allowing boss entity implementations to override or augment elemental AI decision selections.
 */
public interface IBossAiHook {

    default boolean overrideBossDecision(@Nonnull Mob boss, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
        return false;
    }

    default void onBossPhaseChange(@Nonnull Mob boss, int phase) {}
}
