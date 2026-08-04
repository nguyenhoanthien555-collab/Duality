package com.ember.duality.element;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * Immutable snapshot representing a frozen point-in-time state of an active elemental affliction.
 * Safe for use in event payloads, network sync, and multi-thread/async inspection.
 */
public record AfflictionSnapshot(
        ResourceLocation elementId,
        int maxDuration,
        int remainingDuration,
        int intensity,
        int stackCount,
        AfflictionSource source,
        long timestamp,
        CompoundTag metadata
) {
    public AfflictionSnapshot {
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
        source = source == null ? AfflictionSource.unknown() : source;
    }

    @Override
    public CompoundTag metadata() {
        return metadata.copy();
    }

    public boolean isExpired() {
        return remainingDuration <= 0;
    }

    public float getDurationProgress() {
        return maxDuration <= 0 ? 0.0f : (float) remainingDuration / (float) maxDuration;
    }
}
