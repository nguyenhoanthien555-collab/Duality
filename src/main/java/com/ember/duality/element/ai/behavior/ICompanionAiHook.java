package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ai.ElementDecision;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import javax.annotation.Nonnull;

/**
 * Extension hook allowing pet or companion entity implementations to prioritize owner protection or target synergy.
 */
public interface ICompanionAiHook {

    default boolean shouldAssistOwnerTarget(@Nonnull Mob companion, @Nonnull LivingEntity owner, @Nonnull LivingEntity target, @Nonnull ElementDecision decision) {
        return true;
    }
}
