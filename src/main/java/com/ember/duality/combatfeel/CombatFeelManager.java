package com.ember.duality.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.combat.CombatEvents;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.loot.LootEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for combat feel orchestration.
 *
 * Responsibilities:
 * - Playing combat feel effects with priority resolution
 * - Interrupting lower-priority effects
 * - Cooldown enforcement per profile
 * - Auto-subscribing to Combat, Boss, Encounter, and Loot events
 * - Publishing CombatFeelEvents for client-side rendering
 *
 * Does NOT: render anything, shake cameras, spawn particles,
 * freeze frames, or modify gameplay state. Client renderers
 * consume CombatFeelEvents and produce actual sensory output.
 *
 * === DESIGN PHILOSOPHY ===
 * Gameplay writes: CombatEvents.DecisionChosen
 * Framework orchestrates: CombatFeelManager.onDecisionChosen()
 * Renderers produce: camera shake, hit-stop, sparks, trails
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CombatFeelManager {

    static final Map<ResourceLocation, ActiveFeel> active = new ConcurrentHashMap<>();
    static final Map<ResourceLocation, Long> cooldowns = new ConcurrentHashMap<>();

    private CombatFeelManager() {}

    // ===== PLAY =====

    /** Request a combat feel effect. Resolves priority, cooldown, and interruption. */
    public static boolean play(CombatFeelProfile profile, CombatFeelContext context) {
        Long cooldownEnd = cooldowns.get(profile.getId());
        if (cooldownEnd != null && System.currentTimeMillis() < cooldownEnd) return false;

        CombatFeelEvents.CombatFeelRequested request =
                new CombatFeelEvents.CombatFeelRequested(profile, context);
        MinecraftForge.EVENT_BUS.post(request);
        if (request.isCanceled()) return false;

        // Interrupt lower-priority effects in same category
        for (ActiveFeel af : active.values()) {
            if (af.profile.getCategory() == profile.getCategory()
                    && profile.getPriority().overrides(af.profile.getPriority())
                    && af.profile.isInterruptible()) {
                MinecraftForge.EVENT_BUS.post(
                        new CombatFeelEvents.CombatFeelInterrupted(af.profile, profile, context));
            }
        }

        // EXECUTION priority suppresses all other effects
        if (profile.getPriority() == CombatFeelPriority.EXECUTION) {
            for (ResourceLocation id : new ArrayList<>(active.keySet())) {
                ActiveFeel af = active.get(id);
                if (af.profile.isInterruptible()) {
                    stop(id, "execution_override");
                }
            }
        }

        ActiveFeel af = new ActiveFeel(profile, context, System.currentTimeMillis());
        active.put(profile.getId(), af);

        if (profile.getCooldownTicks() > 0) {
            cooldowns.put(profile.getId(),
                    System.currentTimeMillis() + profile.getCooldownTicks() * 50L);
        }

        MinecraftForge.EVENT_BUS.post(new CombatFeelEvents.CombatFeelStarted(profile, context));
        Duality.LOGGER.debug("CombatFeel played: {} cat={} pri={}",
                profile.getId(), profile.getCategory(), profile.getPriority());
        return true;
    }

    // ===== STOP =====

    /** Stop a specific effect by profile ID. */
    public static void stop(ResourceLocation feelId, String reason) {
        ActiveFeel af = active.remove(feelId);
        if (af != null) {
            MinecraftForge.EVENT_BUS.post(
                    new CombatFeelEvents.CombatFeelStopped(af.profile, af.context, reason));
        }
    }

    /** Stop all effects in a category. */
    public static void stopCategory(CombatFeelCategory category, String reason) {
        List<ResourceLocation> toRemove = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveFeel> entry : active.entrySet()) {
            if (entry.getValue().profile.getCategory() == category) {
                toRemove.add(entry.getKey());
            }
        }
        for (ResourceLocation id : toRemove) stop(id, reason);
    }

    // ===== QUERIES =====

    public static boolean isPlaying(ResourceLocation feelId) { return active.containsKey(feelId); }

    public static boolean isCategoryActive(CombatFeelCategory category) {
        return active.values().stream()
                .anyMatch(af -> af.profile.getCategory() == category);
    }

    // ===== AUTO-INTEGRATION WITH COMBAT EVENTS =====

    /** Combat decision chosen → hit-stop, spark, trail. */
    @SubscribeEvent
    public static void onDecisionChosen(CombatEvents.DecisionChosen event) {
        CombatFeelProfile hitStop = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.HIT_STOP, "default");
        if (hitStop != null) {
            CombatFeelContext ctx = CombatFeelContext.builder()
                    .combatProfile(event.getProfile()).build();
            play(hitStop, ctx);
        }

        CombatFeelProfile spark = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.HIT_SPARK, "default");
        if (spark != null) {
            CombatFeelContext ctx = CombatFeelContext.builder()
                    .combatProfile(event.getProfile()).build();
            play(spark, ctx);
        }

        CombatFeelProfile trail = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.WEAPON_TRAIL, "default");
        if (trail != null) {
            CombatFeelContext ctx = CombatFeelContext.builder()
                    .combatProfile(event.getProfile()).build();
            play(trail, ctx);
        }
    }

    /** Boss enraged → heavier combat feel. */
    @SubscribeEvent
    public static void onBossEnraged(BossEvents.BossEnraged event) {
        CombatFeelProfile impact = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.GROUND_IMPACT, "enraged");
        if (impact != null) {
            CombatFeelContext ctx = CombatFeelContext.builder()
                    .boss(event.getContext()).build();
            play(impact, ctx);
        }
    }

    /** Encounter started → reset combo tracking. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        // Reset any lingering combat feel from previous encounters
        stopCategory(CombatFeelCategory.WEAPON_TRAIL, "encounter_start");
    }

    /** Loot granted → kill impact feel. */
    @SubscribeEvent
    public static void onLootGranted(LootEvents.LootGranted event) {
        CombatFeelProfile killImpact = CombatFeelRegistry.findByCategoryAndTag(
                CombatFeelCategory.KILL_IMPACT, "default");
        if (killImpact != null) {
            CombatFeelContext ctx = CombatFeelContext.builder()
                    .putMetadata("loot_id", event.getLootResult().getDefinition().getLootId().toString())
                    .build();
            play(killImpact, ctx);
        }
    }

    // ===== CLEANUP =====

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (ResourceLocation id : new ArrayList<>(active.keySet())) {
            stop(id, "Server stopping");
        }
        cooldowns.clear();
    }

    // ===== INNER TYPE =====

    static class ActiveFeel {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final long startedAt;

        ActiveFeel(CombatFeelProfile p, CombatFeelContext c, long t) {
            this.profile = p; this.context = c; this.startedAt = t;
        }
    }
}
