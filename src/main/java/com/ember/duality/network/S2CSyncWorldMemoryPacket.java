package com.ember.duality.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server-to-Client packet for synchronizing WorldMemory, EnemyMemory, and CodexMemory to client GUI.
 */
public class S2CSyncWorldMemoryPacket {

    private final CompoundTag memoryData;

    public S2CSyncWorldMemoryPacket(CompoundTag memoryData) {
        this.memoryData = memoryData;
    }

    public static void encode(S2CSyncWorldMemoryPacket msg, FriendlyByteBuf buf) {
        buf.writeNbt(msg.memoryData);
    }

    public static S2CSyncWorldMemoryPacket decode(FriendlyByteBuf buf) {
        return new S2CSyncWorldMemoryPacket(buf.readNbt());
    }

    public static void handle(S2CSyncWorldMemoryPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                // Client-side cached memory tag for Codex GUI
                ClientMemoryCache.updateCache(msg.memoryData);
            });
        });
        ctx.get().setPacketHandled(true);
    }

    public static class ClientMemoryCache {
        private static CompoundTag cachedData = new CompoundTag();

        public static void updateCache(CompoundTag tag) {
            if (tag != null) cachedData = tag;
        }

        public static CompoundTag getCache() {
            return cachedData;
        }
    }
}
