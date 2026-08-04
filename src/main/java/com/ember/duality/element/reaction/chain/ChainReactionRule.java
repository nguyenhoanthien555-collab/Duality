package com.ember.duality.element.reaction.chain;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Immutable rule defining a follow-up chain reaction link.
 */
public final class ChainReactionRule implements Comparable<ChainReactionRule> {

    private final ResourceLocation id;
    private final ResourceLocation parentReactionId;
    private final ResourceLocation nextReactionId;
    private final int priority;
    private final int delayTicks;
    private final float probability;
    private final int maxActivations;
    private final boolean allowRepeat;
    private final CompoundTag metadata;

    private ChainReactionRule(Builder builder) {
        this.id = Objects.requireNonNull(builder.id, "ChainReactionRule ID cannot be null");
        this.parentReactionId = Objects.requireNonNull(builder.parentReactionId, "Parent reaction ID cannot be null");
        this.nextReactionId = Objects.requireNonNull(builder.nextReactionId, "Next reaction ID cannot be null");
        this.priority = builder.priority;
        this.delayTicks = Math.max(0, builder.delayTicks);
        this.probability = Math.min(1.0f, Math.max(0.0f, builder.probability));
        this.maxActivations = Math.max(1, builder.maxActivations);
        this.allowRepeat = builder.allowRepeat;
        this.metadata = builder.metadata.copy();
    }

    public ResourceLocation getId() {
        return id;
    }

    public ResourceLocation getParentReactionId() {
        return parentReactionId;
    }

    public ResourceLocation getNextReactionId() {
        return nextReactionId;
    }

    public int getPriority() {
        return priority;
    }

    public int getDelayTicks() {
        return delayTicks;
    }

    public float getProbability() {
        return probability;
    }

    public int getMaxActivations() {
        return maxActivations;
    }

    public boolean isAllowRepeat() {
        return allowRepeat;
    }

    public CompoundTag getMetadata() {
        return metadata.copy();
    }

    @Override
    public int compareTo(@Nonnull ChainReactionRule o) {
        // Priority descending, then ID ascending
        int cmp = Integer.compare(o.priority, this.priority);
        if (cmp != 0) return cmp;
        return this.id.compareTo(o.id);
    }

    public static class Builder {
        private final ResourceLocation id;
        private final ResourceLocation parentReactionId;
        private final ResourceLocation nextReactionId;
        private int priority = 100;
        private int delayTicks = 0;
        private float probability = 1.0f;
        private int maxActivations = 32;
        private boolean allowRepeat = false;
        private CompoundTag metadata = new CompoundTag();

        public Builder(@Nonnull ResourceLocation id, @Nonnull ResourceLocation parentReactionId, @Nonnull ResourceLocation nextReactionId) {
            this.id = id;
            this.parentReactionId = parentReactionId;
            this.nextReactionId = nextReactionId;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder delayTicks(int delayTicks) {
            this.delayTicks = delayTicks;
            return this;
        }

        public Builder probability(float probability) {
            this.probability = probability;
            return this;
        }

        public Builder maxActivations(int maxActivations) {
            this.maxActivations = maxActivations;
            return this;
        }

        public Builder allowRepeat(boolean allowRepeat) {
            this.allowRepeat = allowRepeat;
            return this;
        }

        public Builder metadata(CompoundTag metadata) {
            if (metadata != null) {
                this.metadata = metadata.copy();
            }
            return this;
        }

        public ChainReactionRule build() {
            return new ChainReactionRule(this);
        }
    }
}
