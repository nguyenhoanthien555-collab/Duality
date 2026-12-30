package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXCategory;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Central orchestrator for all Duality visual effect rendering.
 * <p>
 * Receives dispatch requests from ClientRenderAPI.dispatchVFX()
 * and routes them to the appropriate sub-renderer by VFXCategory.
 * Optimized with tick-driven durations and zero per-tick array allocations.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class VFXRenderer {

    private static final Map<ResourceLocation, ActiveVFX> active = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Integer> cooldownTicks = new java.util.concurrent.ConcurrentHashMap<>();

    private VFXRenderer() {}

    /** Play a visual effect through the appropriate sub-renderer. */
    public static void play(VFXProfile profile, VFXContext context) {
        // Cooldown check
        Integer cd = cooldownTicks.get(profile.getId());
        if (cd != null && cd > 0) return;

        int duration = Math.max(1, profile.getDurationTicks());
        ActiveVFX av = new ActiveVFX(profile, context, duration);
        active.put(profile.getId(), av);

        if (profile.getCooldownTicks() > 0) {
            cooldownTicks.put(profile.getId(), profile.getCooldownTicks());
        }

        // Route to sub-renderer
        switch (profile.getCategory()) {
            case PARTICLE -> ParticleRenderer.emit(profile, context);
            case TRAIL -> TrailRenderer.start(profile, context);
            case AURA, ENTITY -> AuraRenderer.attach(profile, context);
            case AREA -> AreaRenderer.draw(profile, context);
            case CAMERA -> {} // Camera shake disabled completely for CombatFeel
            case SCREEN, UI -> ScreenEffectRenderer.apply(profile, context);
            case LIGHT -> DynamicLightRenderer.spawn(profile, context);
            case WORLD -> WorldEffectRenderer.apply(profile, context);
        }

        Duality.LOGGER.debug("VFXRenderer: played {} cat={}", profile.getId(), profile.getCategory());
    }

    /** Stop a specific effect by profile ID. */
    public static void stop(ResourceLocation vfxId) {
        ActiveVFX av = active.remove(vfxId);
        if (av == null) return;

        VFXCategory cat = av.profile.getCategory();
        switch (cat) {
            case PARTICLE -> ParticleRenderer.stopLoop(vfxId.toString());
            case TRAIL -> TrailRenderer.stop(vfxId.toString());
            case AURA, ENTITY -> AuraRenderer.detach(av.profile, av.context);
            case CAMERA -> {}
        }
    }

    /** Stop all active effects in the specified VFX category. */
    public static void stopCategory(VFXCategory category) {
        if (active.isEmpty()) return;
        List<ResourceLocation> matching = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveVFX> entry : active.entrySet()) {
            if (entry.getValue().profile.getCategory() == category) {
                matching.add(entry.getKey());
            }
        }
        for (ResourceLocation id : matching) {
            stop(id);
        }
    }

    /** Shutdown & clear all active VFX on level logout. */
    public static void shutdown() {
        for (ResourceLocation id : new ArrayList<>(active.keySet())) stop(id);
        cooldownTicks.clear();
        ParticleRenderer.clearAll();
        AuraRenderer.clearAll();
        TrailRenderer.clearAll();
        ScreenEffectRenderer.clearAll();
        WorldEffectRenderer.clearAll();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        shutdown();
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        ParticleRenderer.tickLoops();

        // Cooldown tick
        if (!cooldownTicks.isEmpty()) {
            Iterator<Map.Entry<ResourceLocation, Integer>> it = cooldownTicks.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ResourceLocation, Integer> entry = it.next();
                int rem = entry.getValue() - 1;
                if (rem <= 0) {
                    it.remove();
                } else {
                    entry.setValue(rem);
                }
            }
        }

        if (active.isEmpty()) return;

        List<ResourceLocation> expired = null;
        for (Map.Entry<ResourceLocation, ActiveVFX> e : active.entrySet()) {
            ActiveVFX av = e.getValue();
            if (av.profile.isPersistent()) continue;
            if (av.elapsedTicks >= av.durationTicks) {
                if (expired == null) expired = new ArrayList<>();
                expired.add(e.getKey());
            } else {
                av.elapsedTicks++;
            }
        }

        if (expired != null) {
            for (int i = 0; i < expired.size(); i++) {
                stop(expired.get(i));
            }
        }
    }

    // ===== INNER TYPE =====

    private static final class ActiveVFX {
        final VFXProfile profile;
        final VFXContext context;
        final int durationTicks;
        int elapsedTicks;

        ActiveVFX(VFXProfile profile, VFXContext context, int durationTicks) {
            this.profile = profile;
            this.context = context;
            this.durationTicks = durationTicks;
            this.elapsedTicks = 0;
        }
    }
}
