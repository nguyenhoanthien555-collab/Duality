package com.ember.duality.element.ai.loader;

import com.ember.duality.element.ai.behavior.ElementBehaviorProfile;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Data Transfer Object (DTO) for parsing AI behavior profiles from JSON datapacks.
 */
public record BehaviorProfileJson(
        String id,
        Float reactionPriority,
        Float damagePriority,
        Float resistanceAvoidance,
        Float cooldownUsage,
        Float comboPreservation,
        Float randomness,
        Float retreatThreshold
) {
    public ElementBehaviorProfile toProfile(@Nonnull ResourceLocation profileId) {
        ElementBehaviorProfile.Builder builder = new ElementBehaviorProfile.Builder(profileId);
        if (reactionPriority != null) builder.reactionPriority(reactionPriority);
        if (damagePriority != null) builder.damagePriority(damagePriority);
        if (resistanceAvoidance != null) builder.resistanceAvoidance(resistanceAvoidance);
        if (cooldownUsage != null) builder.cooldownUsage(cooldownUsage);
        if (comboPreservation != null) builder.comboPreservation(comboPreservation);
        if (randomness != null) builder.randomness(randomness);
        if (retreatThreshold != null) builder.retreatThreshold(retreatThreshold);
        return builder.build();
    }
}
