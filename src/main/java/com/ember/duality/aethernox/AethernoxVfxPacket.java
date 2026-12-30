package com.ember.duality.aethernox;

import com.ember.duality.aethernox.client.AethernoxVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Purely cosmetic S2C packet driving Aethernox Bow's AAA coded-geometry 3D VFX
 * (astral draw ring, release mandala, mark sigils, Judgement Lance chains, Abyssal Execution
 * countdown/implosion, Equilibrium Collapse, and Eternal 5-block celestial domain pulses).
 */
public final class AethernoxVfxPacket {

    public static final byte KIND_RELEASE_BURST = 0;
    public static final byte KIND_MARK_HIT = 1;
    public static final byte KIND_LANCE_IMPACT = 2;
    public static final byte KIND_LANCE_CHAIN = 3;
    public static final byte KIND_EXECUTION_ARM = 4;
    public static final byte KIND_EXECUTION_DETONATE = 5;
    public static final byte KIND_EQUILIBRIUM_COLLAPSE = 6;
    public static final byte KIND_EQUILIBRIUM_SEED = 7;
    public static final byte KIND_FIELD_PULSE = 8;
    public static final byte KIND_DRAW_READY = 9;

    public final byte kind;
    public final double x;
    public final double y;
    public final double z;
    public final double tx;
    public final double ty;
    public final double tz;
    public final byte stateOrdinal; // 0 = HOLY/LIGHT, 1 = UNHOLY/VOID, 2 = BALANCED
    public final byte stacks;       // 1..3
    public final byte stage;        // 1..3

    public AethernoxVfxPacket(byte kind, double x, double y, double z,
                              double tx, double ty, double tz,
                              int stateOrdinal, int stacks, int stage) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.z = z;
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.stateOrdinal = (byte) Math.max(0, Math.min(2, stateOrdinal));
        this.stacks = (byte) Math.max(1, Math.min(3, stacks));
        this.stage = (byte) Math.max(1, Math.min(3, stage));
    }

    public static AethernoxVfxPacket point(byte kind, double x, double y, double z,
                                           int stateOrdinal, int stacks, int stage) {
        return new AethernoxVfxPacket(kind, x, y, z, x, y, z, stateOrdinal, stacks, stage);
    }

    public static void encode(AethernoxVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx);
        buf.writeDouble(msg.ty);
        buf.writeDouble(msg.tz);
        buf.writeByte(msg.stateOrdinal);
        buf.writeByte(msg.stacks);
        buf.writeByte(msg.stage);
    }

    public static AethernoxVfxPacket decode(FriendlyByteBuf buf) {
        return new AethernoxVfxPacket(
                buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readByte(), buf.readByte(), buf.readByte());
    }

    public static void handle(AethernoxVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                AethernoxVfxRenderer.enqueue(
                        msg.kind, msg.x, msg.y, msg.z,
                        msg.tx, msg.ty, msg.tz,
                        msg.stateOrdinal, msg.stacks, msg.stage)));
        ctx.get().setPacketHandled(true);
    }
}
