package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.client.ui.InvasionBannerRenderer;
import com.ember.duality.codex.CodexEvents;
import com.ember.duality.combat.CombatEvents;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.loot.LootEvents;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.sound.SoundEvents;
import com.ember.duality.ui.UIEvents;
import com.ember.duality.combatfeel.CombatFeelEvents;
import com.ember.duality.vfx.VFXEvents;
import com.ember.duality.worldevent.WorldEventEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Single client-side subscriber that listens to every framework event
 * and dispatches them to the appropriate renderer modules.
 *
 * This is a PURE ROUTER. It does NOT:
 * - Render anything
 * - Play sounds
 * - Spawn particles
 * - Modify gameplay state
 * - Own any rendering logic
 *
 * It only receives framework events and calls the corresponding
 * renderer dispatch method. Renderers implement the actual
 * Minecraft client API calls.
 *
 * Each handler method:
 * 1. Logs the event at DEBUG level
 * 2. Dispatches to the appropriate renderer via ClientRenderAPI
 * 3. Returns immediately — no blocking, no heavy logic
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5, §8 — Event-Driven, Rendering Separation
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientEventRouter {

    private ClientEventRouter() {}

    // ===== BOSS EVENTS =====

    @SubscribeEvent
    public static void onBossSpawned(BossEvents.BossSpawned event) {
        Duality.LOGGER.debug("ClientRouter: BossSpawned {}", event.getContext().getProfile().getBossId());
        ClientRenderAPI.dispatchBoss("spawned", event.getContext());
    }

    @SubscribeEvent
    public static void onBossPhaseChanged(BossEvents.BossPhaseChanged event) {
        Duality.LOGGER.debug("ClientRouter: BossPhaseChanged {}→{}",
                event.getOldPhase(), event.getNewPhase());
        ClientRenderAPI.dispatchBoss("phase_changed", event.getContext());
    }

    @SubscribeEvent
    public static void onBossEnraged(BossEvents.BossEnraged event) {
        Duality.LOGGER.debug("ClientRouter: BossEnraged {}", event.getReason());
        ClientRenderAPI.dispatchBoss("enraged", event.getContext());
    }

    @SubscribeEvent
    public static void onBossDefeated(BossEvents.BossDefeated event) {
        Duality.LOGGER.debug("ClientRouter: BossDefeated {}", event.getContext().getProfile().getBossId());
        ClientRenderAPI.dispatchBoss("defeated", event.getContext());
    }

    @SubscribeEvent
    public static void onBossStateChanged(BossEvents.BossStateChanged event) {
        Duality.LOGGER.debug("ClientRouter: BossStateChanged {}→{}",
                event.getOldState(), event.getNewState());
    }

    // ===== COMBAT EVENTS =====

    @SubscribeEvent
    public static void onDecisionGenerated(CombatEvents.DecisionGenerated event) {
        Duality.LOGGER.debug("ClientRouter: DecisionGenerated {} score={}",
                event.getDecision().getDecisionType(), String.format("%.2f", event.getDecision().getScore()));
    }

    @SubscribeEvent
    public static void onDecisionChosen(CombatEvents.DecisionChosen event) {
        Duality.LOGGER.debug("ClientRouter: DecisionChosen {}",
                event.getDecision().getDecisionType());
        ClientRenderAPI.dispatchCombat(event.getDecision().getDecisionType().toString(), event.getProfile());
    }

    @SubscribeEvent
    public static void onStateChanged(CombatEvents.StateChanged event) {
        Duality.LOGGER.debug("ClientRouter: CombatStateChanged {}→{}",
                event.getOldState(), event.getNewState());
    }

    // ===== ENCOUNTER EVENTS =====

    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        Duality.LOGGER.debug("ClientRouter: EncounterStarted {}",
                event.getContext().getEncounterType());
        ClientRenderAPI.dispatchOverlay("encounter_started", event.getContext().getThreatTier());
    }

    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        Duality.LOGGER.debug("ClientRouter: EncounterEnded {} victory={}",
                event.getContext().getEncounterType(), event.isVictory());
        ClientRenderAPI.dispatchOverlay("encounter_ended", event.getContext().getThreatTier());
    }

    // ===== PRESENCE EVENTS =====

    @SubscribeEvent
    public static void onPresenceCreated(PresenceEvents.Created event) {
        Duality.LOGGER.debug("ClientRouter: PresenceCreated level={}",
                event.getContext().getLevel());
    }

    @SubscribeEvent
    public static void onPresenceEnded(PresenceEvents.Ended event) {
        Duality.LOGGER.debug("ClientRouter: PresenceEnded {}", event.getContext().getPresenceId());
    }

    // ===== LOOT EVENTS =====

    @SubscribeEvent
    public static void onLootGenerated(LootEvents.LootGenerated event) {
        Duality.LOGGER.debug("ClientRouter: LootGenerated {} qty={}",
                event.getLootResult().getDefinition().getLootId(),
                event.getLootResult().getQuantity());
        ClientRenderAPI.dispatchLoot(event.getLootResult());
    }

    @SubscribeEvent
    public static void onLootGranted(LootEvents.LootGranted event) {
        Duality.LOGGER.debug("ClientRouter: LootGranted {} → player={}",
                event.getLootResult().getDefinition().getLootId(),
                event.getPlayerId());
    }

    // ===== CODEX EVENTS =====

    @SubscribeEvent
    public static void onDiscoveryUnlocked(CodexEvents.DiscoveryUnlocked event) {
        Duality.LOGGER.debug("ClientRouter: DiscoveryUnlocked {}",
                event.getEntry().getEntryId());
        ClientRenderAPI.dispatchCodex("discovered", event.getEntry().getEntryId());
    }

    @SubscribeEvent
    public static void onDiscoveryCompleted(CodexEvents.DiscoveryCompleted event) {
        Duality.LOGGER.debug("ClientRouter: DiscoveryCompleted {}",
                event.getEntry().getEntryId());
        ClientRenderAPI.dispatchCodex("completed", event.getEntry().getEntryId());
    }

    // ===== SOUND EVENTS =====

    @SubscribeEvent
    public static void onSoundRequested(SoundEvents.SoundRequested event) {
        Duality.LOGGER.debug("ClientRouter: SoundRequested {} cat={}",
                event.getProfile().getId(), event.getProfile().getCategory());
        ClientRenderAPI.dispatchSound("requested", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onSoundStarted(SoundEvents.SoundStarted event) {
        Duality.LOGGER.debug("ClientRouter: SoundStarted {}",
                event.getProfile().getId());
        ClientRenderAPI.dispatchSound("started", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onSoundStopped(SoundEvents.SoundStopped event) {
        Duality.LOGGER.debug("ClientRouter: SoundStopped {} reason={}",
                event.getProfile().getId(), event.getReason());
        ClientRenderAPI.dispatchSound("stopped", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onMusicTransition(SoundEvents.MusicTransition event) {
        Duality.LOGGER.debug("ClientRouter: MusicTransition {}→{}",
                event.getFromTrack() != null ? event.getFromTrack().getId() : "none",
                event.getToTrack().getId());
        ClientRenderAPI.dispatchSound("music_transition", event.getToTrack(), event.getContext());
    }

    @SubscribeEvent
    public static void onVoiceRequested(SoundEvents.VoiceRequested event) {
        Duality.LOGGER.debug("ClientRouter: VoiceRequested {}",
                event.getProfile().getId());
        ClientRenderAPI.dispatchSound("voice", event.getProfile(), event.getContext());
    }

    // ===== VFX EVENTS =====

    @SubscribeEvent
    public static void onVFXRequested(VFXEvents.VFXRequested event) {
        Duality.LOGGER.debug("ClientRouter: VFXRequested {} cat={}",
                event.getProfile().getId(), event.getProfile().getCategory());
    }

    @SubscribeEvent
    public static void onVFXStarted(VFXEvents.VFXStarted event) {
        Duality.LOGGER.debug("ClientRouter: VFXStarted {} cat={}",
                event.getProfile().getId(), event.getProfile().getCategory());
        ClientRenderAPI.dispatchVFX("started", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onVFXStopped(VFXEvents.VFXStopped event) {
        Duality.LOGGER.debug("ClientRouter: VFXStopped {} reason={}",
                event.getProfile().getId(), event.getReason());
        ClientRenderAPI.dispatchVFX("stopped", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onScreenEffectRequested(VFXEvents.ScreenEffectRequested event) {
        Duality.LOGGER.debug("ClientRouter: ScreenEffectRequested {}",
                event.getProfile().getId());
        ClientRenderAPI.dispatchOverlay("screen_effect", event.getContext().getMetadata("source", Object.class));
    }

    @SubscribeEvent
    public static void onCameraShakeRequested(VFXEvents.CameraShakeRequested event) {
        Duality.LOGGER.debug("ClientRouter: CameraShakeRequested {}",
                event.getProfile().getId());
    }

    // ===== UI EVENTS =====

    @SubscribeEvent
    public static void onUIRequested(UIEvents.UIRequested event) {
        Duality.LOGGER.debug("ClientRouter: UIRequested {} cat={}",
                event.getProfile().getId(), event.getProfile().getCategory());
    }

    @SubscribeEvent
    public static void onUIShown(UIEvents.UIShown event) {
        Duality.LOGGER.debug("ClientRouter: UIShown {} cat={}",
                event.getProfile().getId(), event.getProfile().getCategory());
        ClientRenderAPI.dispatchUI(event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onUIHidden(UIEvents.UIHidden event) {
        Duality.LOGGER.debug("ClientRouter: UIHidden {} reason={}",
                event.getProfile().getId(), event.getReason());
    }

    @SubscribeEvent
    public static void onToastRequested(UIEvents.ToastRequested event) {
        Duality.LOGGER.debug("ClientRouter: ToastRequested {} msg={}",
                event.getProfile().getId(), event.getMessage());
        ClientRenderAPI.dispatchToast(event.getProfile(), event.getContext(), event.getMessage());
    }

    @SubscribeEvent
    public static void onBossBarRequested(UIEvents.BossBarRequested event) {
        Duality.LOGGER.debug("ClientRouter: BossBarRequested {}",
                event.getProfile().getId());
    }

    // ===== WORLD EVENT EVENTS =====

    @SubscribeEvent
    public static void onWorldEventStarted(WorldEventEvents.Started event) {
        Duality.LOGGER.debug("ClientRouter: WorldEventStarted {}",
                event.getContext().getEventType());
        InvasionBannerRenderer.show(
                event.getContext().getEventType().toString(),
                "#FFAA00", 1200);
    }

    @SubscribeEvent
    public static void onWorldEventEnded(WorldEventEvents.Ended event) {
        Duality.LOGGER.debug("ClientRouter: WorldEventEnded {} state={}",
                event.getContext().getEventType(), event.getFinalState());
        InvasionBannerRenderer.hide();
    }

    // ===== COMBAT FEEL EVENTS =====

    @SubscribeEvent
    public static void onCombatFeelStarted(CombatFeelEvents.CombatFeelStarted event) {
        Duality.LOGGER.debug("ClientRouter: CombatFeelStarted {} cat={}",
                event.getProfile().getId(), event.getProfile().getCategory());
        ClientRenderAPI.dispatchCombatFeel("started", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onCombatFeelStopped(CombatFeelEvents.CombatFeelStopped event) {
        Duality.LOGGER.debug("ClientRouter: CombatFeelStopped {} reason={}",
                event.getProfile().getId(), event.getReason());
        ClientRenderAPI.dispatchCombatFeel("stopped", event.getProfile(), event.getContext());
    }

    @SubscribeEvent
    public static void onCombatFeelInterrupted(CombatFeelEvents.CombatFeelInterrupted event) {
        Duality.LOGGER.debug("ClientRouter: CombatFeelInterrupted {} by {}",
                event.getInterrupted().getId(), event.getBy().getId());
    }
}
