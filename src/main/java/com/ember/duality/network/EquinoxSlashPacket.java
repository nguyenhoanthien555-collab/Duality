package com.ember.duality.network;

import com.ember.duality.balance.BalanceManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class EquinoxSlashPacket {

    public EquinoxSlashPacket() {}

    public static void encode(EquinoxSlashPacket msg, FriendlyByteBuf buf) {}

    public static EquinoxSlashPacket decode(FriendlyByteBuf buf) {
        return new EquinoxSlashPacket();
    }

    public static void handle(EquinoxSlashPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                BalanceManager.executeEquinoxSlash(player);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
