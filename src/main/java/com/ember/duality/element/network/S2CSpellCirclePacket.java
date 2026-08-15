package com.ember.duality.element.network;

import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.circle.SpellCirclePhase;
import com.ember.duality.element.skill.circle.SpellCirclePlane;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Server-to-client notification that a spell circle has entered a new casting phase.
 *
 * <p>Carries only presentation facts the server already knows: which circle definition to draw, where
 * it is pinned, and the game-time window the phase occupies. The client renders from this and advances
 * nothing on its own — there is no reverse packet and no client-side phase progression, so the visual
 * cannot contradict the authoritative cast.
 *
 * <p>{@code startTick}/{@code endTick} are server game time. Because the client's game time tracks the
 * server's, charge progress is derived rather than timed locally, which is what keeps a 20-tick
 * Blizzard channel and its circle in step.
 */
public record S2CSpellCirclePacket(
        int casterEntityId,
        ResourceLocation circleId,
        SpellCirclePhase phase,
        SpellCirclePlane plane,
        Vec3 position,
        float yaw,
        float pitch,
        float radius,
        long startTick,
        long endTick
) {
    public S2CSpellCirclePacket {
        Objects.requireNonNull(circleId, "Circle ID cannot be null in S2CSpellCirclePacket");
        Objects.requireNonNull(phase, "Phase cannot be null in S2CSpellCirclePacket");
        Objects.requireNonNull(plane, "Plane cannot be null in S2CSpellCirclePacket");
        Objects.requireNonNull(position, "Position cannot be null in S2CSpellCirclePacket");
    }

    /** Builds a phase packet from the anchor the server resolved when the cast began. */
    public static S2CSpellCirclePacket of(int casterEntityId, ResourceLocation circleId,
                                          SpellCirclePhase phase, SpellCircleAnchor anchor,
                                          long startTick, long endTick) {
        Objects.requireNonNull(anchor, "Anchor cannot be null in S2CSpellCirclePacket");
        return new S2CSpellCirclePacket(casterEntityId, circleId, phase, anchor.plane(),
                anchor.position(), anchor.yaw(), anchor.pitch(), anchor.radius(), startTick, endTick);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(casterEntityId);
        buf.writeResourceLocation(circleId);
        buf.writeByte(phase.ordinal());
        buf.writeByte(plane.ordinal());
        buf.writeDouble(position.x);
        buf.writeDouble(position.y);
        buf.writeDouble(position.z);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeFloat(radius);
        buf.writeVarLong(startTick);
        buf.writeVarLong(endTick);
    }

    public static S2CSpellCirclePacket decode(FriendlyByteBuf buf) {
        int casterId = buf.readVarInt();
        ResourceLocation circleId = buf.readResourceLocation();
        SpellCirclePhase phase = SpellCirclePhase.byIndex(buf.readByte());
        SpellCirclePlane plane = SpellCirclePlane.byIndex(buf.readByte());
        Vec3 position = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        float yaw = buf.readFloat();
        float pitch = buf.readFloat();
        float radius = buf.readFloat();
        long startTick = buf.readVarLong();
        long endTick = buf.readVarLong();
        return new S2CSpellCirclePacket(casterId, circleId, phase, plane, position, yaw, pitch, radius, startTick, endTick);
    }

    /**
     * Hands the phase to the client renderer.
     *
     * <p>Dist-guarded because the handler it calls is {@code @OnlyIn(Dist.CLIENT)}: a client that replayed
     * this packet back at a dedicated server would otherwise reach a class that does not exist there. The
     * guard makes that a no-op, and there is nothing to steal by sending it — the packet is presentation
     * only and the server reads none of it.
     */
    public static void handle(S2CSpellCirclePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientElementNetworkHandler.handleSpellCircle(msg)));
        ctx.get().setPacketHandled(true);
    }
}
