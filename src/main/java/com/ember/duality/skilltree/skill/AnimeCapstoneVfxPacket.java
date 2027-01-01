package com.ember.duality.skilltree.skill;

import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * S2C world VFX, aura sync, and layered SFX packet for all 12 Anime Signature Capstones.
 *
 * <p>Dedicated-server safe: contains zero client-class imports and dispatches strictly through
 * {@link DistExecutor#unsafeRunWhenOn(Dist, Supplier)}.</p>
 */
public final class AnimeCapstoneVfxPacket {

    /** Subtle cast windup cue broadcast at frame 0. */
    public static final byte STAGE_WINDUP = 0;
    /** Primary climax execution burst, projectile launch, domain deployment, or avatar activation. */
    public static final byte STAGE_CLIMAX = 1;
    /** Periodic domain slash, sword-light strike, stage-1 implosion, or avatar melee seismic wave. */
    public static final byte STAGE_TICK = 2;
    /** Finale burst: Hollow implosion, Rasenshuriken vortex, Giant Sky-Sword, Equinox blast, Avatar expiry, or Heavenly delayed X-cut. */
    public static final byte STAGE_FINALE = 3;
    /** Syncs persistent player aura visuals (Zone 120% / Sovereign Astral Avatar) onto the entity. */
    public static final byte STAGE_AURA_SYNC = 4;
    /** Lightweight 3D anime VFX + bespoke SFX for passive Milestones 5/10/15 (NO impact frame!). */
    public static final byte STAGE_MILESTONE = 5;

    private static final int MAX_BRANCH_LEN = 48;

    public final String branchId;
    public final byte stage;
    public final int casterEntityId;
    public final double x;
    public final double y;
    public final double z;
    public final double tx;
    public final double ty;
    public final double tz;
    public final float radius;
    public final int durationTicks;
    public final float intensity;

    public AnimeCapstoneVfxPacket(String branchId, byte stage, int casterEntityId,
                                  double x, double y, double z,
                                  double tx, double ty, double tz,
                                  float radius, int durationTicks, float intensity) {
        this.branchId = branchId != null ? branchId : "";
        this.stage = stage;
        this.casterEntityId = casterEntityId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.radius = Float.isFinite(radius) ? Math.max(0.1f, Math.min(32.0f, radius)) : 1.0f;
        this.durationTicks = Math.max(1, Math.min(600, durationTicks));
        this.intensity = Float.isFinite(intensity) ? Math.max(0.0f, Math.min(5.0f, intensity)) : 1.0f;
    }

    public static void encode(AnimeCapstoneVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.branchId, MAX_BRANCH_LEN);
        buf.writeByte(msg.stage);
        buf.writeVarInt(msg.casterEntityId);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeDouble(msg.tx);
        buf.writeDouble(msg.ty);
        buf.writeDouble(msg.tz);
        buf.writeFloat(msg.radius);
        buf.writeVarInt(msg.durationTicks);
        buf.writeFloat(msg.intensity);
    }

    public static AnimeCapstoneVfxPacket decode(FriendlyByteBuf buf) {
        return new AnimeCapstoneVfxPacket(
                buf.readUtf(MAX_BRANCH_LEN),
                buf.readByte(),
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readFloat());
    }

    public static void handle(AnimeCapstoneVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.ember.duality.skilltree.skill.client.ClientCapstoneVfxState.handlePacket(msg)));
        ctx.get().setPacketHandled(true);
    }

    public static void sendNear(ServerLevel level, double x, double y, double z, AnimeCapstoneVfxPacket packet) {
        if (level == null || packet == null) return;
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(x, y, z, 80.0, level.dimension())),
                packet);
    }

    public static void sendTrackingAndSelf(ServerPlayer player, AnimeCapstoneVfxPacket packet) {
        if (player == null || packet == null) return;
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                packet);
    }
}
