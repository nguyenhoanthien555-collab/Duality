package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.client.ClientRenderAPI;
import com.ember.duality.combatfeel.CombatFeelCategory;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelEvents;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Central orchestrator for all combat feel rendering.
 *
 * Receives dispatch from ClientRenderAPI.dispatchCombatFeel()
 * and routes to the appropriate sub-renderer by CombatFeelCategory.
 *
 * This is the ONLY entry point for combat feel rendering.
 * Individual renderers are stateless workers called from here.
 *
 * Does NOT: contain gameplay logic, modify framework state,
 * or make decisions about what effects to play.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class CombatFeelRenderer {

    private static final Map<ResourceLocation, ActiveFeelRender> active = new LinkedHashMap<>();

    private CombatFeelRenderer() {}

    // ===== PUBLIC API =====

    /** Called by ClientRenderAPI.dispatchCombatFeel(). */
    public static void play(CombatFeelProfile profile, CombatFeelContext context) {
        ActiveFeelRender afr = new ActiveFeelRender(profile, context, System.currentTimeMillis());
        active.put(profile.getId(), afr);

        switch (profile.getCategory()) {
            case HIT_STOP -> HitStopRenderer.play(profile, context);
            case CAMERA_IMPULSE -> CameraImpulseRenderer.impulse(profile, context);
            case HIT_SPARK -> SparkRenderer.emit(profile, context);
            case WEAPON_TRAIL -> WeaponTrailRenderer.start(profile, context);
            case GROUND_IMPACT -> GroundImpactRenderer.burst(profile, context);
            case ENEMY_REACTION -> EnemyReactionRenderer.react(profile, context);
            case PERFECT_DODGE -> PerfectDodgeRenderer.trigger(profile, context);
            case PERFECT_PARRY -> PerfectParryRenderer.trigger(profile, context);
            case COMBO_FINISH -> ComboFinishRenderer.finish(profile, context);
            case KILL_IMPACT -> KillImpactRenderer.trigger(profile, context);
            case LANDING_IMPACT -> LandingImpactRenderer.land(profile, context);
            case EXECUTION -> ExecutionRenderer.begin(profile, context);
        }
    }

    public static void stop(ResourceLocation id) {
        ActiveFeelRender afr = active.remove(id);
        if (afr == null) return;
        switch (afr.profile.getCategory()) {
            case WEAPON_TRAIL -> WeaponTrailRenderer.stop(id);
            case ENEMY_REACTION -> EnemyReactionRenderer.clear(afr.profile, afr.context);
        }
    }

    public static void shutdown() {
        for (ResourceLocation id : new ArrayList<>(active.keySet())) stop(id);
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        long now = System.currentTimeMillis();
        List<ResourceLocation> expired = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveFeelRender> e : active.entrySet()) {
            ActiveFeelRender afr = e.getValue();
            if (afr.profile.isPersistent()) continue;
            if (now - afr.startedAt > afr.profile.getDurationTicks() * 50L) {
                expired.add(e.getKey());
            }
        }
        for (ResourceLocation id : expired) stop(id);
        WeaponTrailRenderer.tickPositions();
    }

    // ===== INNER TYPE =====

    static class ActiveFeelRender {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final long startedAt;
        ActiveFeelRender(CombatFeelProfile p, CombatFeelContext c, long t) { profile = p; context = c; startedAt = t; }
    }
}
