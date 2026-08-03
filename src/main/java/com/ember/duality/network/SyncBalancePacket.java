package com.ember.duality.network;

import com.ember.duality.client.hud.BalanceClientData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncBalancePacket {

    private final int balance;
    private final int balanceBreakTimer;
    private final boolean balanceBreakActive;
    private final long equinoxCooldownEnd;
    private final boolean inCombat;

    public SyncBalancePacket(int balance, int balanceBreakTimer, boolean balanceBreakActive,
                              long equinoxCooldownEnd, boolean inCombat) {
        this.balance = balance;
        this.balanceBreakTimer = balanceBreakTimer;
        this.balanceBreakActive = balanceBreakActive;
        this.equinoxCooldownEnd = equinoxCooldownEnd;
        this.inCombat = inCombat;
    }

    public static void encode(SyncBalancePacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.balance);
        buf.writeVarInt(msg.balanceBreakTimer);
        buf.writeBoolean(msg.balanceBreakActive);
        buf.writeVarLong(msg.equinoxCooldownEnd);
        buf.writeBoolean(msg.inCombat);
    }

    public static SyncBalancePacket decode(FriendlyByteBuf buf) {
        return new SyncBalancePacket(
                buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
                buf.readVarLong(), buf.readBoolean());
    }

    public static void handle(SyncBalancePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            BalanceClientData.setBalance(msg.balance);
            BalanceClientData.setBalanceBreakTimer(msg.balanceBreakTimer);
            BalanceClientData.setBalanceBreakActive(msg.balanceBreakActive);
            BalanceClientData.setEquinoxCooldownEnd(msg.equinoxCooldownEnd);
            BalanceClientData.setInCombat(msg.inCombat);
        });
        ctx.get().setPacketHandled(true);
    }
}
