package com.ember.duality.saber;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * S2C: a plunge has landed — where, and which tier's colour to draw it in. Broadcast at impact so every
 * tracking client can draw the ground shockwave ring the slam deserves.
 *
 * <p>The plunge slam is resolved entirely server-side ({@link SaberCombat#plungeImpact}); the client cannot
 * know the exact landing tick or position on its own, so — exactly like {@link SaberSlashPacket} carries the
 * swing to the trail — this carries the impact to the ring renderer. It is a <em>rendering instruction</em>:
 * the damage, the knockback and the cooldown are all already applied server-side, and a modified client can
 * do nothing with this packet but draw a ring.
 *
 * <p>Carries the minimum the renderer cannot derive: the impact point (the slam centre) and the tier (its
 * colour). No radius rides the wire — the ring is drawn to {@link SaberRules#PLUNGE_RADIUS}, the same
 * authority the slam's AoE uses, so the visible ring is an honest telegraph of what the slam actually hit.
 */
public class SaberPlungeImpactPacket {

    private final double x;
    private final double y;
    private final double z;
    private final SaberTier tier;

    public SaberPlungeImpactPacket(double x, double y, double z, SaberTier tier) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.tier = tier;
    }

    public double x() {
        return this.x;
    }

    public double y() {
        return this.y;
    }

    public double z() {
        return this.z;
    }

    public SaberTier tier() {
        return this.tier;
    }

    public static void encode(SaberPlungeImpactPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeByte(msg.tier.ordinal());
    }

    public static SaberPlungeImpactPacket decode(FriendlyByteBuf buf) {
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        // Tolerant ordinal read — the same house rule SaberSlashPacket follows: a corrupt or out-of-range
        // byte reads as the base tier instead of throwing out of the network thread and killing the link.
        SaberTier[] tiers = SaberTier.values();
        int ordinal = buf.readByte() & 0xFF;
        SaberTier tier = ordinal >= 0 && ordinal < tiers.length ? tiers[ordinal] : tiers[0];
        return new SaberPlungeImpactPacket(x, y, z, tier);
    }

    /**
     * Client side: hands the impact to the ring renderer. Dist-guarded so the client-only renderer is never
     * referenced on a dedicated server, even if a modified client sends this S2C packet the wrong way — the
     * channel carries no {@code NetworkDirection}, so the guard makes a wrong-side arrival a no-op instead of
     * a {@code NoClassDefFoundError}. (The safe pattern this package's audit settled on.)
     */
    public static void handle(SaberPlungeImpactPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> applyClient(msg)));
        ctx.get().setPacketHandled(true);
    }

    private static void applyClient(SaberPlungeImpactPacket msg) {
        com.ember.duality.saber.client.SaberPlungeRingRenderer.onImpact(msg);
    }

    /**
     * Broadcasts one plunge impact to everyone tracking the wielder, the wielder included — the wielder's own
     * client draws the ring under their feet from the same packet everyone else's does.
     */
    public static void broadcast(ServerPlayer wielder, double x, double y, double z, SaberTier tier) {
        SaberPlungeImpactPacket packet = new SaberPlungeImpactPacket(x, y, z, tier);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> wielder), packet);
    }
}
