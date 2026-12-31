package com.ember.duality.dawnseraph;

import com.ember.duality.dawnseraph.client.DawnSeraphVfxRenderer;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** S2C VFX packet for Dawn Seraph (Solariel) radiant attacks, pylons, and Radiant Aegis shatter. */
public final class SolarielVfxPacket {

    public static final byte KIND_THRUST = 0;
    public static final byte KIND_SWEEP = 1;
    public static final byte KIND_HALO_BARRAGE = 2;
    public static final byte KIND_PYLON_BEAM = 3;
    public static final byte KIND_ZENITH_RAIN = 4;
    public static final byte KIND_DAWN_JUDGMENT = 5;
    public static final byte KIND_AEGIS_SHATTER = 6;
    public static final byte KIND_PHASE_PUSH = 7;
    public static final byte KIND_CROSS_LANCE = 8;
    public static final byte KIND_PILLAR_RING = 9;
    public static final byte KIND_AEGIS_DOME = 10;
    public static final byte KIND_SKY_MANDALA = 11;

    public final byte kind;
    public final double x, y, z;
    public final double tx, ty, tz;
    public final float param;

    public SolarielVfxPacket(byte kind, double x, double y, double z,
                             double tx, double ty, double tz, float param) {
        this.kind = kind;
        this.x = x; this.y = y; this.z = z;
        this.tx = tx; this.ty = ty; this.tz = tz;
        this.param = param;
    }

    public static void send(ServerLevel level, byte kind, double x, double y, double z,
                            double tx, double ty, double tz, float param) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 96.0, level.dimension())),
                new SolarielVfxPacket(kind, x, y, z, tx, ty, tz, param));
    }

    public static void encode(SolarielVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x); buf.writeDouble(msg.y); buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx); buf.writeDouble(msg.ty); buf.writeDouble(msg.tz);
        buf.writeFloat(msg.param);
    }

    public static SolarielVfxPacket decode(FriendlyByteBuf buf) {
        return new SolarielVfxPacket(
                buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat());
    }

    public static void handle(SolarielVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                DawnSeraphVfxRenderer.enqueue(msg.kind, msg.x, msg.y, msg.z, msg.tx, msg.ty, msg.tz, msg.param)));
        ctx.get().setPacketHandled(true);
    }
}
