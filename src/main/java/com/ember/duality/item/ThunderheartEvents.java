package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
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

    /** Short trailing echo after the tick-0 burst (v3.0.0 fixes the old 9-tick VFX desync). */
    private static final int RELEASE_TICKS = 4;

    private ThunderheartEvents() {
    }

    /** Fires the synchronized tick-0 lightning pillar VFX immediately and tracks a brief trailing spark echo. */
    static void schedule(ServerPlayer player, LivingEntity target) {
        ServerLevel level = player.serverLevel();
        double x = target.getX();
        double y = target.getY();
        double z = target.getZ();

        // Synchronized tick-0 release matching damage application exactly.
        release(level, x, y, z);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_THUNDERHEART_SLAM, x, y, z, player.getYRot(), 1.0f, 4));

        CompoundTag pending = new CompoundTag();
        pending.putInt(TARGET_ID, target.getId());
        pending.putLong(START, player.level().getGameTime());
        pending.putDouble(X, x);
        pending.putDouble(Y, y);
        pending.putDouble(Z, z);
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
        if (elapsed < 0 || elapsed >= RELEASE_TICKS) {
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

        double progress = elapsed / (double) RELEASE_TICKS;
        double radius = Math.max(0.8, 1.8 * (1.0 - progress * 0.6));
        double height = entity instanceof LivingEntity target ? Math.max(1.2, target.getBbHeight()) : 1.5;
        drawCore(level, x, y + height * 0.5, z, radius, height, elapsed);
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
