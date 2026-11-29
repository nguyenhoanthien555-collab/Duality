package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.client.ClientWorldEventState;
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

    // ===== LIVING WORLD EVENT PRESENTATION =====

    private static WorldParams activeEventParams() {
        String eventId = ClientWorldEventState.getActiveEvent();
        if (eventId == null) return null;
        return switch (eventId) {
            case "blood_moon" -> new WorldParams(0.5f, 0.05f, 0.05f, 0.35f);
            case "eclipse" -> new WorldParams(0.05f, 0.05f, 0.08f, 0.7f);
            case "holy_rain" -> new WorldParams(1f, 0.95f, 0.7f, 0.4f);
            case "corruption_storm" -> new WorldParams(0.3f, 0.05f, 0.3f, 0.55f);
            default -> null;
        };
    }

    /** Screen tint colour for the active world event, or 0 when none applies. */
    public static int activeEventTint() {
        String eventId = ClientWorldEventState.getActiveEvent();
        if (eventId == null) return 0;
        return switch (eventId) {
            case "blood_moon" -> 0x12CC0000;       // subtle crimson edge vignette (~7% opacity)
            case "eclipse" -> 0x25000010;          // soft dark tint (~14% opacity)
            case "holy_rain" -> 0x15FFE070;        // soft gold (~8% opacity)
            case "corruption_storm" -> 0x18AA00FF; // soft abyssal violet (~9% opacity)
            default -> 0;
        };
    }

    // ===== FOG RENDERING =====

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        WorldParams eventParams = activeEventParams();
        if (effects.isEmpty() && eventParams == null) return;

        if (eventParams != null) {
            float newEnd = event.getFarPlaneDistance() * (1f - eventParams.fogDensity * 0.5f);
            if (newEnd > event.getFarPlaneDistance() * 0.2f) {
                event.setFarPlaneDistance(newEnd);
            }
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        WorldParams eventParams = activeEventParams();
        if (effects.isEmpty() && eventParams == null) return;

        if (eventParams != null) {
            float blend = 0.45f;
            event.setRed(event.getRed() * (1f - blend) + eventParams.r * blend);
            event.setGreen(event.getGreen() * (1f - blend) + eventParams.g * blend);
            event.setBlue(event.getBlue() * (1f - blend) + eventParams.b * blend);
        }
    }

    private static WorldParams resolveParams(String preset) {
        if (preset == null) return new WorldParams(0.5f, 0.5f, 0.5f, 0.2f);
        return switch (preset) {
            case "storm_coming" -> new WorldParams(0.2f, 0.2f, 0.3f, 0.6f);
            case "divine_light" -> new WorldParams(1.0f, 0.9f, 0.6f, 0.3f);
            case "deep_dark" -> new WorldParams(0.05f, 0.05f, 0.08f, 0.8f);
            case "blood_haze" -> new WorldParams(0.6f, 0.05f, 0.05f, 0.35f);
            default -> new WorldParams(0.5f, 0.5f, 0.5f, 0.2f);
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
