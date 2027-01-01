package com.ember.duality.skilltree.skill.client;

import com.ember.duality.Duality;
import com.ember.duality.registry.DualityConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Lightweight, distance-attenuated camera-tremor / earthquake hook for Anime Signature Capstones.
 *
 * <p>Applies gently capped pitch, yaw, and roll micro-tremors during
 * {@link ViewportEvent.ComputeCameraAngles} with smooth quadratic decay so heavy impacts
 * (such as Azure Lotus Sky-Spear Plunge, Hollow Collapse, Rasenshuriken, Equinox Fury Lotus,
 * Solar Judgment, and Conqueror's Wrath) feel weighty without causing motion sickness.</p>
 *
 * <p>Automatically clears on logout, respawn clone, or via {@link ClientCapstoneVfxState#clear()}.</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AnimeCameraShake {

    /** Maximum world-space distance (blocks) at which players feel capstone earthquake tremors. */
    public static final double MAX_RANGE = 24.0;

    // Gently capped angular limits so peak tremors feel crisp and never nauseating
    private static final float MAX_PITCH_DEG = 1.25f;
    private static final float MAX_YAW_DEG = 1.00f;
    private static final float MAX_ROLL_DEG = 0.85f;
    private static final float MAX_STRENGTH = 1.25f;

    private static long startNanos = 0L;
    private static float durationSec = 0.0f;
    private static float strength = 0.0f;

    private AnimeCameraShake() {}

    /**
     * Triggers an unattenuated local camera tremor (respecting {@code DualityConfig.cameraShakeStrength}).
     *
     * @param intensity     Base tremor intensity (typical light earthquake: {@code 0.45f..0.60f}).
     * @param durationTicks Tremor duration in game ticks (20 ticks = 1.0s).
     */
    public static void trigger(float intensity, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || durationTicks <= 0 || intensity <= 0.0f) {
            return;
        }
        applyTremor(intensity, durationTicks);
    }

    /**
     * Triggers a distance-attenuated earthquake tremor centered at world coordinates {@code (x, y, z)}.
     * Clients further than {@value #MAX_RANGE} blocks away receive zero shake.
     *
     * @param x             Impact world X coordinate.
     * @param y             Impact world Y coordinate.
     * @param z             Impact world Z coordinate.
     * @param intensity     Base tremor intensity at epicenter (e.g. {@code 0.55f}).
     * @param durationTicks Tremor duration in game ticks (e.g. {@code 14}).
     */
    public static void triggerAt(double x, double y, double z, float intensity, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || durationTicks <= 0 || intensity <= 0.0f) {
            return;
        }
        double distSq = mc.player.distanceToSqr(x, y, z);
        if (distSq > MAX_RANGE * MAX_RANGE) {
            return;
        }
        double dist = Math.sqrt(distSq);
        float atten = (float) (1.0 - dist / MAX_RANGE);
        float scaled = intensity * atten * atten;
        if (scaled <= 0.004f) {
            return;
        }
        applyTremor(scaled, durationTicks);
    }

    private static void applyTremor(float scaledIntensity, int durationTicks) {
        float cfg = (DualityConfig.cameraShakeStrength != null && DualityConfig.COMMON_SPEC.isLoaded())
                ? (float) Math.max(0.0, Math.min(2.0, DualityConfig.cameraShakeStrength.get()))
                : 0.5f;
        if (cfg <= 0.001f) {
            return;
        }
        // Default config 0.5 maps cleanly to 1.0x authored intensity
        float next = Mth.clamp(scaledIntensity * (cfg * 2.0f), 0.0f, MAX_STRENGTH);
        if (next <= 0.004f) {
            return;
        }
        long now = System.nanoTime();
        float remaining = currentStrength(now);
        if (next >= remaining) {
            startNanos = now;
            durationSec = durationTicks / 20.0f;
            strength = next;
        }
    }

    /** Immediately resets any active camera tremor. */
    public static void clear() {
        startNanos = 0L;
        durationSec = 0.0f;
        strength = 0.0f;
    }

    private static float currentStrength(long nowNanos) {
        if (startNanos == 0L || durationSec <= 0.0f || strength <= 0.0f) {
            return 0.0f;
        }
        float elapsed = (nowNanos - startNanos) / 1.0e9f;
        if (elapsed >= durationSec) {
            startNanos = 0L;
            durationSec = 0.0f;
            strength = 0.0f;
            return 0.0f;
        }
        float p = Mth.clamp(elapsed / durationSec, 0.0f, 1.0f);
        float decay = 1.0f - p;
        return strength * decay * decay;
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (startNanos == 0L) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        long now = System.nanoTime();
        float amp = currentStrength(now);
        if (amp <= 0.004f) {
            return;
        }
        double t = (now - startNanos) * 1.0e-9;
        float pitch = (float) (Math.sin(t * 56.0) * 0.70 + Math.sin(t * 89.0 + 0.6) * 0.30) * MAX_PITCH_DEG * amp;
        float yaw = (float) (Math.sin(t * 46.0 + 1.4) * 0.65 + Math.cos(t * 79.0) * 0.35) * MAX_YAW_DEG * amp;
        float roll = (float) (Math.sin(t * 39.0 + 2.2) * 0.75 + Math.cos(t * 67.0) * 0.25) * MAX_ROLL_DEG * amp;

        event.setPitch(event.getPitch() + pitch);
        event.setYaw(event.getYaw() + yaw);
        event.setRoll(event.getRoll() + roll);
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        clear();
    }
}
