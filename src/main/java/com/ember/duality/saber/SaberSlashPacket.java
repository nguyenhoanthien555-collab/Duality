package com.ember.duality.saber;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * S2C: one wielder's saber swing, broadcast at trigger time so every tracking client can render
 * the slash arc and drive the trail from the blade's own trajectory.
 *
 * <p>Carries the minimum the renderer cannot derive: which player swung, which of the four
 * directions, which tier's colour, and the swing's start tick (so a client that receives the packet
 * late still knows where in the animation the swing already is — the trail's fade is a function of
 * age, and age is arithmetic, not state).
 *
 * <p>Deliberately carries <em>no damage, no target ids, no hit results</em>. The server is the only
 * authority on what the swing hit; this packet is a rendering instruction, and a modified client
 * can do nothing with it but draw.
 */
public class SaberSlashPacket {

    private final UUID wielderId;
    private final SaberAttackState.SlashDirection direction;
    private final SaberTier tier;
    private final long startTick;

    public SaberSlashPacket(UUID wielderId, SaberAttackState.SlashDirection direction,
                            SaberTier tier, long startTick) {
        this.wielderId = wielderId;
        this.direction = direction;
        this.tier = tier;
        this.startTick = startTick;
    }

    public UUID wielderId() {
        return this.wielderId;
    }

    public SaberAttackState.SlashDirection direction() {
        return this.direction;
    }

    public SaberTier tier() {
        return this.tier;
    }

    public long startTick() {
        return this.startTick;
    }

    public static void encode(SaberSlashPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.wielderId);
        buf.writeByte(msg.direction.ordinal());
        buf.writeByte(msg.tier.ordinal());
        buf.writeLong(msg.startTick);
    }

    public static SaberSlashPacket decode(FriendlyByteBuf buf) {
        UUID wielder = buf.readUUID();
        // Tolerant ordinal reads — the same house rule SaberTier.fromId follows for stack tags: a
        // corrupt or out-of-range byte reads as the base member instead of throwing
        // ArrayIndexOutOfBoundsException out of the network thread and killing the connection.
        SaberAttackState.SlashDirection direction =
                byOrdinal(SaberAttackState.SlashDirection.values(), buf.readByte() & 0xFF);
        SaberTier tier = byOrdinal(SaberTier.values(), buf.readByte() & 0xFF);
        long startTick = buf.readLong();
        return new SaberSlashPacket(wielder, direction, tier, startTick);
    }

    /** The enum member at {@code ordinal}, or {@code values[0]} when the wire byte is out of range. */
    private static <E> E byOrdinal(E[] values, int ordinal) {
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : values[0];
    }

    /**
     * Client side: hands the swing to both halves of its rendering — the trajectory ribbon, and the
     * held mesh's own slash clip (same packet, same client tick, so the two never disagree about
     * where in the swing they are). Nothing else consumes this packet — damage, knockback and sound
     * are all server-side and already resolved.
     */
    public static void handle(SaberSlashPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            com.ember.duality.saber.client.SaberTrailRenderer.onSwing(msg);
            com.ember.duality.saber.client.SaberHeldAnimation.onSwing(msg);
        });
        ctx.get().setPacketHandled(true);
    }

    /**
     * Broadcasts one swing to everyone tracking the wielder, the wielder included — the wielder's
     * own client renders their first-person slash from the same packet everyone else's does, so
     * first- and third-person can never disagree about the arc.
     */
    public static void broadcast(ServerPlayer wielder, SaberAttackState swing) {
        ItemStackLike stack = ItemStackLike.of(wielder);
        SaberSlashPacket packet = new SaberSlashPacket(wielder.getUUID(), swing.direction(),
                stack.tier(), swing.startTick());
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> wielder), packet);
    }

    /** Read of the wielder's held tier, isolated so the broadcast path has exactly one stack touch. */
    private record ItemStackLike(SaberTier tier) {
        static ItemStackLike of(ServerPlayer wielder) {
            return new ItemStackLike(SaberTier.of(SaberCombat.held(wielder)));
        }
    }
}
