package com.ember.duality.element.ai.behavior;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Immutable profile configuration dictating an entity's AI combat biases, reaction priorities, cooldown strategies,
 * and retreat thresholds.
 */
public final class ElementBehaviorProfile {

    private final ResourceLocation id;
    private final float reactionPriority;
    private final float damagePriority;
    private final float resistanceAvoidance;
    private final float cooldownUsage;
    private final float comboPreservation;
    private final float randomness;
    private final float retreatThreshold;

    private ElementBehaviorProfile(Builder builder) {
        this.id = builder.id;
        this.reactionPriority = builder.reactionPriority;
        this.damagePriority = builder.damagePriority;
        this.resistanceAvoidance = builder.resistanceAvoidance;
        this.cooldownUsage = builder.cooldownUsage;
        this.comboPreservation = builder.comboPreservation;
        this.randomness = builder.randomness;
        this.retreatThreshold = builder.retreatThreshold;
    }

    public ResourceLocation getId() {
        return id;
    }

    public float getReactionPriority() {
        return reactionPriority;
    }

    public float getDamagePriority() {
        return damagePriority;
    }

    public float getResistanceAvoidance() {
        return resistanceAvoidance;
    }

    public float getCooldownUsage() {
        return cooldownUsage;
    }

    public float getComboPreservation() {
        return comboPreservation;
    }

    public float getRandomness() {
        return randomness;
    }

    public float getRetreatThreshold() {
        return retreatThreshold;
    }

    public static class Builder {
        private final ResourceLocation id;
        private float reactionPriority = 1.0f;
        private float damagePriority = 1.0f;
        private float resistanceAvoidance = 1.0f;
        private float cooldownUsage = 1.0f;
        private float comboPreservation = 1.0f;
        private float randomness = 0.2f;
        private float retreatThreshold = 0.2f;

        public Builder(@Nonnull ResourceLocation id) {
            this.id = Objects.requireNonNull(id, "Profile ID cannot be null");
        }

        public Builder reactionPriority(float weight) {
            this.reactionPriority = Math.max(0.0f, weight);
            return this;
        }

        public Builder damagePriority(float weight) {
            this.damagePriority = Math.max(0.0f, weight);
            return this;
        }

        public Builder resistanceAvoidance(float weight) {
            this.resistanceAvoidance = Math.max(0.0f, weight);
            return this;
        }

        public Builder cooldownUsage(float weight) {
            this.cooldownUsage = Math.max(0.0f, weight);
            return this;
        }

        public Builder comboPreservation(float weight) {
            this.comboPreservation = Math.max(0.0f, weight);
            return this;
        }

        public Builder randomness(float weight) {
            this.randomness = Math.max(0.0f, weight);
            return this;
        }

        public Builder retreatThreshold(float threshold) {
            this.retreatThreshold = Math.min(1.0f, Math.max(0.0f, threshold));
            return this;
        }

        public ElementBehaviorProfile build() {
            return new ElementBehaviorProfile(this);
        }
    }
}
