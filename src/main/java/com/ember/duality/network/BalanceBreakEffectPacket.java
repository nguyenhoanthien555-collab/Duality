package com.ember.duality.network;

import com.ember.duality.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class BalanceBreakEffectPacket {

    private final int playerId;

    public BalanceBreakEffectPacket(int playerId) {
        this.playerId = playerId;
    }

    public int getPlayerId() {
        return playerId;
    }

    public static void encode(BalanceBreakEffectPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.playerId);
    }

    public static BalanceBreakEffectPacket decode(FriendlyByteBuf buf) {
        return new BalanceBreakEffectPacket(buf.readVarInt());
    }

    public static void handle(BalanceBreakEffectPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.handleBalanceBreakEffect(msg));
        });
        ctx.get().setPacketHandled(true);
    }
}
