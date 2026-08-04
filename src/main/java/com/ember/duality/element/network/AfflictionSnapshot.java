package com.ember.duality.element.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Immutable network snapshot of an individual elemental affliction on an entity.
 */
public record AfflictionSnapshot(
        @Nonnull ResourceLocation elementId,
        int duration,
        int stacks,
        int intensity,
        long applyTime
) {
    public AfflictionSnapshot {
        Objects.requireNonNull(elementId, "Element ID cannot be null in AfflictionSnapshot");
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(elementId);
        buf.writeVarInt(duration);
        buf.writeVarInt(stacks);
        buf.writeVarInt(intensity);
        buf.writeVarLong(applyTime);
    }

    public static AfflictionSnapshot decode(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int dur = buf.readVarInt();
        int st = buf.readVarInt();
        int inst = buf.readVarInt();
        long time = buf.readVarLong();
        return new AfflictionSnapshot(id, dur, st, inst, time);
    }
}
