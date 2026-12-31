package com.ember.duality.combat.dash;

import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Compact S2C HUD sync packet updating the player's minimalist Phantom Flash Dash pip beside
 * the mana bar.
 *
 * <p>Dedicated-server safe: never loads client classes on a dedicated server.</p>
 */
public final class S2CPhantomDashHudPacket {

    public final int charges;
    public final int maxCharges;
    public final int cooldownTicks;
    public final int maxCooldownTicks;
    public final boolean perfectFlashReady;

    public S2CPhantomDashHudPacket(int charges, int maxCharges,
                                   int cooldownTicks, int maxCooldownTicks,
                                   boolean perfectFlashReady) {
        this.charges = Math.max(0, charges);
        this.maxCharges = Math.max(1, maxCharges);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.maxCooldownTicks = Math.max(0, maxCooldownTicks);
        this.perfectFlashReady = perfectFlashReady;
    }

    public static void encode(S2CPhantomDashHudPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.charges);
        buf.writeVarInt(msg.maxCharges);
        buf.writeVarInt(msg.cooldownTicks);
        buf.writeVarInt(msg.maxCooldownTicks);
        buf.writeBoolean(msg.perfectFlashReady);
    }

    public static S2CPhantomDashHudPacket decode(FriendlyByteBuf buf) {
        return new S2CPhantomDashHudPacket(
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean());
    }

    public static void handle(S2CPhantomDashHudPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.ember.duality.combat.dash.client.PhantomDashClientState.update(
                        msg.charges, msg.maxCharges, msg.cooldownTicks, msg.maxCooldownTicks, msg.perfectFlashReady)));
        ctx.get().setPacketHandled(true);
    }

    public static void send(ServerPlayer player, int charges, int maxCharges,
                            int cooldownTicks, int maxCooldownTicks, boolean perfectFlashReady) {
        if (player == null) return;
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new S2CPhantomDashHudPacket(charges, maxCharges, cooldownTicks, maxCooldownTicks, perfectFlashReady));
    }
}
