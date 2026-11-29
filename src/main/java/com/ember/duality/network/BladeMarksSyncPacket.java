package com.ember.duality.network;

import com.ember.duality.client.hud.BladeMarksClientData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class BladeMarksSyncPacket {

    private final int entityId;
    private final boolean hasMarks;
    private final List<Boolean> marks;

    public BladeMarksSyncPacket(int entityId, List<Boolean> marks) {
        this.entityId = entityId;
        this.hasMarks = marks != null;
        this.marks = marks != null ? marks : List.of();
    }

    public static void encode(BladeMarksSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeInt(packet.entityId);
        buf.writeBoolean(packet.hasMarks);
        if (packet.hasMarks) {
            buf.writeInt(packet.marks.size());
            for (Boolean b : packet.marks) {
                buf.writeBoolean(b);
            }
        }
    }

    public static BladeMarksSyncPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readInt();
        boolean hasMarks = buf.readBoolean();
        List<Boolean> marks = null;
        if (hasMarks) {
            int size = buf.readInt();
            marks = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                marks.add(buf.readBoolean());
            }
        }
        return new BladeMarksSyncPacket(entityId, marks);
    }

    public static void handle(BladeMarksSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                // Dist-guarded to match the package's S2C pattern: keeps client-data mutation off the
                // server thread even if a wrong-side packet arrives (no NetworkDirection on the
                // channel). BladeMarksClientData is client-only by convention; the guard makes that
                // convention enforced rather than incidental.
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> applyClient(packet)));
        ctx.get().setPacketHandled(true);
    }

    private static void applyClient(BladeMarksSyncPacket packet) {
        if (packet.hasMarks) {
            BladeMarksClientData.setMarks(packet.entityId, packet.marks);
        } else {
            BladeMarksClientData.clearMarks(packet.entityId);
        }
    }
}
