package com.ember.duality.saber;

import com.ember.duality.saber.client.SaberHitVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Purely cosmetic S2C packet spawning an energy-cut flash when a Z/ZX Saber strikes a target.
 * Carries NO damage, status, or gameplay authority.
 */
public final class SaberHitVfxPacket {

    public static final byte FX_HIT = 0;
    public static final byte FX_CLEAVE_Z = 1;
    public static final byte FX_RUPTURE_ZX = 2;

    public final double x;
    public final double y;
    public final double z;
    public final float yaw;
    public final float pitch;
    public final byte tierOrdinal;
    public final boolean isCrit;
    public final byte fxType;

    public SaberHitVfxPacket(double x, double y, double z, float yaw, float pitch,
                             byte tierOrdinal, boolean isCrit) {
        this(x, y, z, yaw, pitch, tierOrdinal, isCrit, FX_HIT);
    }

    public SaberHitVfxPacket(double x, double y, double z, float yaw, float pitch,
                             byte tierOrdinal, boolean isCrit, byte fxType) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.tierOrdinal = tierOrdinal;
        this.isCrit = isCrit;
        this.fxType = fxType;
    }

    public static void encode(SaberHitVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
        buf.writeByte(msg.tierOrdinal);
        buf.writeBoolean(msg.isCrit);
        buf.writeByte(msg.fxType);
    }

    public static SaberHitVfxPacket decode(FriendlyByteBuf buf) {
        return new SaberHitVfxPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readByte(),
                buf.readBoolean(),
                buf.readByte());
    }

    public static void handle(SaberHitVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                SaberHitVfxRenderer.enqueue(msg.x, msg.y, msg.z, msg.yaw, msg.pitch,
                        SaberTier.fromOrdinal(msg.tierOrdinal), msg.isCrit, msg.fxType)));
        ctx.get().setPacketHandled(true);
    }
}
