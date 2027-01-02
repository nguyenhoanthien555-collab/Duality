package com.ember.duality.entity.mob;

import com.ember.duality.entity.mob.client.V4MobVfxRenderer;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * S2C VFX packet for the 4 v4 custom 3D mobs (Wisp, Stalker, Sentinel, Acolyte)
 * and Warden Dragon phase-escalating arena hazards.
 */
public final class V4MobVfxPacket {

    // Core baseline kinds (0..11)
    public static final byte KIND_WISP_BOLT = 0;
    public static final byte KIND_WISP_NOVA = 1;
    public static final byte KIND_STALKER_BLINK = 2;
    public static final byte KIND_STALKER_X_SLASH = 3;
    public static final byte KIND_STALKER_REND_WAVE = 4;
    public static final byte KIND_SENTINEL_WARD = 5;
    public static final byte KIND_SENTINEL_SHATTER = 6;
    public static final byte KIND_SENTINEL_JOUST = 7;
    public static final byte KIND_SENTINEL_BASH = 8;
    public static final byte KIND_ACOLYTE_SIGIL = 9;
    public static final byte KIND_ACOLYTE_STARFALL = 10;
    public static final byte KIND_ACOLYTE_WARD_TETHER = 11;

    // 7 Elemental Wisp biome-signature VFX kinds (12..18)
    public static final byte KIND_WISP_FIRE_RING = 12;
    public static final byte KIND_WISP_WATER_BUBBLE = 13;
    public static final byte KIND_WISP_ICE_SPIKE = 14;
    public static final byte KIND_WISP_LIGHTNING_ARC = 15;
    public static final byte KIND_WISP_EARTH_BULWARK = 16;
    public static final byte KIND_WISP_NATURE_BLOOM = 17;
    public static final byte KIND_WISP_WIND_UPDRAFT = 18;

    // Umbral Stalker fluid assassin VFX kinds (19..21)
    public static final byte KIND_STALKER_CROSS_LUNGE = 19;
    public static final byte KIND_STALKER_PHANTOM_DECOY = 20;
    public static final byte KIND_STALKER_VOID_GUILLOTINE = 21;

    // Solar Sentinel cathedral paladin VFX kinds (22..24)
    public static final byte KIND_SENTINEL_CONSECRATED_SLAM = 22;
    public static final byte KIND_SENTINEL_JAVELIN = 23;
    public static final byte KIND_SENTINEL_PHALANX_AURA = 24;

    // Astral Acolyte celestial VFX kinds (25..27)
    public static final byte KIND_ACOLYTE_REPULSE = 25;
    public static final byte KIND_ACOLYTE_STAR_ORB = 26;
    public static final byte KIND_ACOLYTE_GRAVITY_WELL = 27;

    // Warden Dragon phase-escalating hazard & AAA active boss skill VFX kinds (28..36)
    public static final byte KIND_WD_SCULK_MINE = 28;
    public static final byte KIND_WD_AFTERSHOCK_RING = 29;
    public static final byte KIND_WD_SONIC_RIFT = 30;
    public static final byte KIND_WD_CRYSTAL_SHARD = 31;
    public static final byte KIND_WD_ANTIAIR_SONIC = 32;
    public static final byte KIND_WD_BURROW_ERUPTION = 33;
    public static final byte KIND_WD_SEEKING_ORB = 34;
    public static final byte KIND_WD_GRAVITY_DRAG = 35;
    public static final byte KIND_WD_ECHO_NOVA = 36;

    public final byte kind;
    public final double x, y, z;
    public final double tx, ty, tz;
    public final int argb;

    public V4MobVfxPacket(byte kind, double x, double y, double z,
                          double tx, double ty, double tz, int argb) {
        this.kind = kind;
        this.x = x; this.y = y; this.z = z;
        this.tx = tx; this.ty = ty; this.tz = tz;
        this.argb = argb;
    }

    public static void send(ServerLevel level, byte kind, double x, double y, double z,
                            double tx, double ty, double tz, int argb) {
        double range = kind >= KIND_WD_SCULK_MINE ? 112.0 : 64.0;
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, range, level.dimension())),
                new V4MobVfxPacket(kind, x, y, z, tx, ty, tz, argb));
    }

    public static void encode(V4MobVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.kind);
        buf.writeDouble(msg.x); buf.writeDouble(msg.y); buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx); buf.writeDouble(msg.ty); buf.writeDouble(msg.tz);
        buf.writeInt(msg.argb);
    }

    public static V4MobVfxPacket decode(FriendlyByteBuf buf) {
        return new V4MobVfxPacket(
                buf.readByte(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readInt());
    }

    public static void handle(V4MobVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (msg.kind >= KIND_WD_ANTIAIR_SONIC && msg.kind <= KIND_WD_ECHO_NOVA) {
                com.ember.duality.wardendragon.client.WardenDragonSkillsVfxRenderer.enqueue(
                        msg.kind, msg.x, msg.y, msg.z, msg.tx, msg.ty, msg.tz, msg.argb);
            } else {
                V4MobVfxRenderer.enqueue(msg.kind, msg.x, msg.y, msg.z, msg.tx, msg.ty, msg.tz, msg.argb);
            }
        }));
        ctx.get().setPacketHandled(true);
    }
}
