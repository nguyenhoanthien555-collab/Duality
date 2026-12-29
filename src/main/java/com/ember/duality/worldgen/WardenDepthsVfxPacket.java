package com.ember.duality.worldgen;

import com.ember.duality.network.ModNetwork;
import com.ember.duality.worldgen.client.WardenDepthsVfxRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * Lightweight S2C visual cue packet for Warden Depths atmospheric dungeon events.
 * Carries presentation data only — zero gameplay authority.
 */
public final class WardenDepthsVfxPacket {

    public enum Type {
        SEAL_SHATTER,
        ROOM_CLEAR_BEACON,
        ARENA_ENTER,
        AWAKEN_PULSE
    }

    private final Type type;
    private final BlockPos pos;
    private final int radius;

    public WardenDepthsVfxPacket(Type type, BlockPos pos, int radius) {
        this.type = type != null ? type : Type.AWAKEN_PULSE;
        this.pos = pos != null ? pos.immutable() : BlockPos.ZERO;
        this.radius = Math.max(1, Math.min(radius, 96));
    }

    public Type type() {
        return this.type;
    }

    public BlockPos pos() {
        return this.pos;
    }

    public int radius() {
        return this.radius;
    }

    public static void encode(WardenDepthsVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.type);
        buf.writeBlockPos(msg.pos);
        buf.writeVarInt(msg.radius);
    }

    public static WardenDepthsVfxPacket decode(FriendlyByteBuf buf) {
        Type type = buf.readEnum(Type.class);
        BlockPos pos = buf.readBlockPos();
        int radius = buf.readVarInt();
        return new WardenDepthsVfxPacket(type, pos, radius);
    }

    public static void handle(WardenDepthsVfxPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> WardenDepthsVfxRenderer.spawn(msg.type, msg.pos, msg.radius)));
        ctx.get().setPacketHandled(true);
    }

    /** Sends a Warden Depths VFX pulse to players within visual range of {@code pos}. */
    public static void sendNear(ServerLevel level, Type type, BlockPos pos, int radius) {
        double maxDist = Math.max(128.0D, radius + 64.0D);
        double maxDistSq = maxDist * maxDist;
        WardenDepthsVfxPacket packet = new WardenDepthsVfxPacket(type, pos, radius);
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().distSqr(pos) <= maxDistSq) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }
}
