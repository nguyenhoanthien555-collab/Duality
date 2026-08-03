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

public class BloodMoonEvent extends DualityWorldEvent {

    public BloodMoonEvent() {
        super("blood_moon", 7200); // 6 minutes
    }

    @Override
    protected void onStart(ServerLevel level) {
        long gameTime = level.getGameTime();

        // 1. World Memory & Chronicle Record
        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("blood_moon_started");
        worldMemory.addChronicleEntry("The Crimson Horizon", "A sinister Blood Moon rose over the realm.", gameTime);

        // 2. Codex Entry
        CodexMemoryData codexMemory = CodexMemoryData.get(level);
        codexMemory.completeEntry("blood_moon", CodexCategory.CHRONICLE);

        // 3. Cinematic Announcement & Toast to all online players
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§c§l[WORLD EVENT] The sky turns crimson... Blood Moon has begun."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("BLOOD MOON", "The Crimson Horizon Rises", 0xFF0000));
        }
    }

    @Override
    protected void onTick(ServerLevel level, int remainingTicks) {
        if (remainingTicks % 40 == 0) { // Every 2 seconds
            for (ServerPlayer player : level.players()) {
                double px = player.getX();
                double py = player.getY() + 1.0;
                double pz = player.getZ();

                // Spawn Crimson particles around players
                level.sendParticles(ParticleTypes.FLAME, px + (level.random.nextDouble() - 0.5) * 6,
                        py + level.random.nextDouble() * 2, pz + (level.random.nextDouble() - 0.5) * 6,
                        3, 0.1, 0.1, 0.1, 0.02);

                // Empower hostile mobs in 30 block radius around player
                player.level().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(30.0)).forEach(mob -> {
                    mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0, false, false));
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0, false, false));
                });
            }
        }
    }

    @Override
    protected void onEnd(ServerLevel level) {
        long gameTime = level.getGameTime();
        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        worldMemory.recordEvent("blood_moon_consequence_cursed");
        worldMemory.addChronicleEntry("Aftermath of the Blood Moon", "The crimson haze subsided, leaving cursed remnants upon the soil.", gameTime);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§eThe crimson haze fades... Cursed remnants linger on the land."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("EVENT ENDED", "Blood Moon Cursed Remnants Linger", 0xCC0000));
        }
    }
}
