package com.ember.duality.network;

import com.ember.duality.client.hud.BalanceClientData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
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
        ctx.get().enqueueWork(() ->
                // Dist-guarded so BalanceClientData (which links net.minecraft.client.Minecraft) is
                // never referenced on a dedicated server. Without a NetworkDirection on the channel
                // registration, a modified client can send this S2C packet to the server; the guard
                // makes that a no-op there instead of a NoClassDefFoundError crash. Matches every
                // other S2C handler in this package (see SyncEnergyPacket.handle).
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> applyClient(msg)));
        ctx.get().setPacketHandled(true);
    }

    private static void applyClient(SyncBalancePacket msg) {
        BalanceClientData.setBalance(msg.balance);
        BalanceClientData.setBalanceBreakTimer(msg.balanceBreakTimer);
        BalanceClientData.setBalanceBreakActive(msg.balanceBreakActive);
        BalanceClientData.setEquinoxCooldownEnd(msg.equinoxCooldownEnd);
        BalanceClientData.setInCombat(msg.inCombat);
    }
}
