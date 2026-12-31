package com.ember.duality.progression;

import com.ember.duality.element.skill.controller.PlayerSkillState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerMilestoneBonusesTest {

    private static final List<String> ALL_SIX_MILESTONES = List.of(
            "first_legendary_kill",
            "first_wither_kill",
            "first_dragon_kill",
            "first_warden_kill",
            "first_solariel_kill",
            "first_warden_dragon_kill"
    );

    @Test
    @DisplayName("Zero state: null, empty collection, and fresh progression data yield BonusProfile.ZERO")
    void zeroState() {
        assertEquals(PlayerMilestoneBonuses.BonusProfile.ZERO,
                PlayerMilestoneBonuses.computeBonuses((List<String>) null));
        assertEquals(PlayerMilestoneBonuses.BonusProfile.ZERO,
                PlayerMilestoneBonuses.computeBonuses(Collections.emptyList()));
        assertEquals(PlayerMilestoneBonuses.BonusProfile.ZERO,
                PlayerMilestoneBonuses.computeBonuses((PlayerProgressionData) null));
        assertEquals(PlayerMilestoneBonuses.BonusProfile.ZERO,
                PlayerMilestoneBonuses.computeBonuses(new PlayerProgressionData()));
        assertTrue(PlayerMilestoneBonuses.BonusProfile.ZERO.isEmpty());
    }

    @Test
    @DisplayName("Each individual Soul Resonance milestone grants its exact HP, Mana, and All-Damage bonus")
    void individualMilestones() {
        assertProfile(PlayerMilestoneBonuses.computeBonuses(List.of("first_legendary_kill")),
                2.0, 10.0, 0.02);
        assertProfile(PlayerMilestoneBonuses.computeBonuses(List.of("first_wither_kill")),
                2.0, 15.0, 0.03);
        assertProfile(PlayerMilestoneBonuses.computeBonuses(List.of("first_dragon_kill")),
                2.0, 15.0, 0.03);
        assertProfile(PlayerMilestoneBonuses.computeBonuses(List.of("first_warden_kill")),
                2.0, 20.0, 0.04);
        assertProfile(PlayerMilestoneBonuses.computeBonuses(List.of("first_solariel_kill")),
                2.0, 20.0, 0.05);
        assertProfile(PlayerMilestoneBonuses.computeBonuses(List.of("first_warden_dragon_kill")),
                2.0, 20.0, 0.05);

        for (String id : ALL_SIX_MILESTONES) {
            assertTrue(PlayerMilestoneBonuses.isSoulResonanceMilestone(id));
            assertFalse(PlayerMilestoneBonuses.bonusForMilestone(id).isEmpty());
        }
    }

    @Test
    @DisplayName("All six milestones cumulatively grant +12.0 HP, +100.0 Mana, and +22% all damage")
    void cumulativeMaximum() {
        PlayerMilestoneBonuses.BonusProfile max = PlayerMilestoneBonuses.computeBonuses(ALL_SIX_MILESTONES);
        assertProfile(max, 12.0, 100.0, 0.22);

        // Also validate via PlayerProgressionData overload
        PlayerProgressionData data = new PlayerProgressionData();
        ALL_SIX_MILESTONES.forEach(data::addMilestone);
        assertProfile(PlayerMilestoneBonuses.computeBonuses(data), 12.0, 100.0, 0.22);
    }

    @Test
    @DisplayName("Duplicate milestone entries are deduplicated idempotently")
    void duplicateIdempotency() {
        List<String> duplicated = List.of(
                "first_wither_kill", "first_wither_kill",
                "first_solariel_kill", "first_solariel_kill", "first_solariel_kill"
        );
        assertProfile(PlayerMilestoneBonuses.computeBonuses(duplicated), 4.0, 35.0, 0.08);
    }

    @Test
    @DisplayName("Unrelated milestones and null elements are ignored cleanly")
    void unrelatedMilestonesIgnored() {
        List<String> mixed = Arrays.asList(
                "first_boss_defeat",
                "first_artifact",
                "first_relic",
                "artifact_collector",
                "unknown_future_milestone",
                null,
                "first_dragon_kill"
        );
        assertProfile(PlayerMilestoneBonuses.computeBonuses(mixed), 2.0, 15.0, 0.03);
        assertFalse(PlayerMilestoneBonuses.isSoulResonanceMilestone("first_boss_defeat"));
        assertFalse(PlayerMilestoneBonuses.isSoulResonanceMilestone(null));
        assertEquals(PlayerMilestoneBonuses.BonusProfile.ZERO,
                PlayerMilestoneBonuses.bonusForMilestone("first_boss_defeat"));
    }

    @Test
    @DisplayName("Milestone Max Health UUID is non-null, stable, and distinct from armor modifier UUIDs")
    void stableDistinctUuid() {
        assertNotNull(PlayerMilestoneBonuses.MILESTONE_MAX_HEALTH_ID);
        assertEquals(UUID.fromString("d0a11751-a121-4000-8000-000000000004"),
                PlayerMilestoneBonuses.MILESTONE_MAX_HEALTH_ID);
        assertNotEquals(UUID.fromString("d0a11751-a121-4000-8000-000000000003"),
                PlayerMilestoneBonuses.MILESTONE_MAX_HEALTH_ID);
    }

    @Test
    @DisplayName("PlayerSkillState single-authority recomputeMaxMana preserves base + curio flat + milestone + % bonus")
    void skillStatePreservesMilestoneMaxMana() {
        PlayerSkillState state = new PlayerSkillState();
        assertEquals(160.0, state.getMaxMana(), 1e-9);
        assertEquals(0.275, state.getManaRegenPerTick(), 1e-9);

        // Unlocking all 6 Soul Resonance milestones adds +100.0 max mana -> 260.0
        state.setMilestoneMaxManaBonus(100.0);
        assertEquals(260.0, state.getMaxMana(), 1e-9);

        // Equipping curio flat +40 and +10% multiplier -> (160 + 40 + 100) * 1.10 = 330.0
        state.setFlatMaxManaBonus(40.0);
        state.setMaxManaMultiplierBonus(0.10);
        state.recomputeMaxMana();
        assertEquals(330.0, state.getMaxMana(), 1e-9);

        // Unequipping curio resets curio bonuses to 0 while keeping milestone +100.0 -> 260.0
        state.setFlatMaxManaBonus(0.0);
        state.setMaxManaMultiplierBonus(0.0);
        state.recomputeMaxMana();
        assertEquals(260.0, state.getMaxMana(), 1e-9);
    }

    @Test
    @DisplayName("Set fast-path and zero-alloc computeDamageBonus match Collection computeBonuses")
    void setFastPathAndDamageBonusParity() {
        Set<String> set = new LinkedHashSet<>(ALL_SIX_MILESTONES);
        PlayerMilestoneBonuses.BonusProfile fromList = PlayerMilestoneBonuses.computeBonuses(ALL_SIX_MILESTONES);
        PlayerMilestoneBonuses.BonusProfile fromSet = PlayerMilestoneBonuses.computeBonuses(set);
        assertEquals(fromList, fromSet);

        PlayerProgressionData data = new PlayerProgressionData();
        assertEquals(0.0, PlayerMilestoneBonuses.computeDamageBonus(null), 1e-9);
        assertEquals(0.0, PlayerMilestoneBonuses.computeDamageBonus(data), 1e-9);
        ALL_SIX_MILESTONES.forEach(data::addMilestone);
        assertEquals(fromList.allDamageBonus(), PlayerMilestoneBonuses.computeDamageBonus(data), 1e-9);
    }

    @Test
    @DisplayName("Login saved-health restore clamps cleanly to synced maxHealth and rejects invalid values")
    void loginSavedHealthRestoreClamping() {
        assertEquals(46.0f, PlayerMilestoneBonuses.resolveRestoredHealth(46.0f, 46.0f), 1e-6f);
        assertEquals(32.0f, PlayerMilestoneBonuses.resolveRestoredHealth(46.0f, 32.0f), 1e-6f);
        assertEquals(10.0f, PlayerMilestoneBonuses.resolveRestoredHealth(10.0f, 46.0f), 1e-6f);
        assertEquals(-1.0f, PlayerMilestoneBonuses.resolveRestoredHealth(0.0f, 46.0f), 1e-6f);
        assertEquals(-1.0f, PlayerMilestoneBonuses.resolveRestoredHealth(-5.0f, 46.0f), 1e-6f);
        assertEquals(-1.0f, PlayerMilestoneBonuses.resolveRestoredHealth(Float.NaN, 46.0f), 1e-6f);
        assertEquals(-1.0f, PlayerMilestoneBonuses.resolveRestoredHealth(Float.POSITIVE_INFINITY, 46.0f), 1e-6f);
    }

    private static void assertProfile(PlayerMilestoneBonuses.BonusProfile actual,
                                      double expectedHp, double expectedMana, double expectedDmg) {
        assertEquals(expectedHp, actual.maxHealthBonus(), 1e-9, "maxHealthBonus mismatch");
        assertEquals(expectedMana, actual.maxManaBonus(), 1e-9, "maxManaBonus mismatch");
        assertEquals(expectedDmg, actual.allDamageBonus(), 1e-9, "allDamageBonus mismatch");
    }
}
