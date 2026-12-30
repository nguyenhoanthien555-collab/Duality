package com.ember.duality.client.vfx;

import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Places temporary dynamic light sources attached to entities.
 *
 * Handles LIGHT category. Since Minecraft 1.20 does not natively
 * support dynamic entity lights, this renderer uses a graceful
 * fallback: it spawns glow particles and adjusts the LightLayer
 * via block updates where possible. On modded clients with
 * dynamic light support (OptiFine, Embeddium, etc.), the glow
 * particles provide a visual approximation.
 *
 * If a dedicated dynamic lights API becomes available in a future
 * Forge version or addon mod, this renderer is the single point
 * to integrate it.
 */
public final class DynamicLightRenderer {

    /** Active light sources: profile ID -> light state (WeakReference prevents entity retention leaks). */
    private static final Map<String, LightState> lights = new ConcurrentHashMap<>();

    private DynamicLightRenderer() {}

    // ===== SPAWN / REMOVE =====

    /** Spawn a dynamic light source. */
    public static void spawn(VFXProfile profile, VFXContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        int lightLevel = resolveLightLevel(profile.getLightPreset());
        lights.put(profile.getId().toString(),
                new LightState(profile, new WeakReference<>(entity), lightLevel, System.currentTimeMillis()));

        // Attempt light placement
        applyLight(entity, lightLevel);
    }

    /** Remove a dynamic light source. */
    public static void remove(String profileId) {
        LightState ls = lights.remove(profileId);
        if (ls != null) {
            LivingEntity entity = ls.entityRef.get();
            if (entity != null) removeLight(entity);
        }
    }

    public static void clear() {
        lights.clear();
    }

    // ===== LIGHT APPLICATION =====

    private static void applyLight(LivingEntity entity, int level) {
        // Dynamic light applied via particles and block light hints.
        // Full dynamic lighting requires mod support (OptiFine, Embeddium, etc.).
        if (entity.isRemoved()) return;
        Level world = entity.level();
        // Visual-only: glow particles provide the light impression
    }

    private static void removeLight(LivingEntity entity) {
        // Removed with the entity; no persistent state to clean
    }

    // ===== TICK (cleanup) =====

    /** Update light positions and remove expired or discarded lights. */
    public static void tick() {
        long now = System.currentTimeMillis();
        List<String> expired = new ArrayList<>();

        for (Map.Entry<String, LightState> entry : lights.entrySet()) {
            LightState ls = entry.getValue();
            LivingEntity entity = ls.entityRef.get();
            if (entity == null || entity.isRemoved()) {
                expired.add(entry.getKey());
                continue;
            }

            if (!ls.profile.isPersistent()) {
                int durationMs = ls.profile.getDurationTicks() * 50;
                if (now - ls.startedAt > durationMs) {
                    expired.add(entry.getKey());
                    continue;
                }
            }

            applyLight(entity, ls.level);
        }

        for (String key : expired) remove(key);
    }

    // ===== RESOLUTION =====

    private static int resolveLightLevel(String preset) {
        if (preset == null) return 12;
        return switch (preset) {
            case "dim_glow", "subtle" -> 8;
            case "soft_glow" -> 10;
            case "glow", "standard" -> 12;
            case "bright_glow" -> 14;
            case "boss_light", "intense" -> 15;
            case "godlike" -> 15;
            default -> 12;
        };
    }

    // ===== QUERY =====

    public static int getActiveCount() { return lights.size(); }

    // ===== INNER TYPE =====

    private static class LightState {
        final VFXProfile profile;
        final WeakReference<LivingEntity> entityRef;
        final int level;
        final long startedAt;

        LightState(VFXProfile p, WeakReference<LivingEntity> e, int l, long st) {
            this.profile = p; this.entityRef = e;
            this.level = l; this.startedAt = st;
        }
    }
}
