package com.ember.duality.skilltree;

import com.ember.duality.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Server-to-client animation synchronization packet that triggers a full-body third-person
 * and dual-arm first-person anime skill choreography on all tracking clients and the caster.
 *
 * <p>Dedicated-server safe: contains zero client-side imports and dispatches client state
 * mutations exclusively inside {@link DistExecutor#unsafeRunWhenOn(Dist, Supplier)}.</p>
 */
public final class S2CAnimeAnimPacket {

    public static final int MAX_BRANCH_ID_LENGTH = 64;

    public static final byte MODE_NORMAL = 0;
    public static final byte MODE_CHARGE_HOLD = 1;
    public static final byte MODE_CLIMAX_RELEASE = 2;
    public static final byte MODE_CANCEL = 3;

    public final int entityId;
    public final String branchId;
    public final int durationTicks;
    public final int climaxTick;
    public final byte animMode;
    public final float powerScale;

    public S2CAnimeAnimPacket(int entityId, String branchId, int durationTicks, int climaxTick) {
        this(entityId, branchId, durationTicks, climaxTick, MODE_NORMAL, 1.0f);
    }

    public S2CAnimeAnimPacket(int entityId, String branchId, int durationTicks, int climaxTick,
                              byte animMode, float powerScale) {
        this.entityId = entityId;
        this.branchId = branchId == null ? "" : branchId;
        this.durationTicks = Math.max(1, durationTicks);
        this.climaxTick = Math.max(0, Math.min(this.durationTicks, climaxTick));
        this.animMode = animMode;
        this.powerScale = Float.isFinite(powerScale) ? Math.max(0.5f, Math.min(4.0f, powerScale)) : 1.0f;
    }

    public static void encode(S2CAnimeAnimPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeUtf(msg.branchId, MAX_BRANCH_ID_LENGTH);
        buf.writeVarInt(msg.durationTicks);
        buf.writeVarInt(msg.climaxTick);
        buf.writeByte(msg.animMode);
        buf.writeFloat(msg.powerScale);
    }

    public static S2CAnimeAnimPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        String branchId = buf.readUtf(MAX_BRANCH_ID_LENGTH);
        int durationTicks = buf.readVarInt();
        int climaxTick = buf.readVarInt();
        byte animMode = buf.readByte();
        float powerScale = buf.readFloat();
        return new S2CAnimeAnimPacket(entityId, branchId, durationTicks, climaxTick, animMode, powerScale);
    }

    public static void handle(S2CAnimeAnimPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.ember.duality.skilltree.client.anim.ClientAnimeAnimState.start(
                        msg.entityId, msg.branchId, msg.durationTicks, msg.climaxTick,
                        msg.animMode, msg.powerScale)));
        ctx.get().setPacketHandled(true);
    }

    /**
     * Broadcasts an anime skill animation packet to the casting player and all players tracking them.
     */
    public static void sendToTrackingAndSelf(ServerPlayer player, S2CAnimeAnimPacket packet) {
        if (player == null || packet == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }

    /**
     * Convenience overload constructing and broadcasting {@link S2CAnimeAnimPacket} for a player.
     */
    public static void sendToTrackingAndSelf(ServerPlayer player, String branchId, int durationTicks, int climaxTick) {
        sendToTrackingAndSelf(player, branchId, durationTicks, climaxTick, MODE_NORMAL, 1.0f);
    }

    /**
     * Convenience overload constructing and broadcasting {@link S2CAnimeAnimPacket} with explicit mode and power scale.
     */
    public static void sendToTrackingAndSelf(ServerPlayer player, String branchId, int durationTicks, int climaxTick,
                                             byte animMode, float powerScale) {
        if (player == null || branchId == null || branchId.isEmpty()) {
            return;
        }
        sendToTrackingAndSelf(player, new S2CAnimeAnimPacket(
                player.getId(), branchId, durationTicks, climaxTick, animMode, powerScale));
    }
}
