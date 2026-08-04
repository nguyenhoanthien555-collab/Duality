package com.ember.duality.element.reaction.loader;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable DTO representing an elemental reaction loaded from JSON data.
 */
public record ReactionJsonDefinition(
        @Nonnull ResourceLocation id,
        @Nonnull ResourceLocation primaryElement,
        @Nonnull ResourceLocation secondaryElement,
        int priority,
        int cooldownTicks,
        boolean allowReverseOrder,
        boolean removePrimary,
        boolean removeSecondary,
        @Nonnull String executorType,
        @Nonnull CompoundTag metadata
) {
    public ReactionJsonDefinition {
        Objects.requireNonNull(id, "Reaction ID cannot be null");
        Objects.requireNonNull(primaryElement, "Primary element cannot be null");
        Objects.requireNonNull(secondaryElement, "Secondary element cannot be null");
        Objects.requireNonNull(executorType, "Executor type cannot be null");
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    @Override
    public CompoundTag metadata() {
        return metadata.copy();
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
        private String executorType;
        private CompoundTag metadata = new CompoundTag();

        public Builder(@Nonnull ResourceLocation id) {
            this.id = Objects.requireNonNull(id, "Reaction ID cannot be null");
        }

        public Builder primaryElement(@Nonnull ResourceLocation element) {
            this.primaryElement = element;
            return this;
        }

        public Builder secondaryElement(@Nonnull ResourceLocation element) {
            this.secondaryElement = element;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder cooldownTicks(int cooldownTicks) {
            this.cooldownTicks = cooldownTicks;
            return this;
        }

        public Builder allowReverseOrder(boolean allow) {
            this.allowReverseOrder = allow;
            return this;
        }

        public Builder removePrimary(boolean remove) {
            this.removePrimary = remove;
            return this;
        }

        public Builder removeSecondary(boolean remove) {
            this.removeSecondary = remove;
            return this;
        }

        public Builder executorType(@Nonnull String executorType) {
            this.executorType = executorType;
            return this;
        }

        public Builder metadata(CompoundTag metadata) {
            if (metadata != null) {
                this.metadata = metadata.copy();
            }
            return this;
        }

        public ReactionJsonDefinition build() {
            return new ReactionJsonDefinition(
                    id, primaryElement, secondaryElement, priority, cooldownTicks,
                    allowReverseOrder, removePrimary, removeSecondary, executorType, metadata
            );
        }
    }
}
