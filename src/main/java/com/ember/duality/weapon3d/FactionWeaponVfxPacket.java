package com.ember.duality.weapon3d;

import com.ember.duality.network.ModNetwork;
import com.ember.duality.weapon3d.client.FactionWeaponVfxRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Purely cosmetic S2C packet spawning coded-geometry 3D active-skill VFX for all 11 Faction Weapons.
 * Carries NO damage, status, or gameplay authority.
 */
public final class FactionWeaponVfxPacket {

    public static final byte KIND_GODSLAYER_CLEAVE = 0;
    public static final byte KIND_AEGIS_SLAM = 1;
    public static final byte KIND_THUNDERHEART_SLAM = 2;
    public static final byte KIND_BLOODFIRE_OVERDRIVE = 3;
    public static final byte KIND_STORMCHAIN_TETHER = 4;
    public static final byte KIND_ASTRAL_LUNGE = 5;
    public static final byte KIND_LEVIATHAN_RIPTIDE = 6;
    public static final byte KIND_UMBRAL_BLINK = 7;
    public static final byte KIND_SOULREAPER_ARC = 8;
    public static final byte KIND_ABYSSAL_SUNDER = 9;
    public static final byte KIND_EVERGUARD_RALLY = 10;

    public final byte kind;
    public final double x;
    public final double y;
    public final double z;
    public final double tx;
    public final double ty;
    public final double tz;
    public final float yaw;
    public final float scale;
    public final int intensity;

    public FactionWeaponVfxPacket(byte kind, double x, double y, double z,
                                  double tx, double ty, double tz,
                                  float yaw, float scale, int intensity) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.z = z;
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.yaw = yaw;
        this.scale = scale;
        this.intensity = intensity;
    }

    public static FactionWeaponVfxPacket point(byte kind, double x, double y, double z,
                                               float yaw, float scale, int intensity) {
        return new FactionWeaponVfxPacket(kind, x, y, z, x, y, z, yaw, scale, intensity);
    }

    public static FactionWeaponVfxPacket line(byte kind, double x, double y, double z,
                                              double tx, double ty, double tz,
                                              float yaw, float scale, int intensity) {
        return new FactionWeaponVfxPacket(kind, x, y, z, tx, ty, tz, yaw, scale, intensity);
    }

    public static void send(ServerLevel level, FactionWeaponVfxPacket packet) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        packet.x, packet.y, packet.z, 64.0D, level.dimension())),
                packet);
    }

    public static void encode(FactionWeaponVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx);
        buf.writeDouble(msg.ty);
        buf.writeDouble(msg.tz);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.scale);
        buf.writeVarInt(msg.intensity);
    }

    public static FactionWeaponVfxPacket decode(FriendlyByteBuf buf) {
        return new FactionWeaponVfxPacket(
                buf.readByte(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt());
    }

    public static void handle(FactionWeaponVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                FactionWeaponVfxRenderer.enqueue(msg.kind, msg.x, msg.y, msg.z,
                        msg.tx, msg.ty, msg.tz, msg.yaw, msg.scale, msg.intensity)));
        ctx.get().setPacketHandled(true);
    }
}
