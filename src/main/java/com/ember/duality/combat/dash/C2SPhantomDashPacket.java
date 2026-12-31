package com.ember.duality.combat.dash;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * C2S request packet sent when the player taps {@code Left Alt} to execute a Phantom Flash Dash
 * along their normalized 8-directional WASD world vector {@code (dx, dz)}.
 */
public final class C2SPhantomDashPacket {

    public final double dx;
    public final double dz;

    public C2SPhantomDashPacket(double dx, double dz) {
        this.dx = Double.isFinite(dx) ? dx : 0.0;
        this.dz = Double.isFinite(dz) ? dz : 0.0;
    }

    public static void encode(C2SPhantomDashPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.dx);
        buf.writeDouble(msg.dz);
    }

    public static C2SPhantomDashPacket decode(FriendlyByteBuf buf) {
        return new C2SPhantomDashPacket(buf.readDouble(), buf.readDouble());
    }

    public static void handle(C2SPhantomDashPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                PhantomDashHandler.handleDashRequest(player, msg.dx, msg.dz);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
