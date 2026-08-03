package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies camera shake effects — intensity, frequency, and duration
 * controlled by VFXProfile presets.
 *
 * Handles CAMERA category. Uses ViewportEvent.ComputeCameraAngles
 * to offset the camera position each frame. Multiple shakes compose
 * additively. Smooth interpolation for start and decay.
 *
 * Preset strings like "light_shake", "heavy_shake", "explosion"
 * map to (intensity, frequency) pairs.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class CameraShakeRenderer {

    /** Active shakes: profile ID → shake state. */
    private static final Map<String, ShakeState> shakes = new LinkedHashMap<>();

    private static final RandomSource RNG = RandomSource.create();

    private CameraShakeRenderer() {}

    // ===== SHAKE =====

    /** Start a camera shake effect. */
    public static void shake(VFXProfile profile, VFXContext context) {
        ShakeParams params = resolveParams(profile.getCameraPreset());
        shakes.put(profile.getId().toString(),
                new ShakeState(profile, context, params, System.currentTimeMillis()));
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shakes.isEmpty()) return;

        Camera camera = event.getCamera();
        if (camera == null || !camera.isInitialized()) return;

        double totalYaw = 0;
        double totalPitch = 0;
        double totalRoll = 0;
        long now = System.currentTimeMillis();
        boolean anyActive = false;

        for (ShakeState ss : shakes.values()) {
            int durationMs = ss.profile.getDurationTicks() * 50;
            long elapsed = now - ss.startedAt;
            if (elapsed > durationMs) continue;

            anyActive = true;
            float progress = (float) elapsed / durationMs;
            float decay = 1f - easeIn(progress);

            totalYaw += (RNG.nextFloat() - 0.5f) * ss.params.intensity * decay;
            totalPitch += (RNG.nextFloat() - 0.5f) * ss.params.intensity * decay * 0.5;
            totalRoll += (RNG.nextFloat() - 0.5f) * ss.params.intensity * decay * 0.3;
        }

        if (anyActive) {
            event.setYaw((float)(event.getYaw() + totalYaw));
            event.setPitch((float)(event.getPitch() + totalPitch));
            event.setRoll((float)(event.getRoll() + totalRoll));
        }
    }

    // ===== TICK (cleanup) =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;

        long now = System.currentTimeMillis();
        shakes.values().removeIf(ss -> {
            int durationMs = ss.profile.getDurationTicks() * 50;
            return now - ss.startedAt > durationMs;
        });
    }

    // ===== RESOLUTION =====

    private static ShakeParams resolveParams(String preset) {
        if (preset == null) return new ShakeParams(0.5f, 1.0f);
        return switch (preset) {
            case "light_shake", "subtle" -> new ShakeParams(0.3f, 0.5f);
            case "medium_shake" -> new ShakeParams(0.7f, 1.0f);
            case "heavy_shake", "explosion" -> new ShakeParams(1.5f, 2.0f);
            case "boss_slam" -> new ShakeParams(2.0f, 1.5f);
            case "balance_break" -> new ShakeParams(0.8f, 3.0f);
            case "enraged" -> new ShakeParams(1.2f, 1.0f);
            default -> new ShakeParams(0.5f, 1.0f);
        };
    }

    private static float easeIn(float t) { return t * t; }

    // ===== INNER TYPES =====

    private record ShakeParams(float intensity, float frequency) {}

    private static class ShakeState {
        final VFXProfile profile;
        final VFXContext context;
        final ShakeParams params;
        final long startedAt;
        ShakeState(VFXProfile p, VFXContext c, ShakeParams params, long st) {
            this.profile = p; this.context = c; this.params = params; this.startedAt = st;
        }
    }
}
