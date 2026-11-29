package com.ember.duality.gametest;

import com.ember.duality.Duality;
import com.ember.duality.boss.ArbiterBossHandler;
import com.ember.duality.boss.ArbiterGateData;
import com.ember.duality.boss.ArbiterProxyEntity;
import com.ember.duality.boss.BossManager;
import com.ember.duality.mastery.MasteryManager;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModItems;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.UUID;

/**
 * The todo.md "In game" journey bullet for the Arbiter (B2/B4 + Checkpoint B), run on the real
 * headless server as one sequenced test — the whole encounter is one-per-world gated and one
 * attempt is live server-wide, so the journey is a single narrative, not parallel scenes:
 * manifest → engage → Reckoning's cracks → the Shattering's rim break (fairness window first)
 * → the wielder's death resets without consuming the gate → re-manifest → kill → the gate locks
 * permanently, the TRANSCENDENT trio drops, the remembrance is recorded and the Anchor seals.
 *
 * <p>What this deliberately does NOT claim: the feel of the three phases, every attack's
 * counterplay under human hands, and the §6.4 final moment as an experience — those stay with
 * the owner's full pass. The Inversion's parry-cancel is pinned headlessly in
 * {@code ArbiterRulesTest} and its event wiring in {@code BalanceWeaponParryPassiveTest}.
 *
 * <p><strong>Repeatability note:</strong> the gate is per-world SavedData and persists in the
 * gametest server's working directory — this test consumes it on purpose. Delete
 * {@code run-gametest/} before each {@code runGameTestServer} run (it regenerates from scratch).
 */
@GameTestHolder(Duality.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ArbiterJourneyGameTests {

    private static final String TEMPLATE = "empty";

    /** The arena is manifested this far above the terrain's surface, so the disc has air to fill. */
    private static final int MANIFEST_ELEVATION = 12;

    @GameTest(template = TEMPLATE, timeoutTicks = 600)
    public static void theThresholdJourneyManifestsFightsResetsAndLocks(GameTestHelper helper) {
        // The encounter is parked by default (arbiter.enabled = false); this journey validates
        // the enabled path, so it opts in for the run. Process-wide and safe: no other test
        // spawns or summons an Arbiter, and the gametest JVM exits with the suite.
        DualityConfig.arbiterEnabled.set(true);

        ServerLevel level = helper.getLevel();
        GametestPlayers.Connected connected = null;
        boolean[] scheduled = {false};
        try {
            connected = GametestPlayers.connected(helper, false);
            ServerPlayer player = connected.player;
            player.setInvulnerable(true);   // the engine's attacks are not what this test reads

            // The manifest point: high enough that the r20 disc finds air to fill.
            BlockPos ground = level.getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING, helper.absolutePos(BlockPos.ZERO));
            player.teleportTo(level, ground.getX() + 0.5, ground.getY() + MANIFEST_ELEVATION,
                    ground.getZ() + 0.5, 0.0f, 0.0f);
            GametestPlayers.check(ArbiterBossHandler.manifest(player), helper,
                    "the first manifestation must succeed on an unconsumed gate");

            ArbiterGateData gate = ArbiterGateData.get(level);
            BlockPos center = gate.getArenaCenter();
            GametestPlayers.check(gate.hasEverManifested() && gate.getManifestCount() == 1,
                    helper, "the manifestation must be recorded in the gate");
            GametestPlayers.check(level.getBlockState(center.above()).is(Blocks.SEA_LANTERN),
                    helper, "the Anchor must hang above the manifest point");
            GametestPlayers.check(gate.getPlatformBlocks().length > 100, helper,
                    "the platform ledger must carry the disc (read "
                            + gate.getPlatformBlocks().length + " columns)");

            ArbiterProxyEntity proxy = arbiterNear(level, center);
            GametestPlayers.check(proxy != null, helper, "the Arbiter proxy must answer");
            UUID proxyId = proxy.getUUID();
            proxy.setNoAi(true);    // the moveset engine is not what this test reads either
            GametestPlayers.check(BossManager.isActive(proxyId), helper,
                    "the proxy must register with the boss framework on join");
            // Baseline for the approach-line read: the manifest's own voice beat is what the
            // next assertion listens for, counted by its exact line pool.
            final GametestPlayers.Connected conn = connected;
            final int beforeManifest = conn.whispers();
            final java.util.Set<String> approachLines = new java.util.HashSet<>(
                    com.ember.duality.relic.DialogueDB.linesFor(
                            com.ember.duality.relic.DialogueDB.Trigger.ARBITER_APPROACH));

            final ServerPlayer wielder = player;
            final BlockPos firstCenter = center;

            // --- tick 60: the approach line has landed, and the fight engages --------------------
            scheduled[0] = true;
            helper.runAfterDelay(60, () -> {
                GametestPlayers.check(conn.whispersOf(approachLines) >= 1, helper,
                        "the Relic's approach line must fire with the manifestation (pool hits "
                                + conn.whispersOf(approachLines) + ", total whispers "
                                + conn.whispers() + " against " + beforeManifest
                                + " before the manifest)");
                ArbiterProxyEntity first = (ArbiterProxyEntity) level.getEntity(proxyId);
                GametestPlayers.check(first != null, helper, "the proxy must still stand");
                // Sized off its real health so the framework's own arithmetic lands at 45%.
                sizedBlow(first, wielder, 0.45f);
                GametestPlayers.check(BossManager.getContext(proxyId) != null
                                && BossManager.getContext(proxyId).getState().toString()
                                .equals("ENGAGED"),
                        helper, "the first blow must engage the fight");
                GametestPlayers.check(phaseOf(level, proxyId).endsWith("reckoning"), helper,
                        "at 45% the fight must enter the Reckoning, read " + phaseOf(level, proxyId));
                GametestPlayers.check(crackedColumns(level, gate.getPlatformBlocks()) > 0,
                        helper, "the Reckoning must crack the platform it placed");
            });

            // --- tick 100: the Shattering schedules its rim break -------------------------
            helper.runAfterDelay(100, () -> {
                ArbiterProxyEntity first = (ArbiterProxyEntity) level.getEntity(proxyId);
                sizedBlow(first, wielder, 0.12f);
                GametestPlayers.check(phaseOf(level, proxyId).endsWith("shattering"), helper,
                        "at 12% the fight must enter the Shattering, read "
                                + phaseOf(level, proxyId));
            });

            // --- tick 130: still inside the 40-tick fairness window ------------------------
            helper.runAfterDelay(130, () -> {
                long[] ledger = ArbiterGateData.get(level).getPlatformBlocks();
                GametestPlayers.check(outerColumnsStanding(level, ledger, firstCenter) > 0,
                        helper, "the rim must still stand through the fairness window - a"
                                + " doomed floor that drops instantly is not counterable");
            });

            // --- tick 160: the rim is gone; then the wielder falls (D5) --------------------
            helper.runAfterDelay(160, () -> {
                long[] ledger = ArbiterGateData.get(level).getPlatformBlocks();
                GametestPlayers.check(outerColumnsStanding(level, ledger, firstCenter) == 0,
                        helper, "the rim outside radius 14 must break away after its window");

                wielder.kill();
                GametestPlayers.check(level.getEntity(proxyId) == null, helper,
                        "the wielder's death must despawn the Arbiter");
                GametestPlayers.check(!BossManager.isActive(proxyId), helper,
                        "the attempt must reset with the boss framework");
                ArbiterGateData gateNow = ArbiterGateData.get(level);
                GametestPlayers.check(!gateNow.isDefeated(), helper,
                        "the reset must not consume the gate - D5's whole point");
                GametestPlayers.check(gateNow.getManifestCount() == 1, helper,
                        "a reset attempt is not a new manifestation in the gate's book");

                // Back on the player's feet, back into the air, and back to the Threshold.
                wielder.setHealth(20.0f);
                wielder.teleportTo(level, wielder.getX(), firstCenter.getY() + MANIFEST_ELEVATION,
                        wielder.getZ(), 0.0f, 0.0f);
                GametestPlayers.check(ArbiterBossHandler.manifest(wielder), helper,
                        "re-manifesting after a reset must succeed - the fight is"
                                + " re-attemptable without being farmable");
                GametestPlayers.check(ArbiterGateData.get(level).getManifestCount() == 2,
                        helper, "the second manifestation must be the gate's second record");
            });

            // --- tick 200: the kill consumes everything it should --------------------------
            helper.runAfterDelay(200, () -> {
                ArbiterProxyEntity second = arbiterNear(level,
                        ArbiterGateData.get(level).getArenaCenter());
                GametestPlayers.check(second != null, helper,
                        "the second manifestation must raise the Arbiter again");
                second.setNoAi(true);
                BlockPos deathPos = second.blockPosition();
                second.hurt(second.damageSources().playerAttack(wielder), 10000.0f);

                ArbiterGateData gateNow = ArbiterGateData.get(level);
                GametestPlayers.check(gateNow.isDefeated(), helper,
                        "the first kill must consume the gate permanently");
                GametestPlayers.check(dropped(level, deathPos, ModItems.ARBITERS_FRAGMENT.get()) == 1
                                && dropped(level, deathPos, ModItems.MEMORY_OF_THE_FIRST.get()) == 1
                                && dropped(level, deathPos, ModItems.TRANSCENDENT_ESSENCE.get()) == 1,
                        helper, "the TRANSCENDENT trio must drop exactly once each");
                GametestPlayers.check(WorldMemoryData.get(level).hasEventOccurred("arbiter_victory"),
                        helper, "the victory must become world memory at the moment of death");
                GametestPlayers.check(MasteryManager.hasEarned(wielder, "threshold_stilled"),
                        helper, "the wielder must earn the encounter's Mastery");
            });

            // --- tick 380: the finale has sealed the Anchor, the gate is silent -------------
            helper.runAfterDelay(380, () -> {
                BlockPos secondCenter = ArbiterGateData.get(level).getArenaCenter();
                GametestPlayers.check(
                        level.getBlockState(secondCenter.above()).is(Blocks.CRYING_OBSIDIAN),
                        helper, "the Anchor must seal to crying obsidian in the final moment");
                GametestPlayers.check(!ArbiterBossHandler.manifest(wielder), helper,
                        "a third manifestation must be refused - the Arbiter's death is"
                                + " permanent in this world");
                GametestPlayers.remove(wielder);
                helper.succeed();
            });
        } finally {
            if (!scheduled[0]) {
                if (connected != null) GametestPlayers.remove(connected.player);
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // fixtures
    // ----------------------------------------------------------------------------------------------------

    /** The live Arbiter near a point, or null — the engine may move it, so every act re-finds it. */
    /**
     * The wielder's own sized blow, landing the proxy at {@code targetFraction} of its max health.
     *
     * <p>The world around a gametest plot is not neutral: the server spawns elemental monsters
     * whose attacks afflict players with their element, and a LIGHT-band affliction on the
     * wielder turns their melee into the alignment table's 2x against the Arbiter's Enemy-default
     * DARK — enough to one-shot a 400-health proxy and consume the one-per-world encounter
     * mid-journey (seen live: 220 sized damage arriving as 440). Clearing the wielder's elements
     * makes the blow NEUTRAL, which is the arithmetic this test means to read. Break
     * vulnerability cannot fire this early — the wielder is a fresh player and the Break needs
     * 160 ticks of in-combat perfect balance, later than every sized blow.
     */
    private static void sizedBlow(ArbiterProxyEntity proxy, ServerPlayer wielder, float targetFraction) {
        com.ember.duality.element.ElementAPI.clearElements(wielder);
        proxy.hurt(proxy.damageSources().playerAttack(wielder),
                proxy.getHealth() - proxy.getMaxHealth() * targetFraction);
    }

    private static ArbiterProxyEntity arbiterNear(ServerLevel level, BlockPos center) {
        List<ArbiterProxyEntity> found = level.getEntitiesOfClass(ArbiterProxyEntity.class,
                new net.minecraft.world.phys.AABB(center).inflate(48.0));
        return found.isEmpty() ? null : found.get(0);
    }

    /** The tracked phase's path ("reckoning"/"shattering"), or "" while untracked. */
    private static String phaseOf(ServerLevel level, UUID proxyId) {
        var ctx = BossManager.getContext(proxyId);
        return ctx == null || ctx.getPhase() == null ? "" : ctx.getPhase().getPath();
    }

    private static int crackedColumns(ServerLevel level, long[] ledger) {
        int cracked = 0;
        for (long packed : ledger) {
            if (level.getBlockState(BlockPos.of(packed))
                    .is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)) {
                cracked++;
            }
        }
        return cracked;
    }

    /** Ledger columns outside the phase-3 radius that still hold the placed platform. */
    private static int outerColumnsStanding(ServerLevel level, long[] ledger, BlockPos center) {
        int standing = 0;
        for (long packed : ledger) {
            BlockPos pos = BlockPos.of(packed);
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            if (dx * dx + dz * dz <= 14 * 14) continue;
            if (!level.getBlockState(pos).isAir()) standing++;
        }
        return standing;
    }

    private static int dropped(ServerLevel level, BlockPos near, Item item) {
        int count = 0;
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(near).inflate(16.0))) {
            ItemStack stack = drop.getItem();
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

}
