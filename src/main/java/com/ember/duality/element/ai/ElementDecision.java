package com.ember.duality.element.ai;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable decision object containing the evaluated element ID, calculated decision score, reasoning string,
 * and optional metadata. Implements {@link Comparable} to sort highest score first.
 */
public record ElementDecision(
        @Nonnull ResourceLocation elementId,
        float score,
        @Nonnull String reason,
        @Nonnull CompoundTag metadata
) implements Comparable<ElementDecision> {

    public ElementDecision {
        Objects.requireNonNull(elementId, "Element ID cannot be null in ElementDecision");
        reason = reason == null ? "Unspecified" : reason;
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    public static ElementDecision of(@Nonnull ResourceLocation elementId, float score, @Nonnull String reason) {
        return new ElementDecision(elementId, score, reason, new CompoundTag());
    }

    @Override
    public int compareTo(@Nonnull ElementDecision o) {
        Objects.requireNonNull(o, "ElementDecision to compare cannot be null");
        // Sort highest score first
        return Float.compare(o.score, this.score);
    }
}
