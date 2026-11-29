package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-side presentation for Thunderheart's Energized release.
 *
 * <p>The hit itself is intentionally still dealt by {@link ThunderheartItem} at swing time. This class only
 * owns a short-lived visual state: a large core opens around the target, contracts over several ticks, holds
 * for one compression beat, and then releases. The one pending slot is finite and is cleared on delivery or
 * rollback, so it cannot accumulate work when a player attacks repeatedly.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ThunderheartEvents {

    static final String KEY_PENDING = "duality_thunderheart_core";
    private static final String TARGET_ID = "target";
    private static final String START = "start";
    private static final String X = "x";
    private static final String Y = "y";
    private static final String Z = "z";

    /** Ten ticks: opening, contraction, a compression beat, and release. */
    private static final int RELEASE_TICKS = 10;

    private ThunderheartEvents() {
    }

    /** Starts one visual release at the target's current position. */
    static void schedule(ServerPlayer player, LivingEntity target) {
        CompoundTag pending = new CompoundTag();
        pending.putInt(TARGET_ID, target.getId());
        pending.putLong(START, player.level().getGameTime());
        pending.putDouble(X, target.getX());
        pending.putDouble(Y, target.getY());
        pending.putDouble(Z, target.getZ());
        player.getPersistentData().put(KEY_PENDING, pending);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        CompoundTag data = player.getPersistentData();
        if (!data.contains(KEY_PENDING)) return;

        CompoundTag pending = data.getCompound(KEY_PENDING);
        long elapsed = player.level().getGameTime() - pending.getLong(START);
        if (elapsed < 0 || elapsed > RELEASE_TICKS) {
            data.remove(KEY_PENDING);
            return;
        }

        ServerLevel level = player.serverLevel();
        Entity entity = level.getEntity(pending.getInt(TARGET_ID));
        double x = pending.getDouble(X);
        double y = pending.getDouble(Y);
        double z = pending.getDouble(Z);
        if (entity instanceof LivingEntity target) {
            x = target.getX();
            y = target.getY();
            z = target.getZ();
        }

        if (elapsed == 0) {
            level.playSound(null, x, y, z, ModSounds.THUNDERHEART_SURGE.get(),
                    SoundSource.PLAYERS, 0.35f, 0.65f);
        }

        if (elapsed < 8) {
            double progress = elapsed / 7.0;
            double radius = Math.max(1.5, entity instanceof LivingEntity target
                    ? target.getBbWidth() * 1.8 : 1.5) * (1.0 - progress * 0.78);
            double height = Math.max(1.5, entity instanceof LivingEntity target
                    ? target.getBbHeight() * 0.9 : 1.5);
            drawCore(level, x, y + height * 0.5, z, radius, height, elapsed);
        } else if (elapsed == 8) {
            // The pause is deliberate: a single compressed point makes the release read as pressure before
            // the outward energy is allowed to escape.
            level.sendParticles(ParticleTypes.GLOW, x, y + 0.8, z, 16, 0.08, 0.08, 0.08, 0.02);
            level.playSound(null, x, y, z, ModSounds.THUNDERHEART_SURGE.get(),
                    SoundSource.PLAYERS, 0.55f, 1.35f);
        } else if (elapsed == 9) {
            release(level, x, y, z);
        } else {
            data.remove(KEY_PENDING);
        }
    }

    private static void drawCore(ServerLevel level, double x, double y, double z,
                                 double radius, double height, long tick) {
        int points = 18;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points + tick * 0.18;
            double ringY = y + Math.sin(angle * 2.0 + tick * 0.12) * height * 0.28;
            level.sendParticles(ParticleTypes.END_ROD,
                    x + Math.cos(angle) * radius, ringY, z + Math.sin(angle) * radius,
                    1, 0.02, 0.02, 0.02, 0.01);
            if ((i + tick) % 3 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        x + Math.cos(angle) * radius * 0.72,
                        y + Math.sin(angle) * 2.0 * height * 0.2,
                        z + Math.sin(angle) * radius * 0.72,
                        1, 0.02, 0.02, 0.02, 0.02);
            }
        }
        level.sendParticles(ParticleTypes.GLOW, x, y, z, 5, radius * 0.22, height * 0.18, radius * 0.22, 0.01);
    }

    private static void release(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.FLASH, x, y + 0.8, z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.FIREWORK, x, y + 0.8, z,
                24, 0.45, 0.45, 0.45, 0.12);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y + 0.8, z,
                20, 0.75, 0.75, 0.75, 0.08);
        level.playSound(null, x, y, z, ModSounds.THUNDERHEART_SURGE.get(),
                SoundSource.PLAYERS, 0.95f, 1.05f);
    }
}
