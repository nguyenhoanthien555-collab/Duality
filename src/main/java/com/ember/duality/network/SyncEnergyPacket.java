package com.ember.duality.network;

import com.ember.duality.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncEnergyPacket {

    private final int corruption;
    private final int holyHits;

    public SyncEnergyPacket(int corruption, int holyHits) {
        this.corruption = corruption;
        this.holyHits = holyHits;
    }

    public int getCorruption() {
        return corruption;
    }

    public int getHolyHits() {
        return holyHits;
    }

    public static void encode(SyncEnergyPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.corruption);
        buf.writeVarInt(packet.holyHits);
    }

    public static SyncEnergyPacket decode(FriendlyByteBuf buf) {
        return new SyncEnergyPacket(buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(SyncEnergyPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleSyncEnergy(packet));
        });
        ctx.get().setPacketHandled(true);
    }
}
