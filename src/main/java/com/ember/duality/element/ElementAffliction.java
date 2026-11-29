package com.ember.duality.element;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Mutable active affliction instance on an entity.
 */
public final class ElementAffliction {

    private final ResourceLocation elementId;
    private int maxDuration;
    private int remainingDuration;
    private int intensity;
    private int stackCount;
    private AfflictionSource source;
    private long timestamp;
    private CompoundTag metadata;

    public ElementAffliction(ResourceLocation elementId, int duration, int intensity, int stackCount,
                             AfflictionSource source, long timestamp, @Nullable CompoundTag metadata) {
        this.elementId = elementId;
        this.maxDuration = Math.max(1, duration);
        this.remainingDuration = Math.max(0, duration);
        this.intensity = Math.max(1, intensity);
        this.stackCount = Math.max(1, stackCount);
        this.source = source == null ? AfflictionSource.unknown() : source;
        this.timestamp = timestamp;
        this.metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    public ResourceLocation getElementId() {
        return elementId;
    }

    public int getMaxDuration() {
        return maxDuration;
    }

    public int getRemainingDuration() {
        return remainingDuration;
    }

    public int getIntensity() {
        return intensity;
    }

    public int getStackCount() {
        return stackCount;
    }

    public AfflictionSource getSource() {
        return source;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public CompoundTag getMetadata() {
        return metadata;
    }

    /**
     * Decrements remaining duration by 1 tick.
     */
    public boolean tick() {
        if (remainingDuration > 0) {
            remainingDuration--;
        }
        return isExpired();
    }

    public boolean isExpired() {
        return remainingDuration <= 0;
    }

    public void refresh(int newDuration) {
        int validDuration = Math.max(1, newDuration);
        if (validDuration > this.maxDuration) {
            this.maxDuration = validDuration;
        }
        this.remainingDuration = validDuration;
    }

    public void modifyDuration(int deltaTicks) {
        int target = this.remainingDuration + deltaTicks;
        if (target > this.maxDuration) {
            this.maxDuration = target;
        }
        this.remainingDuration = Math.max(0, target);
    }

    public void setIntensity(int intensity, int maxAllowed) {
        this.intensity = Math.min(Math.max(1, intensity), maxAllowed);
    }

    /**
     * What this affliction's intensity becomes when a source re-applies at {@code requested}: the
     * stronger of the two, under the element's ceiling. A pure query, so the value can be shown to the
     * cancellable pre-application event before anything mutates.
     *
     * <p>The stronger rather than simply the newer, because re-application is not re-creation. A weak
     * source arriving second — an ambient environmental tick, a Basic charm, a stray monster spell —
     * must not strip an aura a player paid a Charm rung for. Intensity therefore only ever rises for as
     * long as the affliction lives, and decay is the only thing that brings it down.
     */
    public int escalatedIntensity(int requested, int maxAllowed) {
        return Math.min(Math.max(this.intensity, Math.max(1, requested)), maxAllowed);
    }

    public void addStacks(int count, int maxAllowed) {
        this.stackCount = Math.min(Math.max(1, this.stackCount + count), maxAllowed);
    }

    public void setStackCount(int stackCount) {
        this.stackCount = Math.max(0, stackCount);
    }

    public void setSource(AfflictionSource source) {
        if (source != null) {
            this.source = source;
        }
    }

    public AfflictionSnapshot createSnapshot() {
        return new AfflictionSnapshot(elementId, maxDuration, remainingDuration, intensity, stackCount, source, timestamp, metadata);
    }

    /**
     * Serializes this affliction to CompoundTag.
     * Uses putUUID() for entity UUID serialization.
     */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("element", elementId.toString());
        tag.putInt("maxDuration", maxDuration);
        tag.putInt("duration", remainingDuration);
        tag.putInt("intensity", intensity);
        tag.putInt("stacks", stackCount);
        tag.putLong("timestamp", timestamp);

        CompoundTag sourceTag = new CompoundTag();
        sourceTag.putString("type", source.type().name());
        if (source.entityId() != null) {
            sourceTag.putUUID("entityUuid", source.entityId());
        }
        if (source.sourceId() != null) {
            sourceTag.putString("sourceId", source.sourceId().toString());
        }
        tag.put("source", sourceTag);

        if (metadata != null && !metadata.isEmpty()) {
            tag.put("metadata", metadata.copy());
        }

        return tag;
    }

    /**
     * Deserializes an ElementAffliction from CompoundTag.
     * Uses getUUID() for entity UUID deserialization.
     */
    public static ElementAffliction load(CompoundTag tag) {
        ResourceLocation elementId = new ResourceLocation(tag.getString("element"));
        int duration = tag.getInt("duration");
        int maxDuration = tag.contains("maxDuration") ? tag.getInt("maxDuration") : Math.max(1, duration);
        int intensity = Math.max(1, tag.getInt("intensity"));
        int stacks = Math.max(1, tag.getInt("stacks"));
        long timestamp = tag.getLong("timestamp");

        SourceType sourceType = SourceType.UNKNOWN;
        UUID entityUuid = null;
        ResourceLocation sourceId = null;

        if (tag.contains("source")) {
            CompoundTag sTag = tag.getCompound("source");
            try {
                sourceType = SourceType.valueOf(sTag.getString("type"));
            } catch (Exception ignored) {}

            if (sTag.hasUUID("entityUuid")) {
                entityUuid = sTag.getUUID("entityUuid");
            } else if (sTag.contains("entityUuidStr")) {
                // Backward compatibility fallback if needed
                try { entityUuid = UUID.fromString(sTag.getString("entityUuidStr")); } catch (Exception ignored) {}
            }

            if (sTag.contains("sourceId")) {
                sourceId = new ResourceLocation(sTag.getString("sourceId"));
            }
        }

        AfflictionSource source = new AfflictionSource(sourceType, entityUuid, sourceId);
        CompoundTag meta = tag.contains("metadata") ? tag.getCompound("metadata") : new CompoundTag();

        ElementAffliction affliction = new ElementAffliction(elementId, duration, intensity, stacks, source, timestamp, meta);
        affliction.maxDuration = maxDuration;
        return affliction;
    }
}
