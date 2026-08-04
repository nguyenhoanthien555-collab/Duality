package com.ember.duality.element.reaction;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Immutable definition of an elemental reaction between a primary and secondary element pair.
 */
public final class ReactionDefinition {

    private final ResourceLocation id;
    private final ResourceLocation primaryElement;
    private final ResourceLocation secondaryElement;
    private final int priority;
    private final int cooldownTicks;
    private final boolean allowReverseOrder;
    private final boolean removePrimary;
    private final boolean removeSecondary;
    private final ReactionExecutor executor;
    private final CompoundTag metadata;

    private ReactionDefinition(Builder builder) {
        this.id = builder.id;
        this.primaryElement = builder.primaryElement;
        this.secondaryElement = builder.secondaryElement;
        this.priority = builder.priority;
        this.cooldownTicks = Math.max(0, builder.cooldownTicks);
        this.allowReverseOrder = builder.allowReverseOrder;
        this.removePrimary = builder.removePrimary;
        this.removeSecondary = builder.removeSecondary;
        this.executor = builder.executor != null ? builder.executor : ReactionExecutor.DEFAULT;
        this.metadata = builder.metadata.copy();
    }

    public ResourceLocation getId() {
        return id;
    }

    public ResourceLocation getPrimaryElement() {
        return primaryElement;
    }

    public ResourceLocation getSecondaryElement() {
        return secondaryElement;
    }

    public int getPriority() {
        return priority;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public boolean isAllowReverseOrder() {
        return allowReverseOrder;
    }

    public boolean isRemovePrimary() {
        return removePrimary;
    }

    public boolean isRemoveSecondary() {
        return removeSecondary;
    }

    public ReactionExecutor getExecutor() {
        return executor;
    }

    public CompoundTag getMetadata() {
        return metadata.copy();
    }

    /**
     * Checks if this reaction definition matches the specified pair of element IDs.
     */
    public boolean matches(ResourceLocation first, ResourceLocation second) {
        if (first == null || second == null) return false;
        if (primaryElement.equals(first) && secondaryElement.equals(second)) {
            return true;
        }
        return allowReverseOrder && primaryElement.equals(second) && secondaryElement.equals(first);
    }

    public static class Builder {
        private final ResourceLocation id;
        private ResourceLocation primaryElement;
        private ResourceLocation secondaryElement;
        private int priority = 100;
        private int cooldownTicks = 0;
        private boolean allowReverseOrder = true;
        private boolean removePrimary = true;
        private boolean removeSecondary = true;
        private ReactionExecutor executor = ReactionExecutor.DEFAULT;
        private CompoundTag metadata = new CompoundTag();

        public Builder(@Nonnull ResourceLocation id) {
            if (id == null) throw new IllegalArgumentException("Reaction ID cannot be null");
            this.id = id;
        }

        public Builder pair(@Nonnull ResourceLocation primary, @Nonnull ResourceLocation secondary) {
            if (primary == null || secondary == null) {
                throw new IllegalArgumentException("Reaction primary and secondary elements cannot be null");
            }
            this.primaryElement = primary;
            this.secondaryElement = secondary;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder cooldown(int cooldownTicks) {
            this.cooldownTicks = Math.max(0, cooldownTicks);
            return this;
        }

        public Builder allowReverseOrder(boolean allowReverseOrder) {
            this.allowReverseOrder = allowReverseOrder;
            return this;
        }

        public Builder consumption(boolean removePrimary, boolean removeSecondary) {
            this.removePrimary = removePrimary;
            this.removeSecondary = removeSecondary;
            return this;
        }

        public Builder executor(@Nonnull ReactionExecutor executor) {
            if (executor != null) {
                this.executor = executor;
            }
            return this;
        }

        public Builder metadata(@Nonnull CompoundTag metadata) {
            if (metadata != null) {
                this.metadata = metadata.copy();
            }
            return this;
        }

        public ReactionDefinition build() {
            if (primaryElement == null || secondaryElement == null) {
                throw new IllegalStateException("Reaction " + id + " must specify primary and secondary elements");
            }
            return new ReactionDefinition(this);
        }
    }
}
