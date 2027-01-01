package com.ember.duality.skilltree;

import com.ember.duality.skilltree.skill.ManaScalingFormula;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit contract test enforcing Wave 18 Anime Capstone rebalance:
 * steep AoE/DoT mana drain + capped duration + paused regen, uncapped max-mana scaling,
 * and long-CD high-burst Instant Capstones.
 */
class AnimeCapstoneBalanceTest {

    private static final double EPS = 1.0e-6;

    @Test
    @DisplayName("All 12 Anime branches match approved Wave 18 mana costs, cooldowns, and base drain rates")
    void branchTableMatchesApprovedRebalance() {
        assertBranch(AnimeBranchId.BLACK_FLASH, 50.0, 520, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.HEAVENLY_FLASH, 50.0, 480, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.HOLLOW_COLLAPSE, 110.0, 900, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.GETSUGA_ECLIPSE, 70.0, 600, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.SENBONZAKURA_BLOOM, 60.0, 440, 24.0, AnimeBranchId.CastMode.TOGGLE_DRAIN);
        assertBranch(AnimeBranchId.RASENSHURIKEN_SPIRAL, 95.0, 800, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.CHIDORI_RAIKIRI, 72.0, 560, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.SOLAR_JUDGMENT, 90.0, 760, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.CONQUEROR_WRATH, 88.0, 720, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.AZURE_LOTUS_DOMAIN, 70.0, 520, 26.0, AnimeBranchId.CastMode.TOGGLE_DRAIN);
        assertBranch(AnimeBranchId.EQUINOX_FURY_LOTUS, 110.0, 900, 0.0, AnimeBranchId.CastMode.INSTANT);
        assertBranch(AnimeBranchId.SOVEREIGN_ASTRAL_AVATAR, 65.0, 560, 20.0, AnimeBranchId.CastMode.TOGGLE_DRAIN);
    }

    @Test
    @DisplayName("ManaScalingFormula keeps maxMana scaling strictly uncapped")
    void scalingIsUncapped() {
        assertEquals(3.0, ManaScalingFormula.capScale(900.0), EPS);
        assertEquals(5.0, ManaScalingFormula.capScale(2500.0), EPS);
        assertEquals(3.0, ManaScalingFormula.dotCapScale(900.0), EPS);
        assertEquals(5.0, ManaScalingFormula.dotCapScale(2500.0), EPS);
    }

    @Test
    @DisplayName("Executor enforces Wave 18 toggle caps, ramp drain, and per-branch cooldowns")
    void executorToggleCapsAndRegenPause() throws Exception {
        String executorSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java"), StandardCharsets.UTF_8);
        String controllerSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/element/skill/controller/PlayerSkillController.java"), StandardCharsets.UTF_8);

        assertTrue(executorSrc.contains("SENBON_MAX_DURATION_TICKS = 140"), "Senbonzakura must cap at 7s (140t)");
        assertTrue(executorSrc.contains("AZURE_MAX_DURATION_TICKS = 160"), "Azure Lotus must cap at 8s (160t)");
        assertTrue(executorSrc.contains("SOVEREIGN_MAX_DURATION_TICKS = 200"), "Sovereign Avatar must cap at 10s (200t)");
        assertTrue(executorSrc.contains("SENBON_PCT_MAX_PER_SEC = 0.14"), "Senbonzakura drain must include 14% maxMana/s");
        assertTrue(executorSrc.contains("AZURE_PCT_MAX_PER_SEC = 0.15"), "Azure Lotus drain must include 15% maxMana/s");
        assertTrue(executorSrc.contains("SOVEREIGN_PCT_MAX_PER_SEC = 0.11"), "Sovereign Avatar drain must include 11% maxMana/s");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeToggleDrainPerTick"),
                "Executor must compute ramped per-tick drain via ManaScalingFormula");
        assertTrue(executorSrc.contains("branch.cooldownTicks()"),
                "Toggle deactivation must apply per-branch cooldown instead of flat 120t");
        assertTrue(controllerSrc.contains("AnimeCapstoneExecutor.isToggleActive"),
                "PlayerSkillController must pause natural mana regen while a toggle domain is active");
    }

    private static void assertBranch(AnimeBranchId branch, double manaCost, int cooldownTicks,
                                     double drainPerSec, AnimeBranchId.CastMode mode) {
        assertEquals(manaCost, branch.manaCost(), EPS, branch.id() + " manaCost");
        assertEquals(cooldownTicks, branch.cooldownTicks(), branch.id() + " cooldownTicks");
        assertEquals(drainPerSec, branch.drainManaPerSec(), EPS, branch.id() + " drainManaPerSec");
        assertEquals(mode, branch.castMode(), branch.id() + " castMode");
    }
}
