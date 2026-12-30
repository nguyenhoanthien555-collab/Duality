package com.ember.duality.eclipse;

import com.ember.duality.eclipse.client.EclipseMartialVfxRenderer;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Purely cosmetic S2C packet spawning coded-geometry 3D martial arts VFX cues for the Eclipse Blade
 * ("Nhật Nguyệt Kiếm Pháp"). Carries no combat authority.
 */
public final class EclipseMartialVfxPacket {

    public static final byte KIND_QI_CHARGE_RING = 0;
    public static final byte KIND_PERFECT_STAR = 1;
    public static final byte KIND_COMBO_ARC = 2;
    public static final byte KIND_PARRY_CLASH = 3;
    public static final byte KIND_DASH_AFTERIMAGE = 4;
    public static final byte KIND_CRESCENT_WAVE = 5;
    public static final byte KIND_SHEATHE_SLASH = 6;
    public static final byte KIND_SONIC_BISECT = 7;

    public final byte kind;
    public final double x;
    public final double y;
    public final double z;
    public final double tx;
    public final double ty;
    public final double tz;
    public final float yaw;
    public final float pitch;
    public final byte stateOrdinal;
    public final byte tierOrStep;
    public final float scale;

    public EclipseMartialVfxPacket(byte kind,
                                   double x, double y, double z,
                                   double tx, double ty, double tz,
                                   float yaw, float pitch,
                                   EclipseVisualState state, int tierOrStep, float scale) {
        this(kind, x, y, z, tx, ty, tz, yaw, pitch,
                (byte) (state != null ? state.ordinal() : EclipseVisualState.BALANCED.ordinal()),
                (byte) Math.max(0, Math.min(127, tierOrStep)),
                scale);
    }

    public EclipseMartialVfxPacket(byte kind,
                                   double x, double y, double z,
                                   double tx, double ty, double tz,
                                   float yaw, float pitch,
                                   byte stateOrdinal, byte tierOrStep, float scale) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.z = z;
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.yaw = yaw;
        this.pitch = pitch;
        this.stateOrdinal = stateOrdinal;
        this.tierOrStep = tierOrStep;
        this.scale = scale;
    }

    public static void encode(EclipseMartialVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx);
        buf.writeDouble(msg.ty);
        buf.writeDouble(msg.tz);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
        buf.writeByte(msg.stateOrdinal);
        buf.writeByte(msg.tierOrStep);
        buf.writeFloat(msg.scale);
    }

    public static EclipseMartialVfxPacket decode(FriendlyByteBuf buf) {
        return new EclipseMartialVfxPacket(
                buf.readByte(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readByte(),
                buf.readByte(),
                buf.readFloat());
    }

    public static void handle(EclipseMartialVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                EclipseMartialVfxRenderer.enqueue(
                        msg.kind, msg.x, msg.y, msg.z,
                        msg.tx, msg.ty, msg.tz,
                        msg.yaw, msg.pitch,
                        EclipseVisualState.fromOrdinal(msg.stateOrdinal),
                        msg.tierOrStep, msg.scale)));
        ctx.get().setPacketHandled(true);
    }

    public static void broadcast(ServerLevel level, double x, double y, double z,
                                 EclipseMartialVfxPacket packet) {
        if (level == null || packet == null) return;
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 64.0, level.dimension())),
                packet);
    }
}
