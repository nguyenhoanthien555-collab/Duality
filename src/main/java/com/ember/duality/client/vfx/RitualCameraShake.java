package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.registry.DualityConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Restrained, distance-attenuated camera tremor exclusively for Ritual cataclysm detonations.
 * Completely separate from the disabled {@code CameraImpulseRenderer}; caps peak angles gently
 * so massive spells feel monumental without inducing motion sickness.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class RitualCameraShake {

    private static final double MAX_RANGE = 28.0;
    private static final float MAX_PITCH_DEG = 1.35F;
    private static final float MAX_YAW_DEG = 1.10F;
    private static final float MAX_ROLL_DEG = 0.95F;

    private static long startNanos;
    private static float durationSec;
    private static float strength;

    private RitualCameraShake() {}

    public static void trigger(double x, double y, double z, float intensity, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || durationTicks <= 0 || intensity <= 0.0F) {
            return;
        }
        float cfg = (DualityConfig.cameraShakeStrength != null && DualityConfig.COMMON_SPEC.isLoaded())
                ? (float) Math.max(0.0, Math.min(2.0, DualityConfig.cameraShakeStrength.get()))
                : 0.5F;
        if (cfg <= 0.001F) {
            return;
        }
        double dist = Math.sqrt(mc.player.distanceToSqr(x, y, z));
        if (dist > MAX_RANGE) {
            return;
        }
        float atten = (float) (1.0 - dist / MAX_RANGE);
        float next = Mth.clamp(intensity * atten * atten * (cfg * 2.0F), 0.0F, 1.5F);
        long now = System.nanoTime();
        float remaining = currentStrength(now);
        if (next >= remaining) {
            startNanos = now;
            durationSec = durationTicks / 20.0F;
            strength = next;
        }
    }

    public static void clear() {
        startNanos = 0L;
        durationSec = 0.0F;
        strength = 0.0F;
    }

    private static float currentStrength(long nowNanos) {
        if (startNanos == 0L || durationSec <= 0.0F || strength <= 0.0F) {
            return 0.0F;
        }
        float elapsed = (nowNanos - startNanos) / 1.0e9F;
        if (elapsed >= durationSec) {
            startNanos = 0L;
            strength = 0.0F;
            return 0.0F;
        }
        float p = elapsed / durationSec;
        return strength * (1.0F - p) * (1.0F - p);
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        long now = System.nanoTime();
        float amp = currentStrength(now);
        if (amp <= 0.004F) {
            return;
        }
        double t = (now - startNanos) * 1.0e-9;
        float pitch = (float) (Math.sin(t * 58.0) * 0.72 + Math.sin(t * 91.0) * 0.28) * MAX_PITCH_DEG * amp;
        float yaw = (float) (Math.sin(t * 47.0 + 1.3) * 0.65 + Math.cos(t * 83.0) * 0.35) * MAX_YAW_DEG * amp;
        float roll = (float) (Math.sin(t * 41.0 + 2.1)) * MAX_ROLL_DEG * amp;
        event.setPitch(event.getPitch() + pitch);
        event.setYaw(event.getYaw() + yaw);
        event.setRoll(event.getRoll() + roll);
    }
}
