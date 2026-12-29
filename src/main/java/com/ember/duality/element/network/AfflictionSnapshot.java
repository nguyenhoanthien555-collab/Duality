package com.ember.duality.element.network;

import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.SourceType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable network snapshot of an individual elemental affliction on an entity.
 * Carries {@code maxDuration}, {@code source}, and {@code metadata} alongside the compact
 * display fields so the client cache no longer loses attribution or bar ratios.
 */
public record AfflictionSnapshot(
        @Nonnull ResourceLocation elementId,
        int duration,
        int maxDuration,
        int stacks,
        int intensity,
        long applyTime,
        @Nonnull AfflictionSource source,
        @Nonnull CompoundTag metadata
) {
    /** Backwards-compatible 5-arg constructor for lightweight snapshots and unit tests. */
    public AfflictionSnapshot(@Nonnull ResourceLocation elementId,
                              int duration,
                              int stacks,
                              int intensity,
                              long applyTime) {
        this(elementId, duration, Math.max(1, duration), stacks, intensity, applyTime,
                AfflictionSource.unknown(), new CompoundTag());
    }

    public AfflictionSnapshot {
        Objects.requireNonNull(elementId, "Element ID cannot be null in AfflictionSnapshot");
        maxDuration = Math.max(1, Math.max(maxDuration, duration));
        source = source == null ? AfflictionSource.unknown() : source;
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    public static AfflictionSnapshot from(@Nonnull ElementAffliction affliction) {
        return new AfflictionSnapshot(
                affliction.getElementId(),
                affliction.getRemainingDuration(),
                affliction.getMaxDuration(),
                affliction.getStackCount(),
                affliction.getIntensity(),
                affliction.getTimestamp(),
                affliction.getSource(),
                affliction.getMetadata()
        );
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(elementId);
        buf.writeVarInt(duration);
        buf.writeVarInt(maxDuration);
        buf.writeVarInt(stacks);
        buf.writeVarInt(intensity);
        buf.writeVarLong(applyTime);

        buf.writeByte(source.type().ordinal());
        buf.writeBoolean(source.entityId() != null);
        if (source.entityId() != null) {
            buf.writeUUID(source.entityId());
        }
        buf.writeBoolean(source.sourceId() != null);
        if (source.sourceId() != null) {
            buf.writeResourceLocation(source.sourceId());
        }
        buf.writeNbt(metadata);
    }

    public static AfflictionSnapshot decode(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int dur = buf.readVarInt();
        int maxDur = buf.readVarInt();
        int st = buf.readVarInt();
        int inst = buf.readVarInt();
        long time = buf.readVarLong();

        int typeOrd = buf.readByte();
        SourceType[] types = SourceType.values();
        SourceType type = (typeOrd >= 0 && typeOrd < types.length) ? types[typeOrd] : SourceType.UNKNOWN;
        UUID entityId = buf.readBoolean() ? buf.readUUID() : null;
        ResourceLocation sourceId = buf.readBoolean() ? buf.readResourceLocation() : null;
        CompoundTag meta = buf.readNbt();

        return new AfflictionSnapshot(id, dur, maxDur, st, inst, time,
                new AfflictionSource(type, entityId, sourceId), meta == null ? new CompoundTag() : meta);
    }
}
