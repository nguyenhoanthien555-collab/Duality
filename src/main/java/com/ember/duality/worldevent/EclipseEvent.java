package com.ember.duality.worldevent;

import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexMemoryData;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.S2CDiscoveryNotificationPacket;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

public class EclipseEvent extends DualityWorldEvent {

    public EclipseEvent() {
        super("eclipse", 7200); // 6 minutes
    }

    @Override
    protected void onStart(ServerLevel level) {
        long gameTime = level.getGameTime();

        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("eclipse_started");
        worldMemory.addChronicleEntry("The Total Eclipse", "The sun was shrouded in absolute darkness.", gameTime);

        CodexMemoryData codexMemory = CodexMemoryData.get(level);
        codexMemory.completeEntry("eclipse", CodexCategory.CHRONICLE);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§8§l[WORLD EVENT] The sun is shrouded in darkness... Solar Eclipse has begun."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("SOLAR ECLIPSE", "The Sun Shrouded in Shadow", 0x555555));
        }
    }

    @Override
    protected void onTick(ServerLevel level, int remainingTicks) {
        if (remainingTicks % 40 == 0) {
            for (ServerPlayer player : level.players()) {
                double px = player.getX();
                double py = player.getY() + 1.0;
                double pz = player.getZ();

                level.sendParticles(ParticleTypes.SMOKE, px + (level.random.nextDouble() - 0.5) * 6,
                        py + level.random.nextDouble() * 2, pz + (level.random.nextDouble() - 0.5) * 6,
                        4, 0.1, 0.1, 0.1, 0.01);
            }
        }
    }

    @Override
    protected void onEnd(ServerLevel level) {
        // Sprint 36: Eclipse was the only one of the four world events that recorded nothing on
        // conclusion. Blood Moon, Holy Rain and Corruption Storm each write a consequence flag and
        // a chronicle entry, which is what WorldMemoryData reads back to shape later world state.
        // Without these the Eclipse left no trace after it ended and could not be reasoned about
        // by anything downstream, and its chronicle read as an event that began but never finished.
        long gameTime = level.getGameTime();
        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("eclipse_consequence_shadowed");
        worldMemory.addChronicleEntry("The Sun Returns", "The eclipse passed, and light reclaimed the sky.", gameTime);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§fLight returns to the realm. The Eclipse has concluded."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("EVENT CONCLUDED", "The Sun Reclaims the Sky", 0x555555));
        }
    }
}
