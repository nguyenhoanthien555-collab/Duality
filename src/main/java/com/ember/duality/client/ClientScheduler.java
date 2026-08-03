package com.ember.duality.client;

import com.ember.duality.Duality;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central timing utility shared by all client renderer modules.
 *
 * Provides a unified scheduling system for delays, repeating tasks,
 * animation interpolation, and fade curves. All renderers use this
 * scheduler instead of creating their own timers — ensuring
 * consistent frame timing and preventing timer drift.
 *
 * Does NOT render anything. Only manages scheduled callbacks.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §11 — Performance Guidelines (Caching)
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientScheduler {

    /** Pending one-shot tasks: task ID → (remaining ticks, callback). */
    private static final Map<String, DelayedTask> delayed = new ConcurrentHashMap<>();

    /** Repeating tasks: task ID → (interval ticks, elapsed, callback). */
    private static final Map<String, RepeatingTask> repeating = new ConcurrentHashMap<>();

    /** Animation state: animation ID → (current tick, total ticks). */
    private static final Map<String, float[]> animations = new ConcurrentHashMap<>();

    private static long tickCounter;

    private ClientScheduler() {}

    // ===== DELAY =====

    /** Run a callback after a number of ticks. Returns a task ID for cancellation. */
    public static String delay(int ticks, Runnable callback) {
        String id = UUID.randomUUID().toString();
        delayed.put(id, new DelayedTask(ticks, callback));
        return id;
    }

    /** Run a callback on the very next tick. */
    public static String nextTick(Runnable callback) {
        return delay(1, callback);
    }

    // ===== REPEAT =====

    /** Run a callback every N ticks until cancelled. Returns a task ID. */
    public static String repeat(int intervalTicks, Runnable callback) {
        String id = UUID.randomUUID().toString();
        repeating.put(id, new RepeatingTask(intervalTicks, 0, callback));
        return id;
    }

    /** Run a callback every tick. */
    public static String everyTick(Runnable callback) {
        return repeat(1, callback);
    }

    // ===== ANIMATION =====

    /** Register an animation. Returns ID for progress queries. */
    public static String animate(int durationTicks) {
        String id = UUID.randomUUID().toString();
        animations.put(id, new float[] { 0f, (float) durationTicks });
        return id;
    }

    /** Get animation progress as 0.0 → 1.0. */
    public static float getAnimationProgress(String animationId) {
        float[] state = animations.get(animationId);
        if (state == null) return 1.0f;
        return Math.min(1.0f, state[0] / state[1]);
    }

    /** Returns true if the animation has completed. */
    public static boolean isAnimationComplete(String animationId) {
        return getAnimationProgress(animationId) >= 1.0f;
    }

    // ===== FADE =====

    /** Compute a fade alpha value from animation progress. */
    public static float fadeIn(String animationId) {
        return easeOut(getAnimationProgress(animationId));
    }

    public static float fadeOut(String animationId) {
        return 1.0f - easeIn(getAnimationProgress(animationId));
    }

    // ===== CANCEL =====

    /** Cancel any scheduled task or animation. */
    public static void cancel(String taskId) {
        delayed.remove(taskId);
        repeating.remove(taskId);
        animations.remove(taskId);
    }

    /** Cancel all scheduled tasks and animations. */
    public static void cancelAll() {
        delayed.clear();
        repeating.clear();
        animations.clear();
    }

    // ===== EASING =====

    private static float easeIn(float t) { return t * t; }
    private static float easeOut(float t) { return 1.0f - (1.0f - t) * (1.0f - t); }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        tickCounter++;

        // Process delayed tasks
        List<String> completedDelays = new ArrayList<>();
        for (Map.Entry<String, DelayedTask> entry : delayed.entrySet()) {
            entry.getValue().remaining--;
            if (entry.getValue().remaining <= 0) {
                completedDelays.add(entry.getKey());
            }
        }
        for (String id : completedDelays) {
            DelayedTask task = delayed.remove(id);
            if (task != null) task.callback.run();
        }

        // Process repeating tasks
        for (RepeatingTask task : repeating.values()) {
            task.elapsed++;
            if (task.elapsed >= task.interval) {
                task.elapsed = 0;
                task.callback.run();
            }
        }

        // Advance animations
        for (float[] state : animations.values()) {
            if (state[0] < state[1]) {
                state[0]++;
            }
        }
    }

    // ===== INNER TYPES =====

    private static class DelayedTask {
        int remaining;
        final Runnable callback;
        DelayedTask(int remaining, Runnable callback) {
            this.remaining = remaining;
            this.callback = callback;
        }
    }

    private static class RepeatingTask {
        final int interval;
        int elapsed;
        final Runnable callback;
        RepeatingTask(int interval, int elapsed, Runnable callback) {
            this.interval = interval;
            this.elapsed = elapsed;
            this.callback = callback;
        }
    }
}
