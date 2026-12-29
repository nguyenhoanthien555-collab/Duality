package com.ember.duality.element.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Immutable network packet notifying clients when an elemental reaction triggers on an entity.
 * Used exclusively for client visuals, sounds, particles, and HUD indicators.
 */
public record ReactionTriggeredPacket(
        int entityId,
        double x,
        double y,
        double z,
        ResourceLocation reactionId,
        ResourceLocation primaryElement,
        ResourceLocation secondaryElement,
        CompoundTag metadata
) {
    public ReactionTriggeredPacket {
        Objects.requireNonNull(reactionId, "Reaction ID cannot be null in ReactionTriggeredPacket");
        Objects.requireNonNull(primaryElement, "Primary element cannot be null in ReactionTriggeredPacket");
        Objects.requireNonNull(secondaryElement, "Secondary element cannot be null in ReactionTriggeredPacket");
        metadata = metadata == null ? new CompoundTag() : metadata.copy();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeResourceLocation(reactionId);
        buf.writeResourceLocation(primaryElement);
        buf.writeResourceLocation(secondaryElement);
        buf.writeNbt(metadata);
    }

    public static ReactionTriggeredPacket decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        ResourceLocation reactionId = buf.readResourceLocation();
        ResourceLocation primary = buf.readResourceLocation();
        ResourceLocation secondary = buf.readResourceLocation();
        CompoundTag meta = buf.readNbt();
        return new ReactionTriggeredPacket(id, x, y, z, reactionId, primary, secondary, meta);
    }

    public static void handle(ReactionTriggeredPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleReactionTriggered(msg)));
        ctx.get().setPacketHandled(true);
    }
}
