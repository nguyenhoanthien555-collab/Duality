package com.ember.duality.element.reaction.chain;

import com.ember.duality.element.reaction.ReactionDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable node descriptor representing an executed step inside a reaction chain.
 */
public record ChainReactionNode(
        @Nonnull ReactionDefinition reaction,
        int depth,
        @Nonnull UUID chainId,
        @Nullable ResourceLocation sourceElement,
        @Nonnull CompoundTag metadata
) {
    public ChainReactionNode {
        Objects.requireNonNull(reaction, "ReactionDefinition cannot be null in ChainReactionNode");
        Objects.requireNonNull(chainId, "Chain ID cannot be null in ChainReactionNode");
        depth = Math.max(0, depth);
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    @Override
    public CompoundTag metadata() {
        return metadata.copy();
    }
}
