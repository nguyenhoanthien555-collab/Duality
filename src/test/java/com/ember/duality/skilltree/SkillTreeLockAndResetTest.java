package com.ember.duality.skilltree;

import com.ember.duality.combat.dash.PhantomDashMechanics;
import com.ember.duality.skilltree.client.ClientSkillTreeState;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit coverage for the 12-Branch Committed Anime Skill Tree core contracts:
 * strict commitment lock, sequential progression, Reincarnation Seal 100% refund &amp; unlock,
 * Soul XP curve &amp; cap, deduplicated milestone bonuses, passive stat profiles, Heavenly Flash
 * dash progression, client mirror state, dedicated-server packet safety, and item assets/recipe.
 */
class SkillTreeLockAndResetTest {

    private static final double EPS = 1.0e-6;

    @AfterEach
    void resetClientMirror() {
        ClientSkillTreeState.clear();
    }

    @Test
    @DisplayName("All 12 AnimeBranchId entries match exact IDs, timings, colors, and lookup helpers")
    void allTwelveBranchesMatchContract() {
        AnimeBranchId[] all = AnimeBranchId.values();
        assertEquals(12, all.length, "Must define exactly 12 committed Anime branches");

        Set<String> seenIds = new HashSet<>();
        for (int i = 0; i < all.length; i++) {
            AnimeBranchId b = all[i];
            assertTrue(seenIds.add(b.id()), "Duplicate branch id: " + b.id());
            assertSame(b, AnimeBranchId.byId(b.id()));
            assertSame(b, AnimeBranchId.byOrdinalSafe(i));
            assertFalse(b.displayName().isBlank());
            assertFalse(b.pathTitle().isBlank());
            assertFalse(b.originLabel().isBlank());
            assertTrue(b.animDurationTicks() > b.climaxTick() && b.climaxTick() > 0);
            assertTrue(b.manaCost() > 0.0);
            assertTrue(b.cooldownTicks() > 0);
        }

        assertNull(AnimeBranchId.byId(null));
        assertNull(AnimeBranchId.byId(""));
        assertNull(AnimeBranchId.byId("nonexistent_branch"));
        assertNull(AnimeBranchId.byOrdinalSafe(-1));
        assertNull(AnimeBranchId.byOrdinalSafe(12));

        // Spot-check exact contract values
        assertEquals("black_flash", AnimeBranchId.BLACK_FLASH.id());
        assertEquals(0xFFD92646, AnimeBranchId.BLACK_FLASH.primaryRgb());
        assertEquals(32.0, AnimeBranchId.BLACK_FLASH.manaCost(), EPS);
        assertEquals(180, AnimeBranchId.BLACK_FLASH.cooldownTicks());

        assertEquals("hollow_collapse", AnimeBranchId.HOLLOW_COLLAPSE.id());
        assertEquals(40, AnimeBranchId.HOLLOW_COLLAPSE.animDurationTicks());
        assertEquals(27, AnimeBranchId.HOLLOW_COLLAPSE.climaxTick());
        assertEquals(70.0, AnimeBranchId.HOLLOW_COLLAPSE.manaCost(), EPS);

        assertEquals("sovereign_astral_avatar", AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR.id());
        assertEquals(360, AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR.cooldownTicks());
    }

    @Test
    @DisplayName("SkillTreeCatalog defines 6 sequential nodes per branch totaling 12..15 SP")
    void catalogHasSixNodesPerBranchAndBalancedTotalCost() {
        for (AnimeBranchId branch : AnimeBranchId.values()) {
            List<SkillTreeCatalog.SkillNodeDef> nodes = SkillTreeCatalog.nodesOf(branch);
            assertEquals(6, nodes.size(), "Branch " + branch + " must have exactly 6 nodes");

            int sum = 0;
            for (int i = 0; i < 6; i++) {
                SkillTreeCatalog.SkillNodeDef def = nodes.get(i);
                assertSame(def, SkillTreeCatalog.nodeOf(branch, i));
                assertEquals(i, def.index());
                assertFalse(def.title().isBlank());
                assertFalse(def.statSummary().isBlank());
                assertFalse(def.detail().isBlank());
                assertTrue(def.costSp() >= 1);
                assertEquals(i == 5, def.isCapstone(), "Only node index 5 may be a Capstone");
                sum += def.costSp();
            }

            assertEquals(sum, SkillTreeCatalog.totalCost(branch));
            assertTrue(sum >= 12 && sum <= 15,
                    "Total cost for " + branch + " must stay in [12, 15], was " + sum);
        }

        assertTrue(SkillTreeCatalog.nodesOf(null).isEmpty());
        assertNull(SkillTreeCatalog.nodeOf(AnimeBranchId.BLACK_FLASH, -1));
        assertNull(SkillTreeCatalog.nodeOf(AnimeBranchId.BLACK_FLASH, 6));
    }

    @Test
    @DisplayName("Unlocking Node 0 commits that branch and strictly locks all 11 other branches")
    void strictCommitmentLockAcrossAllTwelveBranches() {
        for (AnimeBranchId chosen : AnimeBranchId.values()) {
            PlayerSkillTreeData data = new PlayerSkillTreeData();
            data.grantBonusPoints(20, "test_seed");

            // Before commitment, no branch is locked
            for (AnimeBranchId b : AnimeBranchId.values()) {
                assertFalse(data.isBranchLocked(b));
            }

            // Unlock Node 0 -> commits branch
            assertTrue(data.unlockNode(chosen, 0));
            assertEquals(chosen.id(), data.getChosenBranchId());
            assertEquals(1, data.getUnlockedNodeCount());
            assertFalse(data.isBranchLocked(chosen));

            int pointsAfterCommit = data.getAvailablePoints();

            // Every other branch is strictly locked and rejects all unlock attempts
            for (AnimeBranchId other : AnimeBranchId.values()) {
                if (other == chosen) continue;
                assertTrue(data.isBranchLocked(other), other + " must be locked after choosing " + chosen);
                for (int idx = 0; idx < 6; idx++) {
                    assertFalse(data.canUnlockNode(other, idx));
                    assertFalse(data.unlockNode(other, idx));
                }
            }
            assertEquals(pointsAfterCommit, data.getAvailablePoints(),
                    "Failed unlock attempts on locked branches must never spend SP");
            assertEquals(chosen.id(), data.getChosenBranchId());
            assertEquals(1, data.getUnlockedNodeCount());
        }
    }

    @Test
    @DisplayName("Sequential enforcement and insufficient SP guards protect node ladder integrity")
    void sequentialEnforcementAndInsufficientSp() {
        PlayerSkillTreeData data = new PlayerSkillTreeData();
        // Starts with 1 starter SP
        assertEquals(PlayerSkillTreeData.STARTER_SKILL_POINTS, data.getAvailablePoints());
        assertEquals(PlayerSkillTreeData.STARTER_SKILL_POINTS, data.getTotalPointsEarned());

        // Cannot skip directly to Node 1..5 before Node 0
        for (int idx = 1; idx < 6; idx++) {
            assertFalse(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, idx));
        }
        assertEquals("", data.getChosenBranchId());

        // Unlock Node 0 (costs 1 SP -> 0 SP remaining)
        assertTrue(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, 0));
        assertEquals(0, data.getAvailablePoints());

        // Cannot re-unlock Node 0
        assertFalse(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, 0));

        // Cannot unlock Node 1 with 0 SP (needs 2 SP)
        assertFalse(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, 1));

        // Grant 1 SP (still short of 2 SP)
        data.grantBonusPoints(1, "partial_sp");
        assertEquals(1, data.getAvailablePoints());
        assertFalse(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, 1));

        // Grant 15 more SP, verify cannot skip Node 1 -> Node 2
        data.grantBonusPoints(15, "full_sp");
        assertFalse(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, 2));

        // Unlock Nodes 1..5 sequentially
        for (int idx = 1; idx < 6; idx++) {
            assertTrue(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, idx), "Should unlock node " + idx);
        }
        assertTrue(data.hasUnlockedCapstone());
        assertEquals(6, data.getUnlockedNodeCount());

        // Cannot unlock beyond Node 5
        assertFalse(data.unlockNode(AnimeBranchId.GETSUGA_ECLIPSE, 6));
    }

    @Test
    @DisplayName("Reincarnation Seal refunds 100% of earned SP, unlocks all 12 branches, and preserves XP/milestones")
    void reincarnationSealFullRefundAndSwitch() {
        PlayerSkillTreeData data = new PlayerSkillTreeData();
        data.grantBonusPoints(15, "boss_pack");
        data.addSoulXp(65); // partial Soul XP below next point threshold
        int totalBefore = data.getTotalPointsEarned();
        int xpBefore = data.getSoulXp();

        // Commit and unlock all 6 nodes on HOLLOW_COLLAPSE (spends 14 SP)
        for (int i = 0; i < 6; i++) {
            assertTrue(data.unlockNode(AnimeBranchId.HOLLOW_COLLAPSE, i));
        }
        data.setUltimateCooldownTicks(240);
        assertEquals(totalBefore - SkillTreeCatalog.totalCost(AnimeBranchId.HOLLOW_COLLAPSE),
                data.getAvailablePoints());
        assertTrue(data.hasUnlockedCapstone());
        assertTrue(data.isBranchLocked(AnimeBranchId.SOLAR_JUDGMENT));

        // Shatter Reincarnation Seal
        int refunded = data.resetWithReincarnationSeal();
        assertEquals(totalBefore, refunded);
        assertEquals(totalBefore, data.getAvailablePoints(), "Must refund 100% of totalPointsEarned");
        assertEquals(totalBefore, data.getTotalPointsEarned(), "Total earned SP must be preserved");
        assertEquals(xpBefore, data.getSoulXp(), "Partial Soul XP must be preserved");
        assertEquals("", data.getChosenBranchId(), "Branch lock must be cleared");
        assertEquals(0, data.getUnlockedNodeCount(), "Unlocked node count must reset to 0");
        assertEquals(0, data.getUltimateCooldownTicks(), "Capstone cooldown must clear");
        assertFalse(data.hasUnlockedCapstone());
        assertTrue(data.hasGrantedMilestone("boss_pack"), "Milestones must remain deduplicated after reset");

        // All 12 branches are unlocked again and player can commit to a different branch
        for (AnimeBranchId b : AnimeBranchId.values()) {
            assertFalse(data.isBranchLocked(b));
        }
        assertTrue(data.unlockNode(AnimeBranchId.SOLAR_JUDGMENT, 0));
        assertEquals(AnimeBranchId.SOLAR_JUDGMENT.id(), data.getChosenBranchId());
        assertTrue(data.isBranchLocked(AnimeBranchId.HOLLOW_COLLAPSE));
    }

    @Test
    @DisplayName("Soul XP curve scales cleanly (100 + total * 35) and caps at MAX_TOTAL_POINTS")
    void soulXpCurveAndCap() {
        PlayerSkillTreeData data = new PlayerSkillTreeData();
        // Starts at 1 total SP -> needs 100 + 1*35 = 135 XP
        assertEquals(135, data.getSoulXpToNextPoint());

        assertFalse(data.addSoulXp(0));
        assertFalse(data.addSoulXp(-50));
        assertFalse(data.addSoulXp(100));
        assertEquals(100, data.getSoulXp());
        assertEquals(1, data.getTotalPointsEarned());

        // Add 50 XP -> total 150 >= 135 -> +1 SP, 15 XP remainder
        assertTrue(data.addSoulXp(50));
        assertEquals(2, data.getTotalPointsEarned());
        assertEquals(2, data.getAvailablePoints());
        assertEquals(15, data.getSoulXp());
        assertEquals(100 + 2 * 35, data.getSoulXpToNextPoint());

        // Huge XP burst rolls over multiple SP and stops cleanly at MAX_TOTAL_POINTS (30)
        assertTrue(data.addSoulXp(100_000));
        assertEquals(PlayerSkillTreeData.MAX_TOTAL_POINTS, data.getTotalPointsEarned());
        assertEquals(PlayerSkillTreeData.MAX_TOTAL_POINTS, data.getAvailablePoints());
        assertEquals(0, data.getSoulXp());

        // Further XP beyond cap does nothing
        assertFalse(data.addSoulXp(500));
        assertEquals(PlayerSkillTreeData.MAX_TOTAL_POINTS, data.getTotalPointsEarned());
    }

    @Test
    @DisplayName("Bonus milestone SP grants are strictly deduplicated and survive resets")
    void bonusPointsDeduplicated() {
        PlayerSkillTreeData data = new PlayerSkillTreeData();
        int initial = data.getAvailablePoints();

        data.grantBonusPoints(2, "rarity_first_legendary");
        assertEquals(initial + 2, data.getAvailablePoints());
        assertEquals(initial + 2, data.getTotalPointsEarned());
        assertTrue(data.hasGrantedMilestone("rarity_first_legendary"));

        // Repeat with same key -> no-op
        data.grantBonusPoints(2, "rarity_first_legendary");
        assertEquals(initial + 2, data.getAvailablePoints());

        // Invalid keys / amounts -> no-op
        data.grantBonusPoints(0, "zero_key");
        data.grantBonusPoints(-3, "neg_key");
        data.grantBonusPoints(1, "");
        data.grantBonusPoints(1, null);
        assertEquals(initial + 2, data.getAvailablePoints());

        // Commit, reset, then try re-claiming same key -> still blocked!
        assertTrue(data.unlockNode(AnimeBranchId.BLACK_FLASH, 0));
        data.resetWithReincarnationSeal();
        data.grantBonusPoints(2, "rarity_first_legendary");
        assertEquals(initial + 2, data.getAvailablePoints());
    }

    @Test
    @DisplayName("SkillTreeStatEngine computes monotonic passive profiles and Heavenly Flash dash curve")
    void statEngineProfilesAndHeavenlyDashCurve() {
        assertEquals(SkillTreeStatEngine.BranchStatProfile.NONE,
                SkillTreeStatEngine.computeProfile(null, 5));
        assertEquals(SkillTreeStatEngine.BranchStatProfile.NONE,
                SkillTreeStatEngine.computeProfile(AnimeBranchId.BLACK_FLASH, 0));

        // Every branch grants real passive stats by Node 4 (unlockedNodeCount == 5)
        for (AnimeBranchId branch : AnimeBranchId.values()) {
            SkillTreeStatEngine.BranchStatProfile p = SkillTreeStatEngine.computeProfile(branch, 5);
            double totalMagnitude = p.attackDamageBonus()
                    + p.attackSpeedBonus()
                    + p.moveSpeedBonus()
                    + p.maxHealthBonus()
                    + p.knockbackResistBonus()
                    + (p.manaRegenMultiplier() - 1.0)
                    + p.maxManaBonus()
                    + (1.0 - p.skillCooldownMultiplier())
                    + p.spellPowerBonus()
                    + p.reactionDamageBonus()
                    + p.critBonus()
                    + p.armorPierceBonus();
            assertTrue(totalMagnitude > 0.0, "Branch " + branch + " must grant positive passive stats");
        }

        // Heavenly Flash progressive Phantom Dash curve (Nodes 0..5 -> 6.5 / 4.5 at Capstone)
        assertEquals(PhantomDashMechanics.DEFAULT_MAX_CHARGES, SkillTreeStatEngine.heavenlyMaxCharges(0));
        assertEquals(PhantomDashMechanics.DEFAULT_MAX_AIR_STEPS, SkillTreeStatEngine.heavenlyMaxAirSteps(0));
        assertEquals(1.0, SkillTreeStatEngine.heavenlyRangeMultiplier(0), EPS);
        assertEquals(1.0, SkillTreeStatEngine.heavenlyCooldownMultiplier(0), EPS);

        assertTrue(SkillTreeStatEngine.heavenlyRangeMultiplier(1) > 1.0);
        assertTrue(SkillTreeStatEngine.heavenlyCooldownMultiplier(2) < 1.0);
        assertEquals(2, SkillTreeStatEngine.heavenlyMaxAirSteps(4));
        assertEquals(2, SkillTreeStatEngine.heavenlyMaxCharges(5));

        // Capstone (unlockedNodes == 6) exact contract: 2 charges, 2 air-steps, 6.5 / 4.5 range
        assertEquals(2, SkillTreeStatEngine.heavenlyMaxCharges(6));
        assertEquals(2, SkillTreeStatEngine.heavenlyMaxAirSteps(6));
        assertEquals(6.5 / 4.5, SkillTreeStatEngine.heavenlyRangeMultiplier(6), EPS);
        assertEquals(0.75, SkillTreeStatEngine.heavenlyCooldownMultiplier(6), EPS);
    }

    @Test
    @DisplayName("ClientSkillTreeState mirrors sync state, lock queries, and capstone status")
    void clientSkillTreeStateApi() {
        ClientSkillTreeState.clear();
        assertEquals("", ClientSkillTreeState.getChosenBranchId());
        assertFalse(ClientSkillTreeState.hasUnlockedCapstone());
        assertEquals("", ClientSkillTreeState.getUnlockedCapstoneBranchId());

        ClientSkillTreeState.updateFromSync("chidori_raikiri", 2, 5, 10, 42, 450, 60, 220);
        assertEquals("chidori_raikiri", ClientSkillTreeState.getChosenBranchId());
        assertEquals(2, ClientSkillTreeState.getUnlockedNodeCount());
        assertEquals(5, ClientSkillTreeState.getAvailablePoints());
        assertEquals(10, ClientSkillTreeState.getTotalPointsEarned());
        assertEquals(42, ClientSkillTreeState.getSoulXp());
        assertEquals(450, ClientSkillTreeState.getSoulXpToNextPoint());
        assertEquals(60, ClientSkillTreeState.getUltimateCooldownTicks());
        assertEquals(220, ClientSkillTreeState.getUltimateMaxCooldownTicks());

        assertFalse(ClientSkillTreeState.isBranchLocked("chidori_raikiri"));
        assertTrue(ClientSkillTreeState.isBranchLocked("black_flash"));
        assertTrue(ClientSkillTreeState.isNodeUnlocked("chidori_raikiri", 0));
        assertTrue(ClientSkillTreeState.isNodeUnlocked("chidori_raikiri", 1));
        assertFalse(ClientSkillTreeState.isNodeUnlocked("chidori_raikiri", 2));
        assertTrue(ClientSkillTreeState.canUnlockNode("chidori_raikiri", 2));
        assertFalse(ClientSkillTreeState.canUnlockNode("chidori_raikiri", 3));
        assertFalse(ClientSkillTreeState.canUnlockNode("black_flash", 0));
        assertFalse(ClientSkillTreeState.hasUnlockedCapstone());

        // Sync Capstone unlocked with toggle/charging fields
        ClientSkillTreeState.updateFromSync("chidori_raikiri", 6, 1, 15, 0, 625, 0, 220, true, 1.85f);
        assertTrue(ClientSkillTreeState.hasUnlockedCapstone());
        assertEquals("chidori_raikiri", ClientSkillTreeState.getUnlockedCapstoneBranchId());
        assertTrue(ClientSkillTreeState.isToggleActive());
        assertTrue(ClientSkillTreeState.isCharging());
        assertEquals(1.85f, ClientSkillTreeState.getChargingPowerScale(), 1.0e-5f);

        ClientSkillTreeState.clear();
        assertEquals("", ClientSkillTreeState.getChosenBranchId());
        assertEquals(0, ClientSkillTreeState.getUnlockedNodeCount());
        assertFalse(ClientSkillTreeState.isToggleActive());
        assertFalse(ClientSkillTreeState.isCharging());
        assertEquals(0.0f, ClientSkillTreeState.getChargingPowerScale(), 1.0e-5f);
    }

    @Test
    @DisplayName("All 12 AnimeBranchId entries classify cleanly into 9 HOLD_CHARGE and 3 TOGGLE_DRAIN modes")
    void castModesAndToggleDrainRatesMatchContract() {
        int holdCount = 0;
        int toggleCount = 0;
        for (AnimeBranchId b : AnimeBranchId.values()) {
            assertNotNull(b.castMode());
            if (b.castMode() == AnimeBranchId.CastMode.HOLD_CHARGE) {
                holdCount++;
                assertEquals(0.0, b.drainManaPerSec(), EPS, b + " HOLD_CHARGE must have 0 drainManaPerSec");
            } else {
                toggleCount++;
                assertTrue(b.drainManaPerSec() > 0.0, b + " TOGGLE_DRAIN must have positive drainManaPerSec");
            }
        }
        assertEquals(9, holdCount, "Exactly 9 burst Capstones must be HOLD_CHARGE");
        assertEquals(3, toggleCount, "Exactly 3 continuous Capstones must be TOGGLE_DRAIN");

        assertEquals(AnimeBranchId.CastMode.TOGGLE_DRAIN, AnimeBranchId.SENBONZAKURA_BLOOM.castMode());
        assertEquals(15.0, AnimeBranchId.SENBONZAKURA_BLOOM.drainManaPerSec(), EPS);
        assertEquals(AnimeBranchId.CastMode.TOGGLE_DRAIN, AnimeBranchId.AZURE_LOTUS_DOMAIN.castMode());
        assertEquals(16.0, AnimeBranchId.AZURE_LOTUS_DOMAIN.drainManaPerSec(), EPS);
        assertEquals(AnimeBranchId.CastMode.TOGGLE_DRAIN, AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR.castMode());
        assertEquals(14.0, AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR.drainManaPerSec(), EPS);
    }

    @Test
    @DisplayName("Hold-V powerScale climbs monotonically from 1.0x to 2.4x and drain scales with maxMana")
    void holdChargePowerScaleAndDrainCurve() {
        assertEquals(1.0f, com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldPowerScale(0.0), 1.0e-5f);
        assertEquals(1.0f, com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldPowerScale(12.0), 1.0e-5f);

        float p50 = com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldPowerScale(50.0);
        float p120 = com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldPowerScale(120.0);
        float p250 = com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldPowerScale(250.0);

        assertTrue(p50 > 1.0f && p50 < p120, "powerScale must grow monotonically with manaSpent");
        assertTrue(p120 < p250);
        assertEquals(2.4f, p250, 1.0e-5f, "Full 220+ mana charge must cap cleanly at 2.4x");

        assertEquals(1.75, com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldDrainPerTick(100.0), EPS);
        assertEquals(2.2, com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.computeHoldDrainPerTick(200.0), EPS);
    }

    @Test
    @DisplayName("Skill Tree packets are dedicated-server safe with DistExecutor and zero client imports")
    void packetsAreDedicatedServerSafe() throws Exception {
        String s2c = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/S2CSyncSkillTreePacket.java"), StandardCharsets.UTF_8);
        String c2s = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/C2SSkillTreeActionPacket.java"), StandardCharsets.UTF_8);

        assertTrue(s2c.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"),
                "S2C sync packet must guard client update with DistExecutor");
        assertFalse(s2c.contains("import com.ember.duality.skilltree.client."),
                "S2C sync packet must not import client classes");
        assertFalse(s2c.contains("import net.minecraft.client."),
                "S2C sync packet must not import Minecraft client classes");
        assertFalse(c2s.contains("net.minecraft.client"),
                "C2S action packet must never reference client classes");
    }

    @Test
    @DisplayName("Reincarnation Seal recipe, model, and 32x32 texture exist and satisfy integrity rules")
    void reincarnationSealRecipeAndAssetsIntegrity() throws Exception {
        File recipe = new File("src/main/resources/data/duality/recipes/reincarnation_seal.json");
        File model = new File("src/main/resources/assets/duality/models/item/reincarnation_seal.json");
        File texture = new File("src/main/resources/assets/duality/textures/item/reincarnation_seal.png");

        assertTrue(recipe.exists(), "reincarnation_seal.json recipe must exist");
        assertTrue(model.exists(), "reincarnation_seal.json item model must exist");
        assertTrue(texture.exists() && texture.length() > 0, "reincarnation_seal.png texture must exist");

        try (FileReader reader = new FileReader(recipe, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject result = json.getAsJsonObject("result");
            assertEquals("duality:reincarnation_seal", result.get("item").getAsString());
            assertEquals(1, result.get("count").getAsInt());

            JsonObject key = json.getAsJsonObject("key");
            boolean hasDualityIngredient = false;
            for (String k : key.keySet()) {
                if (key.getAsJsonObject(k).get("item").getAsString().startsWith("duality:")) {
                    hasDualityIngredient = true;
                }
            }
            assertTrue(hasDualityIngredient, "Recipe must consume at least one Duality ingredient");
        }
    }

    @Test
    @DisplayName("Reincarnation Seal reset & node unlock clear transient capstone state and sync Max Mana immediately")
    void resetAndUnlockSyncTransientStateAndManaContract() throws Exception {
        String managerSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/SkillTreeManager.java"), StandardCharsets.UTF_8);
        String executorSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java"), StandardCharsets.UTF_8);

        // SkillTreeManager.resetPlayerTree contract
        int resetStart = managerSrc.indexOf("public static int resetPlayerTree(");
        int resetEnd = managerSrc.indexOf("public static boolean tryCastCapstone(", resetStart);
        assertTrue(resetStart > 0 && resetEnd > resetStart, "resetPlayerTree method must exist");
        String resetBody = managerSrc.substring(resetStart, resetEnd);
        assertTrue(resetBody.contains("AnimeCapstoneExecutor.clearPlayerTransientState(player)"),
                "resetPlayerTree must clear transient capstone state");
        assertTrue(resetBody.contains("setSkillTreeMaxManaBonus(0.0)"),
                "resetPlayerTree must immediately zero skillTreeMaxManaBonus");
        assertTrue(resetBody.contains("PlayerSkillController.syncToClient(player)"),
                "resetPlayerTree must immediately sync mana state to client");

        // SkillTreeManager.tryUnlockNode immediate Max Mana sync polish
        int unlockStart = managerSrc.indexOf("public static boolean tryUnlockNode(");
        int unlockEnd = managerSrc.indexOf("public static int resetPlayerTree(", unlockStart);
        assertTrue(unlockStart > 0 && unlockEnd > unlockStart, "tryUnlockNode method must exist");
        String unlockBody = managerSrc.substring(unlockStart, unlockEnd);
        assertTrue(unlockBody.contains("setSkillTreeMaxManaBonus(SkillTreeStatEngine.getMaxManaBonus(player))"),
                "tryUnlockNode must immediately apply skillTreeMaxManaBonus");
        assertTrue(unlockBody.contains("PlayerSkillController.syncToClient(player)"),
                "tryUnlockNode must immediately sync mana state to client");

        // AnimeCapstoneExecutor.clearPlayerTransientState contract
        int clearStart = executorSrc.indexOf("public static void clearPlayerTransientState(");
        int clearEnd = executorSrc.indexOf("private static void clearZoneModifier(", clearStart);
        assertTrue(clearStart > 0 && clearEnd > clearStart,
                "clearPlayerTransientState must be public static");
        String clearBody = executorSrc.substring(clearStart, clearEnd);
        assertTrue(clearBody.contains("ID_BLACK_FLASH") && clearBody.contains("ID_SOVEREIGN_ASTRAL_AVATAR"),
                "clearPlayerTransientState must clear auras for both black_flash and sovereign_astral_avatar");
        assertTrue(clearBody.contains("STAGE_AURA_SYNC") && clearBody.contains("0.0f"),
                "clearPlayerTransientState must broadcast STAGE_AURA_SYNC with 0.0f intensity");
    }
}
