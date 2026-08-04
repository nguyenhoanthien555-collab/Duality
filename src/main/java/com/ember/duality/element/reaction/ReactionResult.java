package com.ember.duality.element.reaction;

import com.ember.duality.element.reaction.effect.ReactionEffect;
import net.minecraft.nbt.CompoundTag;

import java.util.Collections;
import java.util.List;

/**
 * Immutable record representing the outcome of a reaction execution.
 */
public record ReactionResult(
        boolean triggered,
        boolean consumePrimary,
        boolean consumeSecondary,
        boolean cancelIncoming,
        boolean stateChanged,
        CompoundTag metadata,
        List<ReactionEffect> effects
) {
    public static final ReactionResult PASS = new ReactionResult(false, false, false, false, false, new CompoundTag(), Collections.emptyList());
    public static final ReactionResult CONSUMED = new ReactionResult(true, true, true, false, true, new CompoundTag(), Collections.emptyList());
    public static final ReactionResult CANCELLED = new ReactionResult(false, false, false, true, false, new CompoundTag(), Collections.emptyList());

    public ReactionResult {
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
        effects = effects == null ? Collections.emptyList() : Collections.unmodifiableList(effects);
    }

    public ReactionResult(boolean triggered, boolean consumePrimary, boolean consumeSecondary, boolean cancelIncoming, boolean stateChanged, CompoundTag metadata) {
        this(triggered, consumePrimary, consumeSecondary, cancelIncoming, stateChanged, metadata, Collections.emptyList());
    }

    @Override
    public CompoundTag metadata() {
        return metadata.copy();
    }

    public static ReactionResult of(boolean triggered, boolean consumePrimary, boolean consumeSecondary, boolean cancelIncoming, boolean stateChanged, CompoundTag metadata) {
        return new ReactionResult(triggered, consumePrimary, consumeSecondary, cancelIncoming, stateChanged, metadata, Collections.emptyList());
    }

    public static ReactionResult of(boolean triggered, boolean consumePrimary, boolean consumeSecondary, boolean cancelIncoming, boolean stateChanged, CompoundTag metadata, List<ReactionEffect> effects) {
        return new ReactionResult(triggered, consumePrimary, consumeSecondary, cancelIncoming, stateChanged, metadata, effects);
    }
}
