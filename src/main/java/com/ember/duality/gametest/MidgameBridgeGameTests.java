package com.ember.duality.gametest;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.encounter.EncounterAPI;
import com.ember.duality.encounter.HiddenHunterRules;
import com.ember.duality.encounter.HiddenHunterTracker;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.progression.ProgressionManager;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.relic.DialogueDB;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The Phase C "In game" bullets from tasks/todo.md, run on the real headless server through the
 * products' own entry points.
 *
 * <p><strong>C1 — the hidden hunters' gate:</strong> the ambush must find the player who has earned
 * their first Legendary-band kill (the milestone is earned for real here, by actually felling a
 * rarity-tagged zombie) and must never touch a fresh player standing right beside them. The roll
 * and the exploration condition are config, so this test drives them to certainty — chance 1.0,
 * "depth" above the sky — but the <em>gate</em> is left exactly as shipped: the milestone is the
 * only thing separating the two players.
 *
 * <p><strong>C2 — the Relic's memories:</strong> a wielder whose bond crosses a memory threshold
 * hears the revelation only in a quiet moment — never mid-fight, never hot on the heels of the
 * last one, and never twice. The 6000-tick spacing is config; the test runs with it at 250 ticks
 * so all three beats fit inside a test window, which is what lets the third assertion prove the
 * spacing veto itself: the 80-threshold beat is earned, the moment is quiet, and the voice still
 * holds it until the spacing elapses. The checkpoint ticks carry worst-case margins for
 * everything else that can hold a line: the AFFINITY voice category's 80-tick cooldown (shared
 * with the milestone lane), the 61-tick active-voice window that globally mutes new requests,
 * and the exploration chatter, which rolls 0.003/tick and may steal one such window mid-test.
 *
 * <p>What these deliberately do NOT claim: whether the ambush reads as an event rather than a
 * jump-scare, and whether the memory beat lands as a quiet moment — those are the owner's full
 * pass. The arithmetic is already pinned headlessly in {@code HiddenHunterRulesTest} and
 * {@code RelicMemoryRulesTest}; these tests pin the wiring on a live server.
 */
@GameTestHolder(Duality.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MidgameBridgeGameTests {

    private static final String TEMPLATE = "empty";

    // ==================================================================================================
    // C1 — the gate
    // ==================================================================================================

    @GameTest(template = TEMPLATE, timeoutTicks = 600)
    public static void theHuntersAmbushOnlyTheProgressedWielder(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GametestPlayers.Connected fresh = null;
        GametestPlayers.Connected progressed = null;
        boolean[] done = {false};
        double originalChance = DualityConfig.hunterAmbushChance.get();
        int originalDepthY = DualityConfig.hunterAmbushDepthY.get();
        // Certainty for the pacing knobs, never for the gate: the two players below differ only
        // in the milestone, which is exactly the card's promise. Restored on every exit path.
        Runnable restore = () -> {
            DualityConfig.hunterAmbushChance.set(originalChance);
            DualityConfig.hunterAmbushDepthY.set(originalDepthY);
        };
        try {
            // The overrides themselves: chance to certainty, "depth" above the sky so the
            // exploration clause passes on the surface in daylight.
            DualityConfig.hunterAmbushChance.set(1.0);
            DualityConfig.hunterAmbushDepthY.set(320);
            fresh = GametestPlayers.connected(helper, false);
            progressed = GametestPlayers.connected(helper, false);
            ServerPlayer quarry = progressed.player;
            quarry.setInvulnerable(true);    // the duel's balance is not what this test reads

            // The progressed player's credential: a real Legendary-band kill through the real
            // progression pipeline (Enemy + rarity + player-kill, exactly as onLivingDeath reads).
            Zombie trophy = EntityType.ZOMBIE.create(level);
            trophy.moveTo(quarry.getX(), quarry.getY(), quarry.getZ() + 1.0, 180.0f, 0.0f);
            trophy.setNoAi(true);
            MobRarityManager.setRarity(trophy, MobRarity.LEGENDARY);
            level.addFreshEntity(trophy);
            trophy.hurt(trophy.damageSources().playerAttack(quarry), 1000.0f);
            GametestPlayers.check(
                    ProgressionManager.hasMilestone(quarry, HiddenHunterRules.GATE_MILESTONE),
                    helper, "felling a LEGENDARY-band mob must earn the gate milestone");
            GametestPlayers.check(
                    !ProgressionManager.hasMilestone(fresh.player, HiddenHunterRules.GATE_MILESTONE),
                    helper, "the fresh player must start ungated");

            // The tracker re-evaluates every 100 ticks; poll on a 20-tick cadence until the
            // progressed player is in the ambush's encounter.
            final GametestPlayers.Connected freshRef = fresh;
            final ServerPlayer quarryRef = quarry;
            for (int at = 20; at <= 400; at += 20) {
                helper.runAfterDelay(at, () -> {
                    if (done[0]) return;
                    if (!EncounterAPI.isInEncounter(quarryRef)) return;
                    done[0] = true;
                    try {
                        onAmbush(helper, level, freshRef.player, quarryRef);
                    } finally {
                        restore.run();
                    }
                });
            }
            helper.runAfterDelay(420, () -> {
                if (done[0]) return;
                restore.run();
                GametestPlayers.check(false, helper,
                        "an eligible player (gate open, exploration met, chance 1.0) must be"
                                + " ambushed within four check windows");
            });
        } catch (RuntimeException | Error failure) {
            restore.run();
            GametestPlayers.remove(fresh == null ? null : fresh.player);
            GametestPlayers.remove(progressed == null ? null : progressed.player);
            throw failure;
        }
    }

    /** Everything the test claims about the moment the ambush manifests. */
    private static void onAmbush(GameTestHelper helper, ServerLevel level,
                                 ServerPlayer freshPlayer, ServerPlayer quarry) {
        GametestPlayers.check(!EncounterAPI.isInEncounter(freshPlayer), helper,
                "the gate must hold: the ungated player standing at the same spot is never"
                        + " ambushed");
        GametestPlayers.check(
                quarry.getPersistentData().getLong(HiddenHunterTracker.TAG_LAST_AMBUSH) > 0,
                helper, "the quarry's spacing stamp must record the ambush");
        GametestPlayers.check(
                freshPlayer.getPersistentData().getLong(HiddenHunterTracker.TAG_LAST_AMBUSH) == 0,
                helper, "the ungated player must carry no ambush stamp");

        Mob hunter = null;
        for (Mob mob : level.getEntitiesOfClass(Mob.class,
                quarry.getBoundingBox().inflate(32.0))) {
            if (!mob.getPersistentData().getString(HiddenHunterTracker.TAG_HUNTER).isEmpty()) {
                hunter = mob;
                break;
            }
        }
        GametestPlayers.check(hunter != null, helper,
                "the ambush must be a tagged hunter, not a vanilla spawn");
        String hunterId = hunter.getPersistentData().getString(HiddenHunterTracker.TAG_HUNTER);
        GametestPlayers.check(hunterId.equals(HiddenHunterRules.LUCEN_ID)
                        || hunterId.equals(HiddenHunterRules.VESPER_ID),
                helper, "the hunter must be Lucen or Vesper, read '" + hunterId + "'");

        Vec3 offset = hunter.position().subtract(quarry.position());
        double flat = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        GametestPlayers.check(flat >= 9.0, helper,
                "the ambush must keep its ring - " + flat + " blocks out reads as a teleport");

        EliteProfile profile = EliteRegistry.get(new ResourceLocation(hunterId));
        GametestPlayers.check(profile != null, helper,
                "the manifested hunter's elite profile must be registered");
        GametestPlayers.check(
                CodexAPI.hasDiscovered(quarry, profile.getCodexEntryId()), helper,
                "first sight must unlock the hunter's bestiary entry at the manifest");

        // The duel is not this test's subject — retire the encounter and leave the world clean.
        UUID encounterId = EncounterAPI.getEncounterContext(quarry) == null
                ? null : EncounterAPI.getEncounterContext(quarry).getEncounterId();
        hunter.discard();
        if (encounterId != null) {
            EncounterAPI.abort(encounterId, "verification complete");
        }
        GametestPlayers.remove(freshPlayer);
        GametestPlayers.remove(quarry);
        helper.succeed();
    }

    // ==================================================================================================
    // C2 — the Relic's memories
    // ==================================================================================================

    @GameTest(template = TEMPLATE, timeoutTicks = 1000)
    public static void theRelicSpeaksItsMemoriesOnlyInQuietMoments(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GametestPlayers.Connected connected = null;
        boolean[] scheduled = {false};
        int originalCooldown = DualityConfig.relicMemoryCooldownTicks.get();
        // The shipped spacing is 6000 ticks — far beyond a test window. 250 keeps the veto real
        // (a beat still waits out the last one) while letting all three thresholds land inside
        // the test. Restored on every exit path.
        DualityConfig.relicMemoryCooldownTicks.set(250);
        Runnable restore = () -> DualityConfig.relicMemoryCooldownTicks.set(originalCooldown);
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer wielder = connected.player;
            // The suites share one world, and its monsters roam — a stray zombie that reaches
            // this wielder re-stamps lastHurtByMob and reopens the combat window forever, which
            // once starved the 80-threshold beat to its timeout (run 12/15 flake). The wielder
            // stays invulnerable except for the one controlled hurt below.
            wielder.setInvulnerable(true);

            // A partner for the combat window: alive and noAi, so the last-hurt-by stamp the
            // memory rules read stays meaningful for as long as the test needs it.
            Zombie sparring = EntityType.ZOMBIE.create(level);
            sparring.moveTo(wielder.getX(), wielder.getY(), wielder.getZ() + 3.0, 180.0f, 0.0f);
            sparring.setNoAi(true);
            level.addFreshEntity(sparring);

            Set<String> lines40 = new HashSet<>(DialogueDB.linesFor(DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_40));
            Set<String> lines60 = new HashSet<>(DialogueDB.linesFor(DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_60));
            Set<String> lines80 = new HashSet<>(DialogueDB.linesFor(DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_80));

            // Affinity arithmetic (RelicWhisper.calcAffinity caps every term): kills 5 (+10),
            // one boss (+15), four perfects (+20) = 45 — the 40 threshold is crossed the moment
            // the relic is worn, in a quiet session. The later steps deepen the bond through the
            // two terms the setup leaves room under: breaks (capped +20) and kills (capped +30).
            final boolean[] relicOn = {false};
            wielder.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                data.setRelicEquipped(true);
                data.setRelicTotalKills(5);
                data.setRelicBossKills(1);
                data.setRelicPerfectCount(4);
                relicOn[0] = data.hasRelicEquipped();
            });

            final ServerPlayer p = wielder;
            final GametestPlayers.Connected c = connected;
            final Zombie partner = sparring;

            // Forensics while the timing is being pinned: the whisper count every 20 ticks, so
            // a failing check can name the exact tick each voice landed.
            final StringBuilder trajectory = new StringBuilder();
            for (int t = 100; t <= 880; t += 20) {
                final int at = t;
                helper.runAfterDelay(at, () ->
                        trajectory.append("T+").append(at).append(':')
                                .append(c.whisperLines().size()).append(' '));
            }

            // --- +260: the first revelation has been spoken in the quiet ---------------------
            // The 40-beat fires at the login grace (100) plus at most one stolen active-voice
            // window if the exploration chatter rolls early.
            scheduled[0] = true;
            helper.runAfterDelay(260, guarded(restore, () ->
                    GametestPlayers.check(c.whispersOf(lines40) == 1, helper,
                            "the 40-threshold memory must fire once the session settles"
                                    + " (heard " + c.whispersOf(lines40) + " of the pool; total"
                                    + " whispers " + c.whispers() + "; relic attached "
                                    + relicOn[0] + ")")));

            // --- +280: the bond deepens mid-fight — the 60 threshold is earned under fire ----
            helper.runAfterDelay(280, guarded(restore, () -> {
                p.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(
                        data -> data.setRelicBreakCount(2));    // affinity 65
                p.setInvulnerable(false);   // the controlled hurt must land and stamp lastHurtByMob
                p.hurt(p.damageSources().mobAttack(partner), 4.0f);
                p.setInvulnerable(true);    // back behind the shield before the world can answer
            }));

            // --- +350: still inside the combat window — the memory holds its tongue ----------
            // The beat was earned at +281; the hurt's stamp keeps the window open until +380.
            helper.runAfterDelay(350, guarded(restore, () ->
                    GametestPlayers.check(c.whispersOf(lines60) == 0, helper,
                            "the 60-threshold memory must not speak while the wielder is"
                                    + " mid-fight")));

            // --- +490: the fight is over — the deferred memory finally speaks ---------------
            // Earliest fire is the combat window's end (+380); the spacing (40-beat + 250) and
            // the AFFINITY category (80 ticks) both clear earlier. Latest is one stolen
            // active-voice window on top (+61).
            helper.runAfterDelay(490, guarded(restore, () ->
                    GametestPlayers.check(c.whispersOf(lines60) == 1, helper,
                            "the deferred 60-threshold memory must fire once the fight is"
                                    + " over (heard " + c.whispersOf(lines60) + "; so far: "
                                    + c.whisperLines() + "; trajectory: " + trajectory + ")")));

            // --- +510: the 80 threshold is earned, the moment is quiet, the voice still waits -
            helper.runAfterDelay(510, guarded(restore, () ->
                    p.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(
                            data -> data.setRelicTotalKills(15))));    // affinity 85

            // --- +560: the spacing veto — an earned beat is not a scheduled one --------------
            // The 80-beat cannot fire before the 60-beat's spacing elapses (>= +630 even in the
            // earliest case), so at +560 it has been earned for 50 ticks and still waits.
            helper.runAfterDelay(560, guarded(restore, () ->
                    GametestPlayers.check(c.whispersOf(lines80) == 0, helper,
                            "the 80-threshold memory must wait out the spacing before it"
                                    + " speaks (heard " + c.whispersOf(lines80) + "; so far: "
                                    + c.whisperLines() + ")")));

            // --- +880: the last revelation has landed, and nothing ever repeated -------------
            // The 80-beat is due at the 60-beat's fire + 250 (<= +740 in the worst realistic
            // case), plus at most one 61-tick active-voice window stolen by the exploration
            // chatter — +880 brackets all of it with margin.
            helper.runAfterDelay(880, guarded(restore, () -> {
                GametestPlayers.check(c.whispersOf(lines80) == 1, helper,
                        "the 80-threshold memory must fire once the spacing elapses"
                                + " (heard " + c.whispersOf(lines80) + "; so far: "
                                + c.whisperLines() + "; trajectory: " + trajectory + ")");
                GametestPlayers.check(c.whispersOf(lines40) == 1 && c.whispersOf(lines60) == 1,
                        helper, "each memory must speak exactly once (40: "
                                + c.whispersOf(lines40) + ", 60: " + c.whispersOf(lines60) + ")");
                GametestPlayers.remove(partner);
                GametestPlayers.remove(p);
                helper.succeed();
            }));
        } catch (RuntimeException | Error failure) {
            restore.run();
            GametestPlayers.remove(connected == null ? null : connected.player);
            throw failure;
        }
    }

    /**
     * Wraps a scheduled step so a failing assertion restores the config override before the
     * failure surfaces — the other suites in the same server must never see this test's pacing
     * knobs. The success path restores in its own final step.
     */
    private static Runnable guarded(Runnable restore, Runnable step) {
        return () -> {
            try {
                step.run();
            } catch (RuntimeException | Error failure) {
                restore.run();
                throw failure;
            }
        };
    }
}
