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
 * S2C cosmetic VFX + SFX packet for Phantom Flash Dash trails, articulated humanoid afterimages,
 * sonic air-ring, and Perfect Flash golden flash.
 *
 * <p>Dedicated-server safe: never imports or loads client renderer classes on the server.</p>
 */
public final class S2CPhantomDashVfxPacket {

    public final double startX;
    public final double startY;
    public final double startZ;
    public final double endX;
    public final double endY;
    public final double endZ;
    public final int entityId;
    public final double dirX;
    public final double dirZ;
    public final boolean perfectFlash;
    public final float yaw;

    public S2CPhantomDashVfxPacket(double startX, double startY, double startZ,
                                   double endX, double endY, double endZ,
                                   int entityId, double dirX, double dirZ,
                                   boolean perfectFlash, float yaw) {
        this.startX = startX;
        this.startY = startY;
        this.startZ = startZ;
        this.endX = endX;
        this.endY = endY;
        this.endZ = endZ;
        this.entityId = entityId;
        this.dirX = dirX;
        this.dirZ = dirZ;
        this.perfectFlash = perfectFlash;
        this.yaw = yaw;
    }

    public static void encode(S2CPhantomDashVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.startX);
        buf.writeDouble(msg.startY);
        buf.writeDouble(msg.startZ);
        buf.writeDouble(msg.endX);
        buf.writeDouble(msg.endY);
        buf.writeDouble(msg.endZ);
        buf.writeVarInt(msg.entityId);
        buf.writeDouble(msg.dirX);
        buf.writeDouble(msg.dirZ);
        buf.writeBoolean(msg.perfectFlash);
        buf.writeFloat(msg.yaw);
    }

    public static S2CPhantomDashVfxPacket decode(FriendlyByteBuf buf) {
        return new S2CPhantomDashVfxPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean(),
                buf.readFloat());
    }

    public static void handle(S2CPhantomDashVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.ember.duality.combat.dash.client.PhantomDashVfxRenderer.onVfxPacket(msg)));
        ctx.get().setPacketHandled(true);
    }

    public static void sendToTrackingAndSelf(ServerPlayer player, S2CPhantomDashVfxPacket packet) {
        if (player == null || packet == null) return;
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }
}
