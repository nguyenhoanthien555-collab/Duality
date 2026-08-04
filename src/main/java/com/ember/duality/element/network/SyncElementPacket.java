package com.ember.duality.element.network;

import com.ember.duality.element.client.ClientElementCache;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Server-to-Client packet carrying full ElementStorage data for an entity.
 */
public final class SyncElementPacket {

    private final UUID entityUuid;
    private final CompoundTag data;

    public SyncElementPacket(UUID entityUuid, CompoundTag data) {
        this.entityUuid = entityUuid;
        this.data = data == null ? new CompoundTag() : data;
    }

    public static void encode(SyncElementPacket packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.entityUuid);
        buf.writeNbt(packet.data);
    }

    public static SyncElementPacket decode(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();
        CompoundTag data = buf.readNbt();
        return new SyncElementPacket(uuid, data);
    }

    public static void handle(SyncElementPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    ClientElementCache.handleFullSync(packet.entityUuid, packet.data));
        });
        ctx.setPacketHandled(true);
    }
}
