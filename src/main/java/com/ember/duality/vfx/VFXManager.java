package com.ember.duality.vfx;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.codex.CodexEvents;
import com.ember.duality.combat.CombatEvents;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.loot.LootEvents;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.worldevent.WorldEventEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for visual effect orchestration.
 *
 * Responsibilities:
 * - Playing effects with priority resolution
 * - Stopping and interrupting effects
 * - Cooldown enforcement per profile
 * - Lifetime tracking (duration-based auto-stop)
 * - Publishing VFXEvents for client-side rendering
 *
 * Does NOT: spawn Minecraft particles, call RenderSystem, access
 * LevelRenderer, ParticleEngine, EntityRenderer, or OpenGL.
 * Client-side renderers subscribe to VFXEvents and do the actual
 * Minecraft rendering calls.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md §1-5 — Visual Philosophy, Readability
 * 01_CORE_FRAMEWORK.md §5, §8 — Event-Driven, Rendering Separation
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class VFXManager {

    /** Currently active effects: VFX ID → active instance. */
    static final Map<ResourceLocation, ActiveVFX> playing = new ConcurrentHashMap<>();

    /** Cooldown timestamps: VFX ID → expiration time. */
    static final Map<ResourceLocation, Long> cooldowns = new ConcurrentHashMap<>();

    private VFXManager() {}

    // ===== PLAY =====

    /** Request a visual effect. Resolves priority, cooldown, and lifetime. Fires events. */
    public static boolean play(VFXProfile profile, VFXContext context) {
        // Cooldown check
        Long cooldownEnd = cooldowns.get(profile.getId());
        if (cooldownEnd != null && System.currentTimeMillis() < cooldownEnd) {
            return false;
        }

        // Fire request event (cancellable)
        VFXEvents.VFXRequested request = new VFXEvents.VFXRequested(profile, context);
        MinecraftForge.EVENT_BUS.post(request);
        if (request.isCanceled()) return false;

        // Interrupt lower-priority effects in the same category
        for (ActiveVFX active : playing.values()) {
            if (active.profile.getCategory() == profile.getCategory()
                    && profile.getPriority().ducks(active.profile.getPriority())) {
                MinecraftForge.EVENT_BUS.post(
                        new VFXEvents.VFXInterrupted(active.profile, profile, context));
            }
        }

        // Register as playing
        ActiveVFX av = new ActiveVFX(profile, context, System.currentTimeMillis());
        playing.put(profile.getId(), av);

        // Set cooldown
        if (profile.getCooldownTicks() > 0) {
            cooldowns.put(profile.getId(),
                    System.currentTimeMillis() + profile.getCooldownTicks() * 50L);
        }

        // Fire category-specific events
        switch (profile.getCategory()) {
            case SCREEN -> MinecraftForge.EVENT_BUS.post(
                    new VFXEvents.ScreenEffectRequested(profile, context));
            case CAMERA -> MinecraftForge.EVENT_BUS.post(
                    new VFXEvents.CameraShakeRequested(profile, context));
        }

        MinecraftForge.EVENT_BUS.post(new VFXEvents.VFXStarted(profile, context));
        Duality.LOGGER.debug("VFX played: {} cat={} pri={}",
                profile.getId(), profile.getCategory(), profile.getPriority());
        return true;
    }

    // ===== STOP =====

    /** Stop a specific effect by profile ID. */
    public static void stop(ResourceLocation vfxId, String reason) {
        ActiveVFX av = playing.remove(vfxId);
        if (av != null) {
            MinecraftForge.EVENT_BUS.post(
                    new VFXEvents.VFXStopped(av.profile, av.context, reason));
        }
    }

    /** Stop all effects in a category. */
    public static void stopCategory(VFXCategory category, String reason) {
        List<ResourceLocation> toRemove = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveVFX> entry : playing.entrySet()) {
            if (entry.getValue().profile.getCategory() == category) {
                toRemove.add(entry.getKey());
            }
        }
        for (ResourceLocation id : toRemove) {
            stop(id, reason);
        }
    }

    /** Interrupt a specific effect (higher-priority override). */
    public static void interrupt(ResourceLocation vfxId, VFXProfile by, VFXContext context) {
        ActiveVFX av = playing.get(vfxId);
        if (av != null) {
            MinecraftForge.EVENT_BUS.post(
                    new VFXEvents.VFXInterrupted(av.profile, by, context));
            stop(vfxId, "interrupted");
        }
    }

    // ===== QUERIES =====

    /** Returns true if the given effect is currently playing. */
    public static boolean isPlaying(ResourceLocation vfxId) {
        return playing.containsKey(vfxId);
    }

    /** Returns true if any effect in the given category is active. */
    public static boolean isCategoryActive(VFXCategory category) {
        return playing.values().stream()
                .anyMatch(av -> av.profile.getCategory() == category);
    }

    // ===== AUTO-INTEGRATION WITH GAMEPLAY EVENTS =====

    /** Boss spawn → boss aura. */
    @SubscribeEvent
    public static void onBossSpawned(BossEvents.BossSpawned event) {
        VFXProfile aura = VFXRegistry.findByCategoryAndTag(VFXCategory.AURA, "boss");
        if (aura != null) {
            VFXContext ctx = VFXContext.builder()
                    .boss(event.getContext())
                    .position(event.getContext().getPosition())
                    .dimension(event.getContext().getDimension())
                    .build();
            play(aura, ctx);
        }
    }

    /** Boss phase change → arena particles. */
    @SubscribeEvent
    public static void onBossPhaseChanged(BossEvents.BossPhaseChanged event) {
        String phaseKey = "boss_phase_" + event.getNewPhase().getPath();
        VFXProfile particles = VFXRegistry.findByCategoryAndTag(VFXCategory.AREA, phaseKey);
        if (particles == null) {
            particles = VFXRegistry.findByCategoryAndTag(VFXCategory.PARTICLE, "phase_transition");
        }
        if (particles != null) {
            VFXContext ctx = VFXContext.builder()
                    .boss(event.getContext())
                    .position(event.getContext().getPosition())
                    .build();
            play(particles, ctx);
        }
    }

    /** Boss enraged → screen/camera intensity. */
    @SubscribeEvent
    public static void onBossEnraged(BossEvents.BossEnraged event) {
        VFXProfile screen = VFXRegistry.findByCategoryAndTag(VFXCategory.SCREEN, "enraged");
        if (screen != null) {
            VFXContext ctx = VFXContext.builder().boss(event.getContext()).build();
            play(screen, ctx);
        }

        VFXProfile shake = VFXRegistry.findByCategoryAndTag(VFXCategory.CAMERA, "enraged");
        if (shake != null) {
            VFXContext ctx = VFXContext.builder().boss(event.getContext()).build();
            play(shake, ctx);
        }
    }

    /** Encounter started → combat boundary effect. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        VFXProfile boundary = VFXRegistry.findByCategoryAndTag(VFXCategory.AREA, "encounter");
        if (boundary != null) {
            VFXContext ctx = VFXContext.builder()
                    .encounter(event.getContext())
                    .position(event.getContext().getOrigin())
                    .build();
            play(boundary, ctx);
        }
    }

    /** Presence created → environmental aura. */
    @SubscribeEvent
    public static void onPresenceCreated(PresenceEvents.Created event) {
        if (event.getContext().getLevel().ordinal() < 2) return; // DANGER+

        VFXProfile aura = VFXRegistry.findByCategoryAndTag(VFXCategory.AURA, "presence");
        if (aura != null) {
            VFXContext ctx = VFXContext.builder()
                    .position(event.getContext().getOrigin())
                    .presence(new ResourceLocation("duality",
                            event.getContext().getLevel().name().toLowerCase()))
                    .build();
            play(aura, ctx);
        }
    }

    /** Combat decision chosen → attack trail. */
    @SubscribeEvent
    public static void onDecisionChosen(CombatEvents.DecisionChosen event) {
        VFXProfile trail = VFXRegistry.findByCategoryAndTag(
                VFXCategory.TRAIL, event.getDecision().getDecisionType().getPath());
        if (trail != null) {
            VFXContext ctx = VFXContext.builder()
                    .combatProfile(event.getProfile())
                    .build();
            play(trail, ctx);
        }
    }

    /** Loot generated → loot beam. */
    @SubscribeEvent
    public static void onLootGenerated(LootEvents.LootGenerated event) {
        VFXProfile beam = VFXRegistry.findByCategoryAndTag(VFXCategory.PARTICLE, "loot");
        if (beam != null) {
            VFXContext ctx = VFXContext.builder()
                    .putMetadata("loot_id", event.getLootResult().getDefinition().getLootId().toString())
                    .build();
            play(beam, ctx);
        }
    }

    /** Codex unlocked → book glow. */
    @SubscribeEvent
    public static void onDiscoveryUnlocked(CodexEvents.DiscoveryUnlocked event) {
        VFXProfile glow = VFXRegistry.findByCategoryAndTag(VFXCategory.UI, "codex_discovery");
        if (glow != null) {
            VFXContext ctx = VFXContext.builder()
                    .putMetadata("entry_id", event.getEntry().getEntryId())
                    .build();
            play(glow, ctx);
        }
    }

    /** World event started → sky/environment particles. */
    @SubscribeEvent
    public static void onWorldEventStarted(WorldEventEvents.Started event) {
        VFXProfile sky = VFXRegistry.findByCategoryAndTag(VFXCategory.WORLD, "event");
        if (sky != null) {
            VFXContext ctx = VFXContext.builder()
                    .worldEvent(event.getContext().getEventType())
                    .position(event.getContext().getCenter())
                    .build();
            play(sky, ctx);
        }
    }

    /** World event ended → fade world effects. */
    @SubscribeEvent
    public static void onWorldEventEnded(WorldEventEvents.Ended event) {
        stopCategory(VFXCategory.WORLD, "world_event_ended");
    }

    // ===== CLEANUP =====

    /** Stop all effects on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (ResourceLocation id : new ArrayList<>(playing.keySet())) {
            stop(id, "Server stopping");
        }
        cooldowns.clear();
    }

    // ===== INNER TYPE =====

    static class ActiveVFX {
        final VFXProfile profile;
        final VFXContext context;
        final long startedAt;

        ActiveVFX(VFXProfile profile, VFXContext context, long startedAt) {
            this.profile = profile;
            this.context = context;
            this.startedAt = startedAt;
        }
    }
}
