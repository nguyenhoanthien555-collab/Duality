package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelCategory;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Central orchestrator for all combat feel rendering.
 * <p>
 * Receives dispatch from ClientRenderAPI.dispatchCombatFeel()
 * and routes to the appropriate sub-renderer by CombatFeelCategory.
 * Optimized with tick-driven durations and zero per-tick array allocations.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class CombatFeelRenderer {

    private static final Map<ResourceLocation, ActiveFeelRender> active = new java.util.concurrent.ConcurrentHashMap<>();

    private CombatFeelRenderer() {}

    /** Called by ClientRenderAPI.dispatchCombatFeel(). */
    public static void play(CombatFeelProfile profile, CombatFeelContext context) {
        int duration = Math.max(1, profile.getDurationTicks());
        ActiveFeelRender afr = new ActiveFeelRender(profile, context, duration);
        active.put(profile.getId(), afr);

        switch (profile.getCategory()) {
            case HIT_STOP -> HitStopRenderer.play(profile, context);
            case CAMERA_IMPULSE -> {} // Camera shake completely disabled for CombatFeel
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
            case EXECUTION -> ExecutionRenderer.clear();
        }
    }

    public static void shutdown() {
        for (ResourceLocation id : new ArrayList<>(active.keySet())) stop(id);
        EnemyReactionRenderer.clearAll();
        WeaponTrailRenderer.clearAll();
        ExecutionRenderer.clear();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        shutdown();
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (active.isEmpty()) return;

        List<ResourceLocation> expired = null;
        for (Map.Entry<ResourceLocation, ActiveFeelRender> e : active.entrySet()) {
            ActiveFeelRender afr = e.getValue();
            if (afr.profile.isPersistent()) continue;
            if (afr.elapsedTicks >= afr.durationTicks) {
                if (expired == null) expired = new ArrayList<>();
                expired.add(e.getKey());
            } else {
                afr.elapsedTicks++;
            }
        }

        if (expired != null) {
            for (int i = 0; i < expired.size(); i++) {
                stop(expired.get(i));
            }
        }
    }

    // ===== INNER TYPE =====

    private static final class ActiveFeelRender {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final int durationTicks;
        int elapsedTicks;

        ActiveFeelRender(CombatFeelProfile profile, CombatFeelContext context, int durationTicks) {
            this.profile = profile;
            this.context = context;
            this.durationTicks = durationTicks;
            this.elapsedTicks = 0;
        }
    }
}
