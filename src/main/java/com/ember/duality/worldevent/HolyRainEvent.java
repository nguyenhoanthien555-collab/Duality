package com.ember.duality.worldevent;

import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexMemoryData;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.S2CDiscoveryNotificationPacket;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

public class HolyRainEvent extends DualityWorldEvent {

    /** Warm gold, slightly larger than default so the motes read at range. */
    private static final DustParticleOptions GOLDEN_MOTE =
            new DustParticleOptions(new Vector3f(1.0f, 0.84f, 0.35f), 1.2f);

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

        // Actual rain. The event was named "Holy Rain" and announced golden rain, but never
        // touched the weather, so nothing fell from the sky for its entire duration.
        // Duration is the event's own, so the rain stops exactly when the event does.
        level.setWeatherParameters(0, getDurationTicks(), true, false);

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

                // Golden falling motes. END_ROD renders white, which is why the "golden rain"
                // read as plain white sparkles; falling dust carries an explicit colour and a
                // downward drift, so it reads as rain rather than ambient glitter.
                for (int i = 0; i < 6; i++) {
                    level.sendParticles(GOLDEN_MOTE,
                            px + (level.random.nextDouble() - 0.5) * 10,
                            py + 3.0 + level.random.nextDouble() * 4,
                            pz + (level.random.nextDouble() - 0.5) * 10,
                            1, 0.0, 0.0, 0.0, 0.0);
                }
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

        // Clear the rain this event started. Without this the sky stays overcast after the
        // event ends, since setWeatherParameters above overrode whatever was scheduled.
        level.setWeatherParameters(6000, 0, false, false);

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§eThe sacred storm subsides. The land has been purified by Holy Rain."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("PURIFICATION COMPLETE", "Land Cleansed by Holy Rain", 0xFFFF88));
        }
    }
}
