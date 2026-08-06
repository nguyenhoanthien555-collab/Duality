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
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;

public class CorruptionStormEvent extends DualityWorldEvent {

    /**
     * Attack-damage debuff applied for the duration of the storm.
     *
     * <p>This replaces {@code MobEffects.WEAKNESS}, which was the wrong primitive for "weaken the
     * player slightly": vanilla Weakness subtracts a <em>flat</em> 4.0 attack damage per level, and
     * an unarmed player's base attack damage is 1.0. The result was not a slight weakening but a
     * hard clamp to zero — unarmed attacks stopped registering entirely for the whole event. A
     * multiplicative modifier scales with the player's actual weapon instead of erasing weak ones.
     */
    private static final UUID CORRUPTION_ATK_ID =
            UUID.fromString("7c1f5a92-3e4b-4d18-9a6c-5b0e2f847d31");
    private static final double CORRUPTION_ATK_PENALTY = -0.15; // -15% output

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

                // Weaken player slightly — multiplicative, so it scales with their weapon
                // instead of zeroing out low base damage the way flat Weakness did.
                applyCorruption(player);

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

        // Lift the debuff from every player on the server, not just those standing in this level.
        // applyCorruption runs against level.players(), but a player can walk into a Nether portal
        // mid-storm and still be carrying the modifier; iterating level.players() here would skip
        // them and the -15% would ride along until they happened to relog. clearCorruption is
        // idempotent, so covering players who were never corrupted costs nothing.
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            clearCorruption(player);
        }

        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal("§dThe abyssal storm clears. Lingering corruption hangs in the air."));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CDiscoveryNotificationPacket("EVENT CONCLUDED", "Abyssal Corruption Residuals Remain", 0xAA00FF));
        }
    }

    /** Idempotent: re-applying while already corrupted is a no-op, so ticking is safe. */
    private static void applyCorruption(ServerPlayer player) {
        var inst = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (inst == null) return;
        if (inst.getModifier(CORRUPTION_ATK_ID) != null) return;
        inst.addTransientModifier(new AttributeModifier(CORRUPTION_ATK_ID,
                "Corruption storm attack penalty", CORRUPTION_ATK_PENALTY,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** Remove the storm's attack penalty. Safe to call when it was never applied. */
    public static void clearCorruption(ServerPlayer player) {
        var inst = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (inst != null) inst.removeModifier(CORRUPTION_ATK_ID);
    }
}
