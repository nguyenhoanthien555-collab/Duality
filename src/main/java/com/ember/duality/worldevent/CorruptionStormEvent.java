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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.network.PacketDistributor;

public class CorruptionStormEvent extends DualityWorldEvent {

    public CorruptionStormEvent() {
        super("corruption_storm", 6000); // 5 minutes
    }

    @Override
    protected void onStart(ServerLevel level) {
        long gameTime = level.getGameTime();

        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("corruption_storm_started");
        worldMemory.addChronicleEntry("Abyssal Tempest", "A corruption storm swept across the lands.", gameTime);

        CodexMemoryData codexMemory = CodexMemoryData.get(level);
        codexMemory.completeEntry("corruption_storm", CodexCategory.CHRONICLE);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§5§l[WORLD EVENT] Abyssal corruption engulfs the air... Corruption Storm has begun."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("CORRUPTION STORM", "Abyssal Tempest Engulfs Realm", 0xAA00FF));
        }
    }

    @Override
    protected void onTick(ServerLevel level, int remainingTicks) {
        if (remainingTicks % 40 == 0) {
            for (ServerPlayer player : level.players()) {
                double px = player.getX();
                double py = player.getY() + 1.0;
                double pz = player.getZ();

                // Dark purple particles
                level.sendParticles(ParticleTypes.PORTAL, px + (level.random.nextDouble() - 0.5) * 6,
                        py + level.random.nextDouble() * 2, pz + (level.random.nextDouble() - 0.5) * 6,
                        5, 0.1, 0.1, 0.1, 0.05);

                // Weaken player slightly
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, false));

                // Buff dark monsters nearby
                player.level().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(20.0)).forEach(mob -> {
                    mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 1, false, false));
                });
            }
        }
    }

    @Override
    protected void onEnd(ServerLevel level) {
        long gameTime = level.getGameTime();
        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("corruption_storm_consequence_corrupted");
        worldMemory.addChronicleEntry("Abyssal Residual Haze", "The storm clears, leaving volatile abyssal residue in the air.", gameTime);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§dThe abyssal storm clears. Lingering corruption hangs in the air."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("EVENT CONCLUDED", "Abyssal Corruption Residuals Remain", 0xAA00FF));
        }
    }
}
