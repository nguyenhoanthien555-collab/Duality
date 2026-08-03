package com.ember.duality.network;

import com.ember.duality.client.ClientPacketHandler;
import com.ember.duality.state.DualityState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncDualityDataPacket {

    private final boolean relicEquipped;
    private final DualityState activeState;

    public SyncDualityDataPacket(boolean relicEquipped, DualityState activeState) {
        this.relicEquipped = relicEquipped;
        this.activeState = activeState;
    }

    public boolean isRelicEquipped() {
        return relicEquipped;
    }

    public DualityState getActiveState() {
        return activeState;
    }

    public static void encode(SyncDualityDataPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.relicEquipped);
        buf.writeEnum(packet.activeState != null ? packet.activeState : DualityState.HOLY);
        buf.writeBoolean(packet.activeState != null);
    }

    public static SyncDualityDataPacket decode(FriendlyByteBuf buf) {
        boolean equipped = buf.readBoolean();
        DualityState state = buf.readEnum(DualityState.class);
        boolean hasState = buf.readBoolean();
        return new SyncDualityDataPacket(equipped, hasState ? state : null);
    }

    public static void handle(SyncDualityDataPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleSyncDualityData(packet));
        });
        ctx.get().setPacketHandled(true);
    }
}
