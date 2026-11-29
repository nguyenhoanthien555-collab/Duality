package com.ember.duality.gametest;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossContext;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.boss.BossProfile;
import com.ember.duality.codex.CodexEntry;
import com.ember.duality.codex.CodexEvents;
import com.ember.duality.combat.CombatDecision;
import com.ember.duality.combat.CombatEvents;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.encounter.EncounterContext;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.encounter.EncounterState;
import com.ember.duality.presence.PresenceContext;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.presence.PresenceLevel;
import com.ember.duality.sound.SoundContext;
import com.ember.duality.sound.SoundEvents;
import com.ember.duality.sound.SoundProfile;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.ui.UIEvents;
import com.ember.duality.ui.UICategory;
import com.ember.duality.ui.UIManager;
import com.ember.duality.worldevent.WorldEventContext;
import com.ember.duality.worldevent.WorldEventEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The 2026-09-14 "clean screen" contract, pinned headless: the owner wants nothing popping up
 * during ordinary play, so every popup fan-out was removed from UIManager — and these tests are
 * the tripwire that keeps it removed. Each test posts the same gameplay events production code
 * posts (through the real Forge bus, on the real server thread) and asserts the UIEvents side
 * of the bus stays silent.
 *
 * <p>The client-side render fan-out (ClientEventRouter → ClientRenderAPI → renderers) is
 * Dist.CLIENT and never loads on this headless server; it was swept and live-verified in the
 * owner's client the same day. What these tests own is the common-side bridge: if anyone wires
 * a popup back into UIManager, the "nothing on screen" rows below fail with the offending
 * profile id in the message.
 *
 * <p>The two kept rows are the other half of the contract: boss UI inside a fight and the
 * Relic's voice subtitle are content moments, not popups, and must keep firing.
 */
@GameTestHolder(Duality.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CleanScreenGameTests {

    private static final String TEMPLATE = "empty";

    // ----------------------------------------------------------------------------------------------------
    // The clean screen: gameplay moments that must NOT reach UIEvents
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void aCombatDecisionPutsNothingOnScreen(GameTestHelper helper) {
        // The "AOE ATTACK" overlay: the combat brain chooses decisions constantly during any
        // elite or boss fight, and each one used to raise on-screen text. The decision carries
        // a namespaced type — the exact value that once crashed the client when it was
        // double-namespaced into a ResourceLocation.
        CombatDecision decision = CombatDecision.builder()
                .decisionType(new ResourceLocation("duality", "ability"))
                .priority(5).score(0.58).build();
        assertNoUi(helper, "a chosen combat decision",
                () -> MinecraftForge.EVENT_BUS.post(new CombatEvents.DecisionChosen(
                        decision, CombatProfile.judge())));
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void aWorldEventStartPutsNothingOnScreen(GameTestHelper helper) {
        // The blood-moon-style banner: world events still tick and change the world, but they
        // must not announce themselves on the owner's screen. This posts the raw bus event —
        // deliberately NOT through WorldEventManager — so no world event instance is created,
        // nothing ticks, and the only things that can answer are the toast fan-outs; that is
        // the UIManager contract under test here.
        WorldEventContext ctx = WorldEventContext.builder()
                .eventType(new ResourceLocation("duality", "blood_moon"))
                .center(BlockPos.ZERO)
                .dimension(new ResourceLocation("minecraft", "overworld"))
                .radius(16.0)
                .startTime(System.currentTimeMillis())
                .build();
        assertNoUi(helper, "a world event starting",
                () -> MinecraftForge.EVENT_BUS.post(new WorldEventEvents.Started(ctx)));
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void aCodexDiscoveryPutsNothingOnScreen(GameTestHelper helper) {
        // Nine of these fired at every login before the sweep; the codex itself keeps
        // unlocking, it just no longer toasts.
        CodexEntry entry = CodexEntry.builder()
                .entryId("clean_screen.canary").sourceEvent("gametest").build();
        assertNoUi(helper, "a codex discovery unlocking",
                () -> MinecraftForge.EVENT_BUS.post(new CodexEvents.DiscoveryUnlocked(entry)));
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void anEncounterFramePutsNothingOnScreen(GameTestHelper helper) {
        // The encounter start/end frame — the fight state may change, the screen may not.
        EncounterContext ctx = EncounterContext.builder()
                .encounterType(new ResourceLocation("duality", "clean_screen_canary"))
                .threatTier(ThreatTier.EPIC).build();
        assertNoUi(helper, "an encounter starting",
                () -> MinecraftForge.EVENT_BUS.post(new EncounterEvents.Started(ctx)));
        assertNoUi(helper, "an encounter ending",
                () -> MinecraftForge.EVENT_BUS.post(new EncounterEvents.Ended(ctx, EncounterState.VICTORY)));
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void aPresenceDoesNotEscalateIntoASurgeWorldEvent(GameTestHelper helper) {
        // The two "duality: presence surge" popups the owner screenshot: WorldEventManager used
        // to bridge every DANGER+ presence into a presence_surge world event, whose toast then
        // reached the screen. The bridge is gone — a presence may exist, it must not
        // self-promote into a world event.
        List<WorldEventEvents.Started> started = new ArrayList<>();
        Object listener = new Object() {
            @SubscribeEvent
            public void onStarted(WorldEventEvents.Started event) { started.add(event); }
        };
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            PresenceContext presence = PresenceContext.builder()
                    .presenceId(UUID.randomUUID())
                    .level(PresenceLevel.DANGER)
                    .threatTier(ThreatTier.EPIC).build();
            MinecraftForge.EVENT_BUS.post(new PresenceEvents.Created(presence));
            GametestPlayers.check(started.isEmpty(), helper,
                    "a DANGER presence must not auto-start a world event - the presence_surge"
                            + " bridge was removed at the owner's request, but it fired "
                            + started.size() + " world event(s), first type "
                            + (started.isEmpty() ? "-" : started.get(0).getContext().getEventType()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        helper.succeed();
    }

    // ----------------------------------------------------------------------------------------------------
    // The kept half: content moments that MUST reach UIEvents
    // ----------------------------------------------------------------------------------------------------

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void aBossStillRaisesItsHealthBarAndLosesItWhenTheWielderFalls(GameTestHelper helper) {
        // The boss bar inside a fight is kept — and the despawn hide beside it is the
        // live-found bug: when the wielder falls and the boss despawns, BossManager fires
        // BossDespawned (not BossDefeated), and before the fix nothing hid the BOSS category,
        // so "The Arbiter" bar survived the respawn, the relog, and the next session.
        BossContext boss = BossContext.builder()
                .bossUuid(UUID.randomUUID())
                .profile(BossProfile.builder()
                        .bossId(new ResourceLocation("duality", "clean_screen_canary"))
                        .displayName("Clean Screen Canary").build())
                .build();
        UiRecorder recorder = new UiRecorder();
        MinecraftForge.EVENT_BUS.register(recorder);
        try {
            // The suites share one world and one static UIManager, and the journey test may be
            // holding its own ui.boss.health_bar (persistent) at this very tick — show()'s
            // persistent guard would swallow this spawn's raise and the first assertion would
            // fail on the other test's bar (run 15). Clear the category first so this canary
            // observes its own bar; the finally-block leaves nothing behind either way.
            UIManager.hideCategory(UICategory.BOSS, "clean_screen_test_setup");
            MinecraftForge.EVENT_BUS.post(new BossEvents.BossSpawned(boss));
            GametestPlayers.check(!recorder.shown.isEmpty(), helper,
                    "a boss spawning must still raise its health bar - that is a kept content"
                            + " moment, not a popup; nothing reached UIEvents.UIShown");
            GametestPlayers.check(recorder.shown.stream()
                            .anyMatch(e -> e.getProfile().getCategory() == UICategory.BOSS),
                    helper, "the UI raised on boss spawn must be the BOSS health bar, not some"
                            + " other category the sweep was supposed to remove");

            MinecraftForge.EVENT_BUS.post(new BossEvents.BossDespawned(boss, "manifest_player_death"));
            GametestPlayers.check(!recorder.hidden.isEmpty(), helper,
                    "a boss despawning when the wielder falls must take its bar down - the"
                            + " boss UI may not outlive the fight");
        } finally {
            // Belt and braces: even if an assertion above failed, leave no BOSS UI visible for
            // whichever suite runs next — UIManager's map is static.
            MinecraftForge.EVENT_BUS.post(new BossEvents.BossDefeated(boss));
            MinecraftForge.EVENT_BUS.unregister(recorder);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 10)
    public static void theRelicStillSpeaksThroughTheSubtitle(GameTestHelper helper) {
        // The voice subtitle is the other kept moment: the Relic talks below the screen, not
        // in popups. It rides the ToastRequested channel with the spoken line as its message.
        UiRecorder recorder = new UiRecorder();
        MinecraftForge.EVENT_BUS.register(recorder);
        try {
            MinecraftForge.EVENT_BUS.post(new SoundEvents.VoiceRequested(
                    SoundProfile.voice(new ResourceLocation("duality", "clean_screen_canary")),
                    SoundContext.builder().build(),
                    "So... you can do it too."));
            GametestPlayers.check(recorder.toasts.stream()
                            .anyMatch(e -> "So... you can do it too.".equals(e.getMessage())),
                    helper, "a Relic voice line must still reach the subtitle channel with its"
                            + " spoken text intact; " + recorder.toasts.size() + " toast(s) fired");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(recorder);
        }
        helper.succeed();
    }

    // ----------------------------------------------------------------------------------------------------
    // fixtures
    // ----------------------------------------------------------------------------------------------------

    /**
     * The clean-screen assertion: run one gameplay moment, then demand the UIEvents side of
     * the bus stayed silent for it. Events travel the Forge bus synchronously, so the moment
     * the post() returns, every would-be popup has already fired — or never will.
     */
    private static void assertNoUi(GameTestHelper helper, String moment, Runnable post) {
        UiRecorder recorder = new UiRecorder();
        MinecraftForge.EVENT_BUS.register(recorder);
        try {
            post.run();
            List<String> offenders = new ArrayList<>();
            for (UIEvents.UIShown e : recorder.shown) offenders.add("UIShown " + e.getProfile().getId());
            for (UIEvents.ToastRequested e : recorder.toasts) offenders.add("Toast " + e.getProfile().getId());
            GametestPlayers.check(offenders.isEmpty(), helper,
                    moment + " must not put anything on screen (owner's clean-screen contract),"
                            + " but it raised: " + offenders);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(recorder);
        }
        helper.succeed();
    }

    /** Captures every UIEvent fired while registered. Instance-registered so unregister is exact. */
    private static final class UiRecorder {
        final List<UIEvents.UIShown> shown = new ArrayList<>();
        final List<UIEvents.ToastRequested> toasts = new ArrayList<>();
        final List<UIEvents.UIHidden> hidden = new ArrayList<>();

        @SubscribeEvent
        public void onShown(UIEvents.UIShown event) { shown.add(event); }

        @SubscribeEvent
        public void onToast(UIEvents.ToastRequested event) { toasts.add(event); }

        @SubscribeEvent
        public void onHidden(UIEvents.UIHidden event) { hidden.add(event); }
    }
}
