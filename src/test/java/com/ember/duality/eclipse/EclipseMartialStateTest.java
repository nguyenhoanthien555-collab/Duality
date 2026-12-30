package com.ember.duality.eclipse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure JUnit coverage for {@link EclipseMartialState} and {@link EclipseMartialClientState}
 * ("Nhật Nguyệt Kiếm Pháp" — Duality v3.0.0 Pillar 1).
 */
class EclipseMartialStateTest {

    @Test
    @DisplayName("4-hit combo cycles Khởi -> Thừa -> Chuyển -> Hợp, resets after 24t, and grants scaled Kiếm Ý")
    void fourHitComboAndQiGain() {
        EclipseMartialState state = new EclipseMartialState();

        // Without relic: 12%, 18%, 22%, 30% of 300 = 36, 54, 66, 90 (total 246)
        assertEquals(0, state.recordMeleeComboHit(100, false));
        assertEquals(1.00f, EclipseMartialState.comboMultiplier(0), 1e-6);
        assertEquals(36, state.qi());

        assertEquals(1, state.recordMeleeComboHit(115, false));
        assertEquals(1.10f, EclipseMartialState.comboMultiplier(1), 1e-6);
        assertEquals(90, state.qi());

        assertEquals(2, state.recordMeleeComboHit(139, false)); // exact 24t boundary stays in combo
        assertEquals(1.20f, EclipseMartialState.comboMultiplier(2), 1e-6);
        assertEquals(156, state.qi());

        assertEquals(3, state.recordMeleeComboHit(150, false));
        assertEquals(1.45f, EclipseMartialState.comboMultiplier(3), 1e-6);
        assertEquals(246, state.qi());
        assertEquals(2, EclipseMartialState.qiTiers(state.qi()));

        // Past 24t window resets cleanly back to step #0 (Khởi)
        assertEquals(0, state.recordMeleeComboHit(175, false));
        assertEquals(282, state.qi());

        // Relic adds +20% Kiếm Ý gain and clamps cleanly at MAX_QI = 300
        assertEquals(1, state.recordMeleeComboHit(185, true));
        assertEquals(300, state.qi());
        assertEquals(3, EclipseMartialState.qiTiers(state.qi()));
        assertEquals(Math.round(90 * 1.20f), EclipseMartialState.comboQiGain(3, true));
    }

    @Test
    @DisplayName("Kiếm Ý holds stable for 120t out of combat then decays -25 every 60t")
    void qiDecayScheduleAndSpend() {
        EclipseMartialState state = new EclipseMartialState();
        state.setQi(200);
        state.setLastCombatTick(10);
        state.setLastDecayTick(10);

        assertFalse(state.tickQiDecay(129));
        assertEquals(200, state.qi());

        // First decay at 10 + 120 = 130
        assertTrue(state.tickQiDecay(130));
        assertEquals(175, state.qi());

        // Holds during the 60t interval
        assertFalse(state.tickQiDecay(189));
        assertEquals(175, state.qi());

        // Second decay at 130 + 60 = 190
        assertTrue(state.tickQiDecay(190));
        assertEquals(150, state.qi());

        // Tier 2 empowerment spend (50 Qi)
        assertTrue(state.spendQi(EclipseMartialState.TIER2_EMPOWER_QI_COST));
        assertEquals(100, state.qi());
        assertFalse(state.spendQi(150));
        assertEquals(100, state.qi());
    }

    @Test
    @DisplayName("Hóa Kình parry opens 8t window, enforces 16t CD, and resets CD immediately on deflect")
    void parryCooldownResetAndRiposte() {
        EclipseMartialState state = new EclipseMartialState();

        assertTrue(state.tryOpenParry(50));
        assertTrue(state.isParryActive(50));
        assertTrue(state.isParryActive(58));
        assertFalse(state.isParryActive(59));

        // On cooldown until 50 + 16 = 66
        assertFalse(state.tryOpenParry(55));
        assertFalse(state.tryOpenParry(65));

        // Successful parry resets CD immediately to 0, grants +100 Qi, and opens 30t riposte
        state.onParrySuccess(55, false, false);
        assertEquals(0L, state.parryCooldownUntilTick());
        assertEquals(100, state.qi());
        assertTrue(state.isRiposteActive(85));
        assertFalse(state.isRiposteActive(86));
        assertTrue(state.consumeRiposte(60));
        assertFalse(state.consumeRiposte(61));

        // Can immediately parry again (critical for chaining dragon attacks)
        assertTrue(state.tryOpenParry(56));

        // Sonic Bisect grants +150 Qi (+1.5 tiers)
        state.onParrySuccess(57, true, false);
        assertEquals(250, state.qi());

        assertEquals(0.85f, EclipseMartialState.parryDamageNegation(1), 1e-6);
        assertEquals(0.85f, EclipseMartialState.parryDamageNegation(2), 1e-6);
        assertEquals(1.00f, EclipseMartialState.parryDamageNegation(3), 1e-6);
    }

    @Test
    @DisplayName("Perfect Timing window is exact 26..31t and charge tiers classify cleanly")
    void perfectTimingAndChargeTiers() {
        assertFalse(EclipseMartialState.isPerfectTiming(25));
        for (int t = 26; t <= 31; t++) {
            assertTrue(EclipseMartialState.isPerfectTiming(t), "tick " + t + " should be Perfect Timing");
        }
        assertFalse(EclipseMartialState.isPerfectTiming(32));

        assertEquals(EclipseMartialState.TIER_PARRY, EclipseMartialState.resolveReleaseTier(6, 6));
        assertEquals(EclipseMartialState.TIER_1_DASH, EclipseMartialState.resolveReleaseTier(7, 8));
        assertEquals(EclipseMartialState.TIER_1_DASH, EclipseMartialState.resolveReleaseTier(15, 16));
        assertEquals(EclipseMartialState.TIER_2_WAVE, EclipseMartialState.resolveReleaseTier(17, 17));
        assertEquals(EclipseMartialState.TIER_2_WAVE, EclipseMartialState.resolveReleaseTier(24, 25));
        // Entering Perfect Timing (26t) always routes to Tier 3 Finisher
        assertEquals(EclipseMartialState.TIER_3_FINISHER, EclipseMartialState.resolveReleaseTier(22, 26));
        assertEquals(EclipseMartialState.TIER_3_FINISHER, EclipseMartialState.resolveReleaseTier(28, 31));
        assertEquals(EclipseMartialState.TIER_3_FINISHER, EclipseMartialState.resolveReleaseTier(40, 40));
    }

    @Test
    @DisplayName("Thân Pháp Đổi Thế toggles stance, grants Hòa Khí (+20% charge speed, -0.8s dash CD), and dual-tone visual")
    void harmonyAndStanceSwapDash() {
        EclipseMartialState state = new EclipseMartialState();
        assertEquals(EclipseMartialState.STANCE_SOLAR, state.stance());

        assertTrue(state.tryStanceSwapDash(200, 1));
        assertEquals(EclipseMartialState.STANCE_LUNAR, state.stance());
        assertTrue(state.isDashIFramesActive(204));
        assertFalse(state.isDashIFramesActive(205));
        assertTrue(state.isHarmonyActive(270));
        assertFalse(state.isHarmonyActive(271));

        // Base dash CD is 50t; cannot swap again during CD
        assertFalse(state.tryStanceSwapDash(249, 1));
        assertTrue(state.tryStanceSwapDash(250, 1));
        assertEquals(EclipseMartialState.STANCE_SOLAR, state.stance());

        // Stage III dash CD is 36t, reduced by 16t (0.8s) under Hòa Khí => 20t
        assertEquals(50, EclipseMartialState.dashCooldown(1, false));
        assertEquals(34, EclipseMartialState.dashCooldown(1, true));
        assertEquals(36, EclipseMartialState.dashCooldown(3, false));
        assertEquals(20, EclipseMartialState.dashCooldown(3, true));

        // Charge speed scaling: +20% Hòa Khí, +15% relic
        assertEquals(20, EclipseMartialState.effectiveChargeTicks(20, false, false));
        assertEquals(24, EclipseMartialState.effectiveChargeTicks(20, true, false));
        assertEquals(23, EclipseMartialState.effectiveChargeTicks(20, false, true));
        assertEquals(27, EclipseMartialState.effectiveChargeTicks(20, true, true));

        // Visual state adapts cleanly
        assertEquals(EclipseVisualState.SOLAR, EclipseMartialState.visualStateForStance(EclipseMartialState.STANCE_SOLAR, false, 2));
        assertEquals(EclipseVisualState.LUNAR, EclipseMartialState.visualStateForStance(EclipseMartialState.STANCE_LUNAR, false, 2));
        assertEquals(EclipseVisualState.BALANCED, EclipseMartialState.visualStateForStance(EclipseMartialState.STANCE_LUNAR, true, 3));
    }

    @Test
    @DisplayName("Stage I / II Solar / II Lunar / III Absolute stats, pierce, unbreakable, and finisher damage match Pillar 1")
    void stageStatsAndFinisherMath() {
        var s1 = EclipseMartialState.statsFor(1, false, false);
        assertEquals(10.0, s1.attackDamage(), 1e-9);
        assertEquals(1.80, s1.attackSpeed(), 1e-9);
        assertEquals(0.50, s1.reachBonus(), 1e-9);
        assertEquals(0.15f, s1.armorPierce(), 1e-6);
        assertEquals(2031, s1.maxDurability());
        assertFalse(s1.unbreakable());

        var s2Solar = EclipseMartialState.statsFor(2, true, false);
        assertEquals(12.0, s2Solar.attackDamage(), 1e-9);
        assertEquals(1.90, s2Solar.attackSpeed(), 1e-9);
        assertEquals(0.75, s2Solar.reachBonus(), 1e-9);
        assertEquals(0.20f, s2Solar.armorPierce(), 1e-6);
        assertEquals(2500, s2Solar.maxDurability());
        assertFalse(s2Solar.unbreakable());

        var s2Lunar = EclipseMartialState.statsFor(2, false, true);
        assertEquals(12.0, s2Lunar.attackDamage(), 1e-9);
        assertEquals(1.95, s2Lunar.attackSpeed(), 1e-9);
        assertEquals(0.50, s2Lunar.reachBonus(), 1e-9);
        assertEquals(0.30f, s2Lunar.armorPierce(), 1e-6);
        assertEquals(2500, s2Lunar.maxDurability());
        assertFalse(s2Lunar.unbreakable());

        var s3 = EclipseMartialState.statsFor(3, true, true);
        assertEquals(14.0, s3.attackDamage(), 1e-9);
        assertEquals(2.00, s3.attackSpeed(), 1e-9);
        assertEquals(1.00, s3.reachBonus(), 1e-9);
        assertEquals(0.35f, s3.armorPierce(), 1e-6);
        assertEquals(0.15f, s3.critChance(), 1e-6);
        assertEquals(0, s3.maxDurability());
        assertTrue(s3.unbreakable());

        // Finisher damage math
        assertEquals(38.0f, EclipseMartialState.computeFinisherDamage(1, false, false, false, false), 1e-4);
        assertEquals(50.4f, EclipseMartialState.computeFinisherDamage(2, true, false, false, false), 1e-4);
        assertEquals(54.0f, EclipseMartialState.computeFinisherDamage(2, false, true, false, false), 1e-4);
        assertEquals(72.8f, EclipseMartialState.computeFinisherDamage(3, true, true, false, false), 1e-4);
        assertEquals(72.8f * 1.35f * 1.25f,
                EclipseMartialState.computeFinisherDamage(3, true, true, true, true), 1e-3);

        // Cooldowns
        assertEquals(70, EclipseMartialState.tier3Cooldown(1));
        assertEquals(70, EclipseMartialState.tier3Cooldown(2));
        assertEquals(56, EclipseMartialState.tier3Cooldown(3));

        // Lunar lifesteal cap
        assertEquals(2.0f, EclipseMartialState.computeLunarLifesteal(20.0f, false), 1e-5);
        assertEquals(8.0f, EclipseMartialState.computeLunarLifesteal(100.0f, true), 1e-5);
    }

    @Test
    @DisplayName("Anti-Warden Dragon poise math, Sculk Resonance, Aegis anti-one-shot, and client mirror")
    void wardenDragonPoiseAndAegisSave() {
        assertEquals(40.0f, EclipseMartialState.computeFinisherPoise(false), 1e-6);
        assertEquals(60.0f, EclipseMartialState.computeFinisherPoise(true), 1e-6);
        assertEquals(45.0f, EclipseMartialState.POISE_SONIC_BISECT, 1e-6);
        assertEquals(28.0f, EclipseMartialState.POISE_PARRY, 1e-6);
        assertEquals(18.0f, EclipseMartialState.POISE_COMBO_4, 1e-6);
        assertEquals(24.0f, EclipseMartialState.POISE_TIER2_WAVE, 1e-6);

        // Sculk Resonance grants +105 Qi and 100t Sát Long
        EclipseMartialState state = new EclipseMartialState();
        state.grantSculkResonance(50, false);
        assertEquals(105, state.qi());
        assertTrue(state.isDragonSlayerActive(150));
        assertFalse(state.isDragonSlayerActive(151));

        // Aegis save triggers only on Stage III, off CD, when lethal or heavy hit below 35% HP
        assertFalse(EclipseMartialState.triggersAegisSave(2, 5.0f, 20.0f, 10.0f, 100, 0));
        assertTrue(EclipseMartialState.triggersAegisSave(3, 5.0f, 20.0f, 10.0f, 100, 0));
        assertTrue(EclipseMartialState.triggersAegisSave(3, 6.0f, 20.0f, 5.0f, 100, 0));
        assertFalse(EclipseMartialState.triggersAegisSave(3, 18.0f, 20.0f, 5.0f, 100, 0));
        assertFalse(EclipseMartialState.triggersAegisSave(3, 5.0f, 20.0f, 10.0f, 100, 200));
        state.onAegisSaveTriggered(100);
        assertEquals(1000L, state.aegisSaveCooldownUntilTick());
        assertEquals(EclipseMartialState.MAX_QI, state.qi());

        // Client mirror clamp & clear
        EclipseMartialClientState.update(999, EclipseMartialState.STANCE_LUNAR, 9, true, true, 28);
        assertEquals(300, EclipseMartialClientState.qi());
        assertEquals(EclipseMartialState.STANCE_LUNAR, EclipseMartialClientState.stance());
        assertEquals(3, EclipseMartialClientState.comboStep());
        assertTrue(EclipseMartialClientState.harmonyActive());
        assertTrue(EclipseMartialClientState.dragonSlayerActive());
        assertEquals(28, EclipseMartialClientState.chargeTicks());

        EclipseMartialClientState.clear();
        assertEquals(0, EclipseMartialClientState.qi());
        assertEquals(EclipseMartialState.STANCE_SOLAR, EclipseMartialClientState.stance());
        assertFalse(EclipseMartialClientState.harmonyActive());
        assertFalse(EclipseMartialClientState.dragonSlayerActive());
    }

    @Test
    @DisplayName("Neon audit regression: Eclipse skill hits cannot re-enter melee onAttack")
    void eclipseSkillReentrancyGuarded() throws Exception {
        String item = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/ember/duality/item/EclipseBladeItem.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        String events = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/ember/duality/item/EclipseBladeEvents.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(item.contains("IN_MARTIAL_SKILL"), "EclipseBladeItem must guard skill damage with ThreadLocal");
        assertTrue(item.contains("runInMartialSkill(() ->"), "dealSplitSkillDamage must execute inside runInMartialSkill");
        assertTrue(item.contains("DualityDamageTypes.through(e, physSource, physPart)"),
                "physical split must route through DualityDamageTypes.through");
        assertTrue(events.contains("if (EclipseBladeItem.isInMartialSkill()) return;"),
                "onAttack must skip martial skill re-entrancy");
        assertTrue(events.contains("if (!event.getSource().is(DamageTypes.PLAYER_ATTACK)) return;"),
                "onAttack must filter strictly to PLAYER_ATTACK");
        assertTrue(events.contains("onPlayerRespawn"),
                "EclipseBladeEvents must sync martial state on respawn");
    }
}
