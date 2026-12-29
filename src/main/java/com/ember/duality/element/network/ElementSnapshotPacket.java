package com.ember.duality.element.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * Immutable network packet carrying a snapshot of an entity's active elemental afflictions.
 */
public record ElementSnapshotPacket(
        int entityId,
        java.util.UUID entityUuid,
        List<AfflictionSnapshot> snapshots,
        long serverGameTime
) {
    public ElementSnapshotPacket(int entityId, List<AfflictionSnapshot> snapshots, long serverGameTime) {
        this(entityId, new java.util.UUID(0L, 0L), snapshots, serverGameTime);
    }

    public ElementSnapshotPacket {
        entityUuid = entityUuid == null ? new java.util.UUID(0L, 0L) : entityUuid;
        snapshots = snapshots == null ? Collections.emptyList() : Collections.unmodifiableList(snapshots);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeUUID(entityUuid);
        buf.writeVarLong(serverGameTime);
        buf.writeVarInt(snapshots.size());
        for (AfflictionSnapshot snap : snapshots) {
            snap.encode(buf);
        }
    }

    public static ElementSnapshotPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        java.util.UUID entityUuid = buf.readUUID();
        long time = buf.readVarLong();
        int size = buf.readVarInt();
        List<AfflictionSnapshot> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(AfflictionSnapshot.decode(buf));
        }
        return new ElementSnapshotPacket(entityId, entityUuid, list, time);
    }

    public static void handle(ElementSnapshotPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleElementSnapshot(msg)));
        ctx.get().setPacketHandled(true);
    }
}
