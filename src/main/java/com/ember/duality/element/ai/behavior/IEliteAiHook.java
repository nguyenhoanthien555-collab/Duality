package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ai.ElementDecision;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import javax.annotation.Nonnull;

/**
 * Extension hook allowing elite mob implementations to apply modifier-based decision adjustments.
 */
public interface IEliteAiHook {

    default float modifyEliteDecisionScore(@Nonnull Mob mob, @Nonnull LivingEntity target, @Nonnull ElementDecision decision, float baseScore) {
        return baseScore;
    }
}
