package com.ember.duality.staffscythe;

import com.ember.duality.network.ModNetwork;
import com.ember.duality.staffscythe.client.StaffScytheVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** S2C VFX packet for Equinox Staff-Scythe stance shifts, Astral Bolt, Eclipse Reap &amp; Harmonic Surge. */
public final class StaffScytheVfxPacket {

    public static final byte KIND_TRANSFORM_STAFF = 0;
    public static final byte KIND_TRANSFORM_SCYTHE = 1;
    public static final byte KIND_ASTRAL_BOLT = 2;
    public static final byte KIND_ECLIPSE_REAP = 3;
    public static final byte KIND_HARMONIC_SURGE = 4;

    public final byte kind;
    public final double x, y, z;
    public final double tx, ty, tz;
    public final boolean awakened;

    public StaffScytheVfxPacket(byte kind, double x, double y, double z,
                                double tx, double ty, double tz, boolean awakened) {
        this.kind = kind;
        this.x = x; this.y = y; this.z = z;
        this.tx = tx; this.ty = ty; this.tz = tz;
        this.awakened = awakened;
    }

    public static void send(ServerLevel level, byte kind, double x, double y, double z,
                            double tx, double ty, double tz, boolean awakened) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 64.0, level.dimension())),
                new StaffScytheVfxPacket(kind, x, y, z, tx, ty, tz, awakened));
    }

    public static void encode(StaffScytheVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x); buf.writeDouble(msg.y); buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx); buf.writeDouble(msg.ty); buf.writeDouble(msg.tz);
        buf.writeBoolean(msg.awakened);
    }

    public static StaffScytheVfxPacket decode(FriendlyByteBuf buf) {
        return new StaffScytheVfxPacket(
                buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readBoolean());
    }

    public static void handle(StaffScytheVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                StaffScytheVfxRenderer.enqueue(msg.kind, msg.x, msg.y, msg.z, msg.tx, msg.ty, msg.tz, msg.awakened)));
        ctx.get().setPacketHandled(true);
    }
}
