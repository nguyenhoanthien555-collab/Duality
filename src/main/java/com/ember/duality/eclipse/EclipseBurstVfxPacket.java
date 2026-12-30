package com.ember.duality.eclipse;

import com.ember.duality.eclipse.client.EclipseBurstVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Purely cosmetic S2C packet spawning the 3D Eclipse Burst world-space VFX when marks detonate.
 * Carries NO damage, status, or gameplay authority.
 */
public final class EclipseBurstVfxPacket {

    public final double x;
    public final double y;
    public final double z;
    public final float yaw;
    public final float pitch;
    public final byte stateOrdinal;
    public final byte markCount;
    public final byte stage;
    public final boolean fullAlign;
    public final boolean equilibrium;

    public EclipseBurstVfxPacket(double x, double y, double z, float yaw, float pitch,
                                 EclipseVisualState state, int markCount, int stage,
                                 boolean fullAlign, boolean equilibrium) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.stateOrdinal = (byte) state.ordinal();
        this.markCount = (byte) Math.max(1, Math.min(5, markCount));
        this.stage = (byte) Math.max(1, Math.min(3, stage));
        this.fullAlign = fullAlign;
        this.equilibrium = equilibrium;
    }

    public EclipseBurstVfxPacket(double x, double y, double z, float yaw, float pitch,
                                 byte stateOrdinal, byte markCount, byte stage,
                                 boolean fullAlign, boolean equilibrium) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.stateOrdinal = stateOrdinal;
        this.markCount = markCount;
        this.stage = stage;
        this.fullAlign = fullAlign;
        this.equilibrium = equilibrium;
    }

    public static void encode(EclipseBurstVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
        buf.writeByte(msg.stateOrdinal);
        buf.writeByte(msg.markCount);
        buf.writeByte(msg.stage);
        buf.writeBoolean(msg.fullAlign);
        buf.writeBoolean(msg.equilibrium);
    }

    public static EclipseBurstVfxPacket decode(FriendlyByteBuf buf) {
        return new EclipseBurstVfxPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readByte(),
                buf.readByte(),
                buf.readByte(),
                buf.readBoolean(),
                buf.readBoolean());
    }

    public static void handle(EclipseBurstVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                EclipseBurstVfxRenderer.enqueue(
                        msg.x, msg.y, msg.z, msg.yaw, msg.pitch,
                        EclipseVisualState.fromOrdinal(msg.stateOrdinal),
                        msg.markCount, msg.stage, msg.fullAlign, msg.equilibrium)));
        ctx.get().setPacketHandled(true);
    }
}
