package com.ember.duality.element.ai.skill.loader;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable configuration profile dictating tactical weighting factors for mob/boss Skill AI evaluations.
 */
public record SkillAiProfile(
        @Nonnull ResourceLocation id,
        double attackWeight,
        double healWeight,
        double buffWeight,
        double debuffWeight,
        double escapeWeight,
        double comboWeight,
        double ultimateWeight,
        @Nullable ResourceLocation preferredElement,
        double preferredRange,
        double retreatHp,
        double aggression,
        double randomness
) {
    public static final SkillAiProfile DEFAULT = new SkillAiProfile(
            new ResourceLocation("duality", "default"),
            1.0, 1.2, 1.0, 1.0, 1.5, 1.5, 2.0,
            null, 12.0, 0.3, 1.0, 0.1
    );

    public SkillAiProfile {
        Objects.requireNonNull(id, "Profile ID cannot be null");
        attackWeight = Math.max(0.0, attackWeight);
        healWeight = Math.max(0.0, healWeight);
        buffWeight = Math.max(0.0, buffWeight);
        debuffWeight = Math.max(0.0, debuffWeight);
        escapeWeight = Math.max(0.0, escapeWeight);
        comboWeight = Math.max(0.0, comboWeight);
        ultimateWeight = Math.max(0.0, ultimateWeight);
        preferredRange = Math.max(0.0, preferredRange);
        retreatHp = Math.max(0.0, Math.min(1.0, retreatHp));
        aggression = Math.max(0.0, aggression);
        randomness = Math.max(0.0, randomness);
    }
}
