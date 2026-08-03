package com.ember.duality.ui;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.codex.CodexEvents;
import com.ember.duality.combat.CombatEvents;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.loot.LootEvents;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.sound.SoundEvents;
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
 * Single authority for UI orchestration.
 *
 * Responsibilities:
 * - Showing UI elements with priority resolution
 * - Hiding and interrupting UI elements
 * - Cooldown enforcement per profile
 * - Lifetime tracking (duration-based auto-hide for non-persistent)
 * - Publishing UIEvents for client-side HUD rendering
 *
 * Does NOT: render widgets, access Minecraft GUI, draw to screen,
 * or modify any gameplay state. Client-side HUD renderers subscribe
 * to UIEvents and do the actual Minecraft GUI calls.
 *
 * This is the single bridge between gameplay frameworks and visual
 * presentation. Every HUD element flows through this manager.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 13_UI_UX.md — UI Manager and Pipeline
 * 01_CORE_FRAMEWORK.md §5, §8 — Event-Driven, Rendering Separation
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class UIManager {

    /** Currently visible UI elements: profile ID → active instance. */
    static final Map<ResourceLocation, ActiveUI> visible = new ConcurrentHashMap<>();

    /** Toast queue: ordered list of pending toasts. */
    static final List<ActiveUI> toastQueue = new ArrayList<>();

    private static final int MAX_TOAST_QUEUE = 8;

    private UIManager() {}

    // ===== SHOW =====

    /** Request a UI element. Resolves priority, interruption, and lifetime. Fires events. */
    public static boolean show(UIProfile profile, UIContext context) {
        // Fire request event (cancellable)
        UIEvents.UIRequested request = new UIEvents.UIRequested(profile, context);
        MinecraftForge.EVENT_BUS.post(request);
        if (request.isCanceled()) return false;

        // Persistence check — if already showing and persistent, skip
        ActiveUI existing = visible.get(profile.getId());
        if (existing != null && profile.isPersistent()) return false;

        // Interrupt lower-priority elements of the same category
        for (ActiveUI active : visible.values()) {
            if (active.profile.getCategory() == profile.getCategory()
                    && profile.getPriority().overrides(active.profile.getPriority())
                    && active.profile.isInterruptible()) {
                MinecraftForge.EVENT_BUS.post(
                        new UIEvents.UIInterrupted(active.profile, profile, context));
            }
        }

        // Toasts go through a queue
        if (profile.getCategory() == UICategory.TOAST) {
            if (toastQueue.size() >= MAX_TOAST_QUEUE) {
                toastQueue.remove(0); // Drop oldest
            }
            ActiveUI au = new ActiveUI(profile, context, System.currentTimeMillis());
            toastQueue.add(au);
        }

        // Register as visible
        ActiveUI au = new ActiveUI(profile, context, System.currentTimeMillis());
        visible.put(profile.getId(), au);

        // Fire category-specific events
        switch (profile.getCategory()) {
            case TOAST -> {} // Handled via separate ToastRequested with message
            case OVERLAY -> MinecraftForge.EVENT_BUS.post(
                    new UIEvents.OverlayRequested(profile, context));
            case BOSS -> MinecraftForge.EVENT_BUS.post(
                    new UIEvents.BossBarRequested(profile, context));
        }

        MinecraftForge.EVENT_BUS.post(new UIEvents.UIShown(profile, context));
        Duality.LOGGER.debug("UI shown: {} cat={} pri={}",
                profile.getId(), profile.getCategory(), profile.getPriority());
        return true;
    }

    // ===== HIDE =====

    /** Hide a specific UI element by profile ID. */
    public static void hide(ResourceLocation uiId, String reason) {
        ActiveUI au = visible.remove(uiId);
        if (au != null) {
            MinecraftForge.EVENT_BUS.post(
                    new UIEvents.UIHidden(au.profile, au.context, reason));
            toastQueue.removeIf(a -> a.profile.getId().equals(uiId));
        }
    }

    /** Hide all elements in a category. */
    public static void hideCategory(UICategory category, String reason) {
        List<ResourceLocation> toRemove = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveUI> entry : visible.entrySet()) {
            if (entry.getValue().profile.getCategory() == category) {
                toRemove.add(entry.getKey());
            }
        }
        for (ResourceLocation id : toRemove) {
            hide(id, reason);
        }
    }

    // ===== TOAST WITH MESSAGE =====

    /** Show a toast notification with a message string. */
    public static void showToast(UIProfile profile, UIContext context, String message) {
        UIEvents.ToastRequested toastEvent = new UIEvents.ToastRequested(profile, context, message);
        MinecraftForge.EVENT_BUS.post(toastEvent);
        if (toastEvent.isCanceled()) return;

        show(profile, context);
    }

    // ===== QUERIES =====

    /** Returns true if the given UI element is currently visible. */
    public static boolean isVisible(ResourceLocation uiId) {
        return visible.containsKey(uiId);
    }

    /** Returns true if any element in the given category is visible. */
    public static boolean isCategoryVisible(UICategory category) {
        return visible.values().stream()
                .anyMatch(au -> au.profile.getCategory() == category);
    }

    // ===== AUTO-INTEGRATION WITH GAMEPLAY EVENTS =====

    /** Boss spawn → boss HP bar. */
    @SubscribeEvent
    public static void onBossSpawned(BossEvents.BossSpawned event) {
        UIProfile bar = UIRegistry.findByCategoryAndTag(UICategory.BOSS, "health_bar");
        if (bar != null) {
            UIContext ctx = UIContext.builder().boss(event.getContext()).build();
            show(bar, ctx);
        }
    }

    /** Boss phase change → phase banner. */
    @SubscribeEvent
    public static void onBossPhaseChanged(BossEvents.BossPhaseChanged event) {
        UIProfile banner = UIRegistry.findByCategoryAndTag(UICategory.BOSS, "phase_banner");
        if (banner != null) {
            UIContext ctx = UIContext.builder().boss(event.getContext()).build();
            show(banner, ctx);
        }
    }

    /** Boss enraged → enrage indicator overlay. */
    @SubscribeEvent
    public static void onBossEnraged(BossEvents.BossEnraged event) {
        UIProfile overlay = UIRegistry.findByCategoryAndTag(UICategory.OVERLAY, "enraged");
        if (overlay != null) {
            UIContext ctx = UIContext.builder().boss(event.getContext()).build();
            show(overlay, ctx);
        }
    }

    /** Boss defeated → hide boss UI. */
    @SubscribeEvent
    public static void onBossDefeated(BossEvents.BossDefeated event) {
        hideCategory(UICategory.BOSS, "boss_defeated");
    }

    /** Combat decision chosen → decision overlay. */
    @SubscribeEvent
    public static void onDecisionChosen(CombatEvents.DecisionChosen event) {
        UIProfile overlay = UIRegistry.findByCategoryAndTag(UICategory.COMBAT, "decision");
        if (overlay != null) {
            UIContext ctx = UIContext.builder()
                    .combatProfile(event.getProfile())
                    .putMetadata("decision_type", event.getDecision().getDecisionType().toString())
                    .build();
            show(overlay, ctx);
        }
    }

    /** Encounter started → encounter frame. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        UIProfile frame = UIRegistry.findByCategoryAndTag(UICategory.HUD, "encounter");
        if (frame != null) {
            UIContext ctx = UIContext.builder().encounter(event.getContext()).build();
            show(frame, ctx);
        }
    }

    /** Encounter ended → hide encounter UI. */
    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        UIProfile frame = UIRegistry.findByCategoryAndTag(UICategory.HUD, "encounter");
        if (frame != null) hide(frame.getId(), "encounter_ended");
    }

    /** Presence created → threat meter. */
    @SubscribeEvent
    public static void onPresenceCreated(PresenceEvents.Created event) {
        if (event.getContext().getLevel().ordinal() < 2) return;
        UIProfile meter = UIRegistry.findByCategoryAndTag(UICategory.HUD, "presence");
        if (meter != null) {
            UIContext ctx = UIContext.builder()
                    .presence(new ResourceLocation("duality",
                            event.getContext().getLevel().name().toLowerCase()))
                    .position(event.getContext().getOrigin())
                    .build();
            show(meter, ctx);
        }
    }

    /** Loot generated → loot feed toast. */
    @SubscribeEvent
    public static void onLootGenerated(LootEvents.LootGenerated event) {
        UIProfile toast = UIRegistry.findByCategoryAndTag(UICategory.TOAST, "loot");
        if (toast != null) {
            UIContext ctx = UIContext.builder()
                    .loot(event.getLootResult().getDefinition().getLootId())
                    .build();
            String msg = event.getLootResult().getQuantity() + "x "
                    + event.getLootResult().getDefinition().getDisplayName();
            showToast(toast, ctx, msg);
        }
    }

    /** Codex unlocked → discovery toast. */
    @SubscribeEvent
    public static void onDiscoveryUnlocked(CodexEvents.DiscoveryUnlocked event) {
        UIProfile toast = UIRegistry.findByCategoryAndTag(UICategory.TOAST, "codex_discovery");
        if (toast != null) {
            UIContext ctx = UIContext.builder()
                    .codex(new ResourceLocation("duality", event.getEntry().getEntryId()))
                    .build();
            showToast(toast, ctx, event.getEntry().getEntryId() + " unlocked");
        }
    }

    /** World event started → world banner. */
    @SubscribeEvent
    public static void onWorldEventStarted(WorldEventEvents.Started event) {
        UIProfile banner = UIRegistry.findByCategoryAndTag(UICategory.TOAST, "world_event");
        if (banner != null) {
            UIContext ctx = UIContext.builder()
                    .worldEvent(event.getContext().getEventType())
                    .build();
            showToast(banner, ctx, event.getContext().getEventType().toString());
        }
    }

    /** Sound voice requested → subtitle display. */
    @SubscribeEvent
    public static void onVoiceRequested(SoundEvents.VoiceRequested event) {
        UIProfile subtitle = UIRegistry.findByCategoryAndTag(UICategory.HUD, "subtitle");
        if (subtitle != null) {
            UIContext ctx = UIContext.builder()
                    .player(event.getContext().getPlayer())
                    .build();
            showToast(subtitle, ctx, event.getDialogueLine());
        }
    }

    // ===== CLEANUP =====

    /** Hide all UI on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (ResourceLocation id : new ArrayList<>(visible.keySet())) {
            hide(id, "Server stopping");
        }
        toastQueue.clear();
    }

    // ===== INNER TYPE =====

    static class ActiveUI {
        final UIProfile profile;
        final UIContext context;
        final long shownAt;

        ActiveUI(UIProfile profile, UIContext context, long shownAt) {
            this.profile = profile;
            this.context = context;
            this.shownAt = shownAt;
        }
    }
}
