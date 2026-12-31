package com.ember.duality.eclipse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit coverage for {@link EclipseMartialState} and {@link EclipseMartialClientState}
 * (v3.1.0 streamlined 2-button Sword-Qi Eclipse Blade).
 */
class EclipseMartialStateTest {

    @Test
    @DisplayName("4-hit combo cycles Khởi -> Thừa -> Chuyển -> Hợp, grants +100 Qi (= 1 stack) per cycle")
    void fourHitComboAndQiGain() {
        EclipseMartialState state = new EclipseMartialState();

        assertEquals(0, state.recordMeleeComboHit(100, false));
        assertEquals(1.00f, EclipseMartialState.comboMultiplier(0), 1e-6);
        assertEquals(20, state.qi());

        assertEquals(1, state.recordMeleeComboHit(115, false));
        assertEquals(1.10f, EclipseMartialState.comboMultiplier(1), 1e-6);
        assertEquals(44, state.qi());

        assertEquals(2, state.recordMeleeComboHit(139, false)); // exact 24t boundary stays in combo
        assertEquals(1.22f, EclipseMartialState.comboMultiplier(2), 1e-6);
        assertEquals(70, state.qi());

        assertEquals(3, state.recordMeleeComboHit(150, false));
        assertEquals(1.45f, EclipseMartialState.comboMultiplier(3), 1e-6);
        assertEquals(100, state.qi());
        assertEquals(1, EclipseMartialState.qiTiers(state.qi()));

        // Past 24t window resets cleanly back to step #0
        assertEquals(0, state.recordMeleeComboHit(175, false));
        assertEquals(120, state.qi());

        // Relic adds +15% LMB Qi gain
        assertEquals(Math.round(30 * 1.15f), EclipseMartialState.comboQiGain(3, true));
    }

    @Test
    @DisplayName("Kiếm Ý holds stable for 160t out of combat then decays -25 every 60t")
    void qiDecaySchedule() {
        EclipseMartialState state = new EclipseMartialState();
        state.setQi(200);
        state.setLastCombatTick(10);
        state.setLastDecayTick(10);

        assertFalse(state.tickQiDecay(169));
        assertEquals(200, state.qi());

        assertTrue(state.tickQiDecay(170));
        assertEquals(175, state.qi());

        assertFalse(state.tickQiDecay(229));
        assertEquals(175, state.qi());

        assertTrue(state.tickQiDecay(230));
        assertEquals(150, state.qi());
    }

    @Test
    @DisplayName("Stage I / II Solar / II Lunar / III Absolute stats, crit, pierce, unbreakable, and Sword-Qi damage match Wave 2 rebalance")
    void stageStatsAndSwordQiDamage() {
        var s1 = EclipseMartialState.statsFor(1, false, false);
        assertEquals(11.5, s1.attackDamage(), 1e-9);
        assertEquals(0.15f, s1.armorPierce(), 1e-6);
        assertEquals(0.05f, s1.critChance(), 1e-6);
        assertEquals(2031, s1.maxDurability());
        assertFalse(s1.unbreakable());

        var s2Solar = EclipseMartialState.statsFor(2, true, false);
        assertEquals(14.0, s2Solar.attackDamage(), 1e-9);
        assertEquals(0.20f, s2Solar.armorPierce(), 1e-6);
        assertEquals(0.10f, s2Solar.critChance(), 1e-6);
        assertEquals(2500, s2Solar.maxDurability());

        var s2Lunar = EclipseMartialState.statsFor(2, false, true);
        assertEquals(14.0, s2Lunar.attackDamage(), 1e-9);
        assertEquals(0.30f, s2Lunar.armorPierce(), 1e-6);
        assertEquals(0.10f, s2Lunar.critChance(), 1e-6);

        var s3 = EclipseMartialState.statsFor(3, true, true);
        assertEquals(16.5, s3.attackDamage(), 1e-9);
        assertEquals(0.35f, s3.armorPierce(), 1e-6);
        assertEquals(0.20f, s3.critChance(), 1e-6);
        assertEquals(0.20f, EclipseMartialState.ABSOLUTE_CRIT_CHANCE, 1e-6);
        assertTrue(s3.unbreakable());

        assertEquals(18.4f, EclipseMartialState.computeSwordQiBaseDamage(1, false, false, 1), 1e-4f);
        assertEquals(33.925f, EclipseMartialState.computeSwordQiBaseDamage(1, false, false, 2), 1e-4f);
        assertEquals(60.95f, EclipseMartialState.computeSwordQiBaseDamage(1, false, false, 3), 1e-4f);
        assertEquals(87.45f, EclipseMartialState.computeSwordQiBaseDamage(3, true, true, 3), 1e-4f);

        assertEquals(4.0f, EclipseMartialState.computeSolarTier3Heal(1), 1e-5f);
        assertEquals(8.0f, EclipseMartialState.computeSolarTier3Heal(10), 1e-5f);
        assertEquals(2.0f, EclipseMartialState.computeLunarLifesteal(20.0f, false), 1e-5f);
        assertEquals(8.0f, EclipseMartialState.computeLunarLifesteal(100.0f, true), 1e-5f);
    }

    @Test
    @DisplayName("Cooldown tracking, Sculk Resonance, Aegis save, and client mirror work cleanly")
    void cooldownSculkAegisAndClientMirror() {
        EclipseMartialState state = new EclipseMartialState();
        state.startCooldown(100, 3, 1);
        assertTrue(state.isOnCooldown(100));
        assertEquals(120, state.cooldownRemainingTicks(100));
        assertFalse(state.isOnCooldown(220));

        state.grantSculkResonance(50, false);
        assertEquals(100, state.qi());
        assertTrue(state.isDragonSlayerActive(150));
        assertFalse(state.isDragonSlayerActive(151));

        assertFalse(EclipseMartialState.triggersAegisSave(2, 5.0f, 20.0f, 10.0f, 100, 0));
        assertTrue(EclipseMartialState.triggersAegisSave(3, 5.0f, 20.0f, 10.0f, 100, 0));
        state.onAegisSaveTriggered(100);
        assertEquals(1000L, state.aegisSaveCooldownUntilTick());
        assertEquals(EclipseMartialState.MAX_QI, state.qi());

        EclipseMartialClientState.update(999, 9, 5, 140, 40, 120, true);
        assertEquals(300, EclipseMartialClientState.qi());
        assertEquals(3, EclipseMartialClientState.comboStep());
        assertEquals(3, EclipseMartialClientState.activeChargeTier());
        assertEquals(100, EclipseMartialClientState.chargeProgress());
        assertEquals(40, EclipseMartialClientState.cooldownRemainingTicks());
        assertEquals(120, EclipseMartialClientState.cooldownTotalTicks());
        assertTrue(EclipseMartialClientState.dragonSlayerActive());

        EclipseMartialClientState.clear();
        assertEquals(0, EclipseMartialClientState.qi());
        assertEquals(0, EclipseMartialClientState.cooldownRemainingTicks());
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
        assertTrue(item.contains("IN_MARTIAL_SKILL"));
        assertTrue(item.contains("runInMartialSkill(() ->"));
        assertTrue(item.contains("DualityDamageTypes.through(e, physSource, physPart)"));
        assertTrue(events.contains("if (EclipseBladeItem.isInMartialSkill()) return;"));
        assertTrue(events.contains("if (!event.getSource().is(DamageTypes.PLAYER_ATTACK)) return;"));
        assertTrue(events.contains("onPlayerRespawn"));
        assertTrue(events.contains("EclipseBladeItem.statsOf(stack).critChance()"),
                "Melee crit must roll Stage I/II/III critChance from StageStats rather than hardcoding Stage III");

        String swordQi = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/ember/duality/eclipse/EclipseSwordQiEntity.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(swordQi.contains(".critChance()"),
                "Sword Qi crit must roll Stage I/II/III critChance from StageStats rather than hardcoding Stage III");
    }
}
