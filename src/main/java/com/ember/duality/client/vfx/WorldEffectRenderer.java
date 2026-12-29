package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.client.ClientWorldEventState;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies restrained world-level environmental fog and tint effects, pruning expired entries cleanly.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WorldEffectRenderer {

    private static final Map<String, WorldState> effects = new LinkedHashMap<>();

    private WorldEffectRenderer() {}

    public static void apply(VFXProfile profile, VFXContext context) {
        WorldParams params = resolveParams(profile.getShaderPreset());
        effects.put(profile.getId().toString(),
                new WorldState(profile, context, params, System.currentTimeMillis()));
    }

    /** Clears all active world effects. */
    public static void clearAll() {
        effects.clear();
    }

    private static void pruneExpired() {
        if (effects.isEmpty()) return;
        long now = System.currentTimeMillis();
        effects.values().removeIf(ws ->
                !ws.profile.isPersistent() && (now - ws.startedAt) > Math.max(50L, ws.profile.getDurationTicks() * 50L));
    }

    private static WorldParams activeEventParams() {
        String eventId = ClientWorldEventState.getActiveEvent();
        if (eventId == null) return null;
        return switch (eventId) {
            case "blood_moon" -> new WorldParams(0.5f, 0.05f, 0.05f, 0.30f);
            case "eclipse" -> new WorldParams(0.06f, 0.05f, 0.10f, 0.50f);
            case "holy_rain" -> new WorldParams(1f, 0.95f, 0.72f, 0.28f);
            case "corruption_storm" -> new WorldParams(0.32f, 0.06f, 0.34f, 0.42f);
            default -> null;
        };
    }

    /** Subtle edge tint colour for the active world event, or 0 when none applies. */
    public static int activeEventTint() {
        String eventId = ClientWorldEventState.getActiveEvent();
        if (eventId == null) return 0;
        return switch (eventId) {
            case "blood_moon" -> 0x12CC0000;
            case "eclipse" -> 0x1E000010;
            case "holy_rain" -> 0x12FFE070;
            case "corruption_storm" -> 0x16AA00FF;
            default -> 0;
        };
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        pruneExpired();
        WorldParams eventParams = activeEventParams();
        if (effects.isEmpty() && eventParams == null) return;

        if (eventParams != null) {
            float newEnd = event.getFarPlaneDistance() * (1f - eventParams.fogDensity * 0.45f);
            if (newEnd > event.getFarPlaneDistance() * 0.35f) {
                event.setFarPlaneDistance(newEnd);
            }
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        pruneExpired();
        WorldParams eventParams = activeEventParams();
        if (effects.isEmpty() && eventParams == null) return;

        if (eventParams != null) {
            float blend = 0.38f;
            event.setRed(event.getRed() * (1f - blend) + eventParams.r * blend);
            event.setGreen(event.getGreen() * (1f - blend) + eventParams.g * blend);
            event.setBlue(event.getBlue() * (1f - blend) + eventParams.b * blend);
        }
    }

    private static WorldParams resolveParams(String preset) {
        if (preset == null) return new WorldParams(0.5f, 0.5f, 0.5f, 0.18f);
        return switch (preset) {
            case "storm_coming" -> new WorldParams(0.2f, 0.2f, 0.3f, 0.45f);
            case "divine_light" -> new WorldParams(1.0f, 0.9f, 0.6f, 0.24f);
            case "deep_dark" -> new WorldParams(0.05f, 0.05f, 0.08f, 0.58f);
            case "blood_haze" -> new WorldParams(0.6f, 0.05f, 0.05f, 0.30f);
            default -> new WorldParams(0.5f, 0.5f, 0.5f, 0.18f);
        };
    }

    private record WorldParams(float r, float g, float b, float fogDensity) {}

    private static final class WorldState {
        final VFXProfile profile;
        final VFXContext context;
        final WorldParams params;
        final long startedAt;

        WorldState(VFXProfile p, VFXContext c, WorldParams params, long startedAt) {
            this.profile = p;
            this.context = c;
            this.params = params;
            this.startedAt = startedAt;
        }
    }
}
