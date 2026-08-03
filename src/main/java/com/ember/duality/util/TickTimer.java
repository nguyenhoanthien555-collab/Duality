package com.ember.duality.util;

import net.minecraft.world.level.Level;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Unified game-tick timer replacing System.currentTimeMillis().
 * Uses Minecraft's built-in game time (tick counter) for cooldowns,
 * animations, and duration tracking. Survives game pause, server lag,
 * and tick rate changes correctly.
 */
public final class TickTimer {

    private TickTimer() {}

    /** Get current game ticks from a Level. Works on both client and server. */
    public static long now(Level level) {
        return level.getGameTime();
    }

    /** Get current game ticks from the client level. Client-side only. */
    @OnlyIn(Dist.CLIENT)
    public static long clientNow() {
        var level = Minecraft.getInstance().level;
        return level != null ? level.getGameTime() : 0;
    }

    /** Returns a future tick value for cooldown expiration. */
    public static long cooldownEnd(Level level, int cooldownTicks) {
        return level.getGameTime() + cooldownTicks;
    }

    /** Returns true if the cooldown has expired. */
    public static boolean isExpired(Level level, long cooldownEndTick) {
        return level.getGameTime() >= cooldownEndTick;
    }

    /** Elapsed ticks since a start tick. */
    public static long elapsed(Level level, long startTick) {
        return level.getGameTime() - startTick;
    }

    /** Elapsed ticks on the client. */
    @OnlyIn(Dist.CLIENT)
    public static long clientElapsed(long startTick) {
        return clientNow() - startTick;
    }

    /** Convert old System.currentTimeMillis() to approximate tick count. */
    public static long legacyToTicks(long millis, Level level) {
        long nowMs = System.currentTimeMillis();
        long ageMs = nowMs - millis;
        return level.getGameTime() - (ageMs / 50);
    }
}
