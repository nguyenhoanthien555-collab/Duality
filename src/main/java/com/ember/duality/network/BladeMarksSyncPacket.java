package com.ember.duality.network;

import com.ember.duality.client.hud.BladeMarksClientData;
import net.minecraft.network.FriendlyByteBuf;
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
        ctx.get().enqueueWork(() -> {
            if (packet.hasMarks) {
                BladeMarksClientData.setMarks(packet.entityId, packet.marks);
            } else {
                BladeMarksClientData.clearMarks(packet.entityId);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
