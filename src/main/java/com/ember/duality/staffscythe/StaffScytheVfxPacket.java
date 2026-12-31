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

/**
 * S2C VFX packet for Equinox Staff-Scythe v4.5.0:
 * unlimited-mana Staff Beam, Myriad Swords Sky Gate + individual flying swords,
 * Scythe 360-degree circular slash scaled by {@code power}, orbital protective ring, and stance transforms.
 */
public final class StaffScytheVfxPacket {

    public static final byte KIND_TRANSFORM_STAFF = 0;
    public static final byte KIND_TRANSFORM_SCYTHE = 1;
    public static final byte KIND_ASTRAL_BOLT = 2;       // Staff RMB beam (power = manaSpent)
    public static final byte KIND_ECLIPSE_REAP = 3;      // Scythe LMB faint slash
    public static final byte KIND_HARMONIC_SURGE = 4;
    public static final byte KIND_CONVERGENCE = 5;
    public static final byte KIND_ECLIPSE_RUPTURE = 6;
    public static final byte KIND_TOTAL_EQUINOX = 7;
    public static final byte KIND_STAR_SHARD = 8;
    public static final byte KIND_SWORD_FLIGHT = 9;      // Individual flying sword (x,y,z)->(tx,ty,tz), power=0 outbound / 1 return
    public static final byte KIND_SWORD_PLANTED = 10;    // Planted sword aura at (x,y,z), power=ttlSeconds
    public static final byte KIND_SWORD_RING = 11;       // Orbital protective ring around (x,y,z), power=count
    public static final byte KIND_SKY_GATE = 12;         // Heaven's Gate above target (x,y,z), power=swordCount
    public static final byte KIND_GIANT_SWORD = 13;      // Scythe->Staff Giant Equinox Greatsword cleave
    public static final byte KIND_SWORD_SPARK = 14;      // Per-sword hit spark / deflect KENG
    public static final byte KIND_SWORD_RING_CLEAR = 15; // Clear player ring at (x,y,z)
    public static final byte KIND_SCYTHE_CIRCLE = 16;    // 360° circular slash around (x,y,z), power=manaSpent

    public final byte kind;
    public final double x, y, z;
    public final double tx, ty, tz;
    public final boolean awakened;
    public final float power;

    public StaffScytheVfxPacket(byte kind, double x, double y, double z,
                                double tx, double ty, double tz, boolean awakened) {
        this(kind, x, y, z, tx, ty, tz, awakened, 0.0F);
    }

    public StaffScytheVfxPacket(byte kind, double x, double y, double z,
                                double tx, double ty, double tz, boolean awakened, float power) {
        this.kind = kind;
        this.x = x; this.y = y; this.z = z;
        this.tx = tx; this.ty = ty; this.tz = tz;
        this.awakened = awakened;
        this.power = Float.isFinite(power) ? Math.max(0.0F, Math.min(2000.0F, power)) : 0.0F;
    }

    public static void send(ServerLevel level, byte kind, double x, double y, double z,
                            double tx, double ty, double tz, boolean awakened) {
        send(level, kind, x, y, z, tx, ty, tz, awakened, 0.0F);
    }

    public static void send(ServerLevel level, byte kind, double x, double y, double z,
                            double tx, double ty, double tz, boolean awakened, float power) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 72.0, level.dimension())),
                new StaffScytheVfxPacket(kind, x, y, z, tx, ty, tz, awakened, power));
    }

    public static void encode(StaffScytheVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x); buf.writeDouble(msg.y); buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx); buf.writeDouble(msg.ty); buf.writeDouble(msg.tz);
        buf.writeBoolean(msg.awakened);
        buf.writeFloat(msg.power);
    }

    public static StaffScytheVfxPacket decode(FriendlyByteBuf buf) {
        return new StaffScytheVfxPacket(
                buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readBoolean(),
                buf.readFloat());
    }

    public static void handle(StaffScytheVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                StaffScytheVfxRenderer.enqueue(msg.kind, msg.x, msg.y, msg.z,
                        msg.tx, msg.ty, msg.tz, msg.awakened, msg.power)));
        ctx.get().setPacketHandled(true);
    }
}
