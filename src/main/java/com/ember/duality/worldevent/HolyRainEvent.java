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
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.network.PacketDistributor;

public class HolyRainEvent extends DualityWorldEvent {

    public HolyRainEvent() {
        super("holy_rain", 6000); // 5 minutes
    }

    @Override
    protected void onStart(ServerLevel level) {
        long gameTime = level.getGameTime();

        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("holy_rain_started");
        worldMemory.addChronicleEntry("Sacred Downpour", "Golden rain descended from the heavens.", gameTime);

        CodexMemoryData codexMemory = CodexMemoryData.get(level);
        codexMemory.completeEntry("holy_rain", CodexCategory.CHRONICLE);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§e§l[WORLD EVENT] Sacred droplets fall from the heavens... Holy Rain has begun."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("HOLY RAIN", "Sacred Downpour Descends", 0xFFFF88));
        }
    }

    @Override
    protected void onTick(ServerLevel level, int remainingTicks) {
        if (remainingTicks % 40 == 0) {
            for (ServerPlayer player : level.players()) {
                double px = player.getX();
                double py = player.getY() + 1.0;
                double pz = player.getZ();

                // Golden particles
                level.sendParticles(ParticleTypes.END_ROD, px + (level.random.nextDouble() - 0.5) * 6,
                        py + level.random.nextDouble() * 2, pz + (level.random.nextDouble() - 0.5) * 6,
                        2, 0.1, 0.1, 0.1, 0.01);

                // Heal player
                if (player.getHealth() < player.getMaxHealth()) {
                    player.heal(1.0f);
                }

                // Smite nearby undead
                player.level().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(15.0)).forEach(mob -> {
                    if (mob.isInvertedHealAndHarm()) {
                        mob.hurt(mob.damageSources().magic(), 2.0f);
                    }
                });
            }
        }
    }

    @Override
    protected void onEnd(ServerLevel level) {
        long gameTime = level.getGameTime();
        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("holy_rain_consequence_purified");
        worldMemory.addChronicleEntry("Purification of the Realm", "The sacred storm subsides, having cleansed darkness from the land.", gameTime);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§eThe sacred storm subsides. The land has been purified by Holy Rain."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("PURIFICATION COMPLETE", "Land Cleansed by Holy Rain", 0xFFFF88));
        }
    }
}
