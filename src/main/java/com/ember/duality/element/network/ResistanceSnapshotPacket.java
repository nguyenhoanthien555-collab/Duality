package com.ember.duality.element.network;

import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Immutable network packet carrying a snapshot of an entity's resistance profile.
 */
public record ResistanceSnapshotPacket(
        int entityId,
        ResistanceProfile profileSnapshot
) {
    public ResistanceSnapshotPacket {
        Objects.requireNonNull(profileSnapshot, "ResistanceProfile snapshot cannot be null");
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeNbt(profileSnapshot.toNBT());
    }

    public static ResistanceSnapshotPacket decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        CompoundTag tag = buf.readNbt();
        ResistanceProfile profile = ResistanceProfile.fromNBT(tag);
        return new ResistanceSnapshotPacket(id, profile);
    }

    public static void handle(ResistanceSnapshotPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleResistanceSnapshot(msg)));
        ctx.get().setPacketHandled(true);
    }
}
