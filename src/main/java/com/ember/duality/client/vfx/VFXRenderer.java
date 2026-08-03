package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.client.ClientRenderAPI;
import com.ember.duality.vfx.VFXCategory;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Central orchestrator for all Duality visual effect rendering.
 *
 * Receives dispatch requests from ClientRenderAPI.dispatchVFX()
 * and routes them to the appropriate sub-renderer by VFXCategory.
 *
 * This is the ONLY entry point for visual rendering. Individual
 * renderers (ParticleRenderer, AuraRenderer, etc.) are stateless
 * workers called from this orchestrator.
 *
 * === ROUTING ===
 * PARTICLE, TRAIL           → ParticleRenderer
 * AURA, ENTITY              → AuraRenderer
 * AREA                      → AreaRenderer
 * CAMERA                    → CameraShakeRenderer
 * SCREEN, UI                → ScreenEffectRenderer
 * LIGHT                     → DynamicLightRenderer
 * WORLD                     → WorldEffectRenderer
 *
 * Does NOT: contain gameplay logic, modify framework state,
 * or make decisions about what effects to play.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md §1-5 — Visual Philosophy, Readability
 * 01_CORE_FRAMEWORK.md §8 — Rendering Separation
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class VFXRenderer {

    /** All active VFX instances: profile ID → active effect. */
    private static final Map<ResourceLocation, ActiveVFX> active = new LinkedHashMap<>();

    /** Cooldown timestamps: profile ID → expiration time. */
    private static final Map<ResourceLocation, Long> cooldowns = new HashMap<>();

    private static boolean initialized;

    private VFXRenderer() {}

    // ===== PUBLIC API =====

    /**
     * Play a visual effect through the appropriate sub-renderer.
     * Called by ClientRenderAPI.dispatchVFX().
     */
    public static void play(VFXProfile profile, VFXContext context) {
        ensureInit();

        // Cooldown check
        Long cooldownEnd = cooldowns.get(profile.getId());
        if (cooldownEnd != null && System.currentTimeMillis() < cooldownEnd) return;

        // Register as active
        ActiveVFX av = new ActiveVFX(profile, context, System.currentTimeMillis());
        active.put(profile.getId(), av);

        // Set cooldown
        if (profile.getCooldownTicks() > 0) {
            cooldowns.put(profile.getId(),
                    System.currentTimeMillis() + profile.getCooldownTicks() * 50L);
        }

        // Route to sub-renderer
        switch (profile.getCategory()) {
            case PARTICLE, TRAIL -> ParticleRenderer.emit(profile, context);
            case AURA, ENTITY -> AuraRenderer.attach(profile, context);
            case AREA -> AreaRenderer.draw(profile, context);
            case CAMERA -> CameraShakeRenderer.shake(profile, context);
            case SCREEN, UI -> ScreenEffectRenderer.apply(profile, context);
            case LIGHT -> DynamicLightRenderer.spawn(profile, context);
            case WORLD -> WorldEffectRenderer.apply(profile, context);
        }

        Duality.LOGGER.debug("VFXRenderer: played {} cat={}", profile.getId(), profile.getCategory());
    }

    /**
     * Stop a specific effect by profile ID.
     */
    public static void stop(ResourceLocation vfxId) {
        ActiveVFX av = active.remove(vfxId);
        if (av == null) return;

        VFXCategory cat = av.profile.getCategory();
        switch (cat) {
            case AURA, ENTITY -> AuraRenderer.detach(av.profile, av.context);
            case AREA -> AreaRenderer.clear(av.profile, av.context);
        }
    }

    /**
     * Stop all effects in a category.
     */
    public static void stopCategory(VFXCategory category) {
        List<ResourceLocation> toRemove = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveVFX> entry : active.entrySet()) {
            if (entry.getValue().profile.getCategory() == category) {
                toRemove.add(entry.getKey());
            }
        }
        for (ResourceLocation id : toRemove) stop(id);
    }

    /** Stop all effects. */
    public static void shutdown() {
        for (ResourceLocation id : new ArrayList<>(active.keySet())) stop(id);
        cooldowns.clear();
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        // Update aura positions
        AuraRenderer.tick();

        // Remove expired effects
        long now = System.currentTimeMillis();
        List<ResourceLocation> expired = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveVFX> entry : active.entrySet()) {
            ActiveVFX av = entry.getValue();
            if (av.profile.isLoop() || av.profile.isPersistent()) continue;
            int durationMs = av.profile.getDurationTicks() * 50;
            if (now - av.startedAt > durationMs) {
                expired.add(entry.getKey());
            }
        }
        for (ResourceLocation id : expired) stop(id);
    }

    private static void ensureInit() {
        if (initialized) return;
        initialized = true;
        Duality.LOGGER.debug("VFXRenderer initialized");
    }

    // ===== QUERIES =====

    public static boolean isPlaying(ResourceLocation vfxId) { return active.containsKey(vfxId); }
    public static int getActiveCount() { return active.size(); }

    // ===== INNER TYPE =====

    static class ActiveVFX {
        final VFXProfile profile;
        final VFXContext context;
        final long startedAt;
        ActiveVFX(VFXProfile p, VFXContext c, long t) { profile = p; context = c; startedAt = t; }
    }
}
