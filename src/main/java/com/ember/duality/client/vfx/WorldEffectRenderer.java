package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies world-level environmental effects — fog density, fog color,
 * sky tint, and weather overlay adjustments.
 *
 * Handles WORLD category. Uses Forge viewport events to modify fog
 * and rendering parameters. Effects are temporary and decay over
 * their configured duration.
 *
 * Preset strings like "storm_coming", "divine_light", "deep_dark"
 * map to fog color/density tuples.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WorldEffectRenderer {

    /** Active world effects: profile ID → effect state. */
    private static final Map<String, WorldState> effects = new LinkedHashMap<>();

    private WorldEffectRenderer() {}

    // ===== APPLY =====

    /** Apply a world effect. */
    public static void apply(VFXProfile profile, VFXContext context) {
        WorldParams params = resolveParams(profile.getShaderPreset());
        effects.put(profile.getId().toString(),
                new WorldState(profile, context, params, System.currentTimeMillis()));
    }

    // ===== FOG RENDERING =====

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (effects.isEmpty()) return;

        long now = System.currentTimeMillis();

        for (WorldState ws : effects.values()) {
            int durationMs = ws.profile.getDurationTicks() * 50;
            long elapsed = now - ws.startedAt;
            if (elapsed > durationMs) continue;

            float progress = (float) elapsed / durationMs;
            float intensity = fadeCurve(progress) * ws.params.fogDensity;

            // Blend fog density
            float currentStart = event.getNearPlaneDistance();
            float currentEnd = event.getFarPlaneDistance();
            float newEnd = currentEnd * (1f - intensity * 0.7f);
            if (newEnd > event.getFarPlaneDistance() * 0.1f) {
                // Push fog closer based on intensity
                event.setFarPlaneDistance(newEnd);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderFogColor(ViewportEvent.ComputeFogColor event) {
        if (effects.isEmpty()) return;

        long now = System.currentTimeMillis();

        float totalR = event.getRed();
        float totalG = event.getGreen();
        float totalB = event.getBlue();
        float totalWeight = 1f;

        for (WorldState ws : effects.values()) {
            int durationMs = ws.profile.getDurationTicks() * 50;
            long elapsed = now - ws.startedAt;
            if (elapsed > durationMs) continue;

            float progress = (float) elapsed / durationMs;
            float intensity = fadeCurve(progress) * ws.params.fogDensity;
            float weight = intensity * 0.5f;

            totalR = (totalR * totalWeight + ws.params.fogR * weight) / (totalWeight + weight);
            totalG = (totalG * totalWeight + ws.params.fogG * weight) / (totalWeight + weight);
            totalB = (totalB * totalWeight + ws.params.fogB * weight) / (totalWeight + weight);
            totalWeight += weight;
        }

        event.setRed(Math.min(1f, totalR));
        event.setGreen(Math.min(1f, totalG));
        event.setBlue(Math.min(1f, totalB));
    }

    // ===== TICK (cleanup) =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        long now = System.currentTimeMillis();
        effects.values().removeIf(ws -> {
            int durationMs = ws.profile.getDurationTicks() * 50;
            return now - ws.startedAt > durationMs;
        });
    }

    // ===== RESOLUTION =====

    private static WorldParams resolveParams(String preset) {
        if (preset == null) return new WorldParams(0.5f, 0.5f, 0.5f, 0.3f);
        return switch (preset) {
            case "storm_coming" -> new WorldParams(0.2f, 0.2f, 0.3f, 0.6f);
            case "divine_light", "holy_world" -> new WorldParams(1f, 0.95f, 0.7f, 0.4f);
            case "deep_dark", "dark_world" -> new WorldParams(0.05f, 0.02f, 0.1f, 0.8f);
            case "blood_moon" -> new WorldParams(0.6f, 0.05f, 0.05f, 0.5f);
            case "corruption_spread" -> new WorldParams(0.3f, 0.05f, 0.3f, 0.5f);
            case "echo_storm" -> new WorldParams(0.1f, 0.2f, 0.4f, 0.5f);
            case "reality_collapse" -> new WorldParams(0.5f, 0.5f, 0.5f, 0.9f);
            default -> new WorldParams(0.5f, 0.5f, 0.5f, 0.3f);
        };
    }

    // ===== EASING =====

    private static float fadeCurve(float t) {
        if (t < 0.1f) return t / 0.1f;
        if (t > 0.8f) return 1f - (t - 0.8f) / 0.2f;
        return 1f;
    }

    // ===== INNER TYPES =====

    private record WorldParams(float fogR, float fogG, float fogB, float fogDensity) {}

    private static class WorldState {
        final VFXProfile profile;
        final VFXContext context;
        final WorldParams params;
        final long startedAt;
        WorldState(VFXProfile p, VFXContext c, WorldParams params, long st) {
            this.profile = p; this.context = c; this.params = params; this.startedAt = st;
        }
    }
}
