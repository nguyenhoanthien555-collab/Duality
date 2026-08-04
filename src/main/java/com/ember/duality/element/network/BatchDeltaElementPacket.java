package com.ember.duality.element.network;

import com.ember.duality.element.client.ClientElementCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server-to-Client packet carrying a batch of elemental delta updates across multiple entities in a single packet.
 * Optimizes network bandwidth during mass elemental events (e.g. Blood Moon, boss AoE).
 */
public final class BatchDeltaElementPacket {

    private final List<DeltaElementPacket> packets;

    public BatchDeltaElementPacket(List<DeltaElementPacket> packets) {
        this.packets = packets == null ? Collections.emptyList() : Collections.unmodifiableList(packets);
    }

    public List<DeltaElementPacket> getPackets() {
        return packets;
    }

    public static void encode(BatchDeltaElementPacket batch, FriendlyByteBuf buf) {
        buf.writeVarInt(batch.packets.size());
        for (DeltaElementPacket p : batch.packets) {
            DeltaElementPacket.encode(p, buf);
        }
    }

    public static BatchDeltaElementPacket decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<DeltaElementPacket> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(DeltaElementPacket.decode(buf));
        }
        return new BatchDeltaElementPacket(list);
    }

    public static void handle(BatchDeltaElementPacket batch, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                for (DeltaElementPacket packet : batch.getPackets()) {
                    ClientElementCache.handleDelta(packet.getEntityUuid(), packet.getElementId(), packet.getAction(), packet.getAfflictionData());
                }
            });
        });
        ctx.setPacketHandled(true);
    }
}
