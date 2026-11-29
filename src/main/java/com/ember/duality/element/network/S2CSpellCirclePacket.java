package com.ember.duality.element.network;

import com.ember.duality.element.skill.circle.SpellCircleAnchor;
import com.ember.duality.element.skill.circle.SpellCirclePhase;
import com.ember.duality.element.skill.circle.SpellCirclePlane;
import com.ember.duality.element.skill.circle.SpellCircleRung;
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
 *
 * <p>{@code charmRung} is the one field the anchor does not supply, because it belongs to the caster's
 * equipment rather than to the placement of the cast. It rides along so the client can draw a
 * Masterwork inscription differently from a Basic one; see {@link SpellCircleRung} for what it moves
 * and, more importantly, for what it deliberately does not.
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
        long endTick,
        int charmRung
) {
    public S2CSpellCirclePacket {
        Objects.requireNonNull(circleId, "Circle ID cannot be null in S2CSpellCirclePacket");
        Objects.requireNonNull(phase, "Phase cannot be null in S2CSpellCirclePacket");
        Objects.requireNonNull(plane, "Plane cannot be null in S2CSpellCirclePacket");
        Objects.requireNonNull(position, "Position cannot be null in S2CSpellCirclePacket");
        // Floored rather than rejected: a rung is presentation, and a malformed one should degrade a
        // circle to the bottom of the ladder rather than drop the only telegraph of an active cast.
        charmRung = Math.max(1, charmRung);
    }

    /**
     * Builds a phase packet from the anchor the server resolved when the cast began.
     *
     * <p>The rung is passed separately because {@code SpellCircleAnchor} describes where a cast is and
     * how wide, and the Charm that threw it is neither.
     */
    public static S2CSpellCirclePacket of(int casterEntityId, ResourceLocation circleId,
                                          SpellCirclePhase phase, SpellCircleAnchor anchor,
                                          long startTick, long endTick, int charmRung) {
        Objects.requireNonNull(anchor, "Anchor cannot be null in S2CSpellCirclePacket");
        return new S2CSpellCirclePacket(casterEntityId, circleId, phase, anchor.plane(),
                anchor.position(), anchor.yaw(), anchor.pitch(), anchor.radius(), startTick, endTick,
                charmRung);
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
        buf.writeVarInt(charmRung);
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
        int charmRung = buf.readVarInt();
        return new S2CSpellCirclePacket(casterId, circleId, phase, plane, position, yaw, pitch, radius,
                startTick, endTick, charmRung);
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
