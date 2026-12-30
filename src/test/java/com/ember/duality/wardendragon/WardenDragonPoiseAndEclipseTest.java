package com.ember.duality.wardendragon;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Warden Dragon Sonic Poise, Resonance Shatter (WD_HIT_STAGGER), and Eclipse Anti-Boss API")
class WardenDragonPoiseAndEclipseTest {

    private static final float EPS = 1.0e-5F;

    @Test
    @DisplayName("Reaching 100 poise triggers WD_HIT_STAGGER (48t), resets poise to 0, and opens 90t Resonance Shatter (0.65F)")
    void poiseBreakTriggersStaggerAndNinetyTickShatter() {
        WardenDragonCombat combat = new WardenDragonCombat();
        WardenDragonPoise poise = new WardenDragonPoise();

        // Start a committed attack past CHARGE so normal hit reactions would be refused
        assertTrue(combat.beginAttack("WD_CLAW_L", WardenDragonAttack.CLAW_L.cooldownTicks()));
        for (int i = 0; i < 20; i++) {
            combat.tick();
        }
        assertFalse(combat.isInterruptible(), "attack is committed past CHARGE");
        assertFalse(combat.beginHitReaction("WD_HIT_LIGHT"), "ordinary hit reaction must not interrupt committed attack");

        // Build poise up to 95 without breaking
        assertFalse(poise.applyPoiseDamage(50.0F, combat));
        assertFalse(poise.applyPoiseDamage(45.0F, combat));
        assertEquals(95.0F, poise.poise(), EPS);
        assertFalse(poise.isShattered());
        assertEquals(0.30F, poise.resolveDamageMultiplier(combat.state(), false), EPS);

        // Push across 100 -> Resonance Shatter!
        assertTrue(poise.applyPoiseDamage(10.0F, combat), "crossing 100 poise must break");
        assertEquals(0.0F, poise.poise(), EPS, "poise resets to 0 on break");
        assertTrue(poise.isShattered());
        assertEquals(90, poise.shatterTicks(), "Resonance Shatter lasts 90 ticks (4.5s)");

        // Must interrupt active committed attack into WD_HIT_STAGGER (48 ticks)
        assertSame(WardenDragonState.HIT, combat.state());
        assertEquals("WD_HIT_STAGGER", combat.clipName());
        assertEquals(48, WardenDragonTimings.of("WD_HIT_STAGGER").lengthTicks());

        // Damage multiplier precedence during shatter
        assertEquals(0.65F, poise.resolveDamageMultiplier(WardenDragonState.HIT, false), EPS,
                "shattered outer armor takes 0.65F damage");
        assertEquals(0.90F, poise.resolveDamageMultiplier(WardenDragonState.ATTACKING, true), EPS,
                "Core Vent 0.90F remains higher than shatter");
        assertEquals(0.15F, poise.resolveDamageMultiplier(WardenDragonState.PHASE_TRANSITION, false), EPS,
                "PHASE_TRANSITION 0.15F MUST still win even while shattered");

        // After 90 ticks, shatter ends and outer armor returns to 0.30F
        for (int i = 0; i < 90; i++) {
            poise.tick();
        }
        assertFalse(poise.isShattered());
        assertEquals(0, poise.shatterTicks());
        assertEquals(0.30F, poise.resolveDamageMultiplier(WardenDragonState.IDLE, false), EPS);
    }

    @Test
    @DisplayName("Poise cannot build or break during PHASE_TRANSITION or DEAD, and decays slowly after 120 idle ticks")
    void poisePhaseTransitionImmunityAndIdleDecay() {
        WardenDragonCombat combat = new WardenDragonCombat();
        WardenDragonPoise poise = new WardenDragonPoise();

        // Phase transition refuses poise
        assertTrue(combat.beginPhaseTransition("WD_TERRITORIAL_ROAR"));
        assertSame(WardenDragonState.PHASE_TRANSITION, combat.state());
        assertFalse(poise.applyPoiseDamage(150.0F, combat));
        assertEquals(0.0F, poise.poise(), EPS);
        assertFalse(poise.isShattered());

        // Return to idle, accumulate 40 poise, wait 120 ticks -> no decay yet
        while (!combat.state().isLocomotion()) {
            combat.tick();
        }
        assertFalse(poise.applyPoiseDamage(40.0F, combat));
        for (int i = 0; i < 120; i++) {
            poise.tick();
        }
        assertEquals(40.0F, poise.poise(), EPS, "poise holds steady for 120 ticks after a hit");

        // Next 40 ticks decay slowly (0.25/tick -> -10 poise)
        for (int i = 0; i < 40; i++) {
            poise.tick();
        }
        assertEquals(30.0F, poise.poise(), EPS);
    }

    @Test
    @DisplayName("Sonic Roar impact window covers ticks 36..62 (primary 42 & secondary 56) and nothing else")
    void sonicRoarBisectImpactWindow() {
        WardenDragonCombat combat = new WardenDragonCombat();
        assertFalse(WardenDragonPoise.isSonicRoarImpactWindow(combat));

        assertTrue(combat.beginAttack("WD_SONIC_ROAR", WardenDragonAttack.SONIC_ROAR.cooldownTicks()));
        for (int tick = 0; tick < WardenDragonTimings.of("WD_SONIC_ROAR").lengthTicks(); tick++) {
            boolean expected = combat.state().isAttacking() && tick >= 36 && tick <= 62;
            assertEquals(expected, WardenDragonPoise.isSonicRoarImpactWindow(combat),
                    "mismatch at WD_SONIC_ROAR tick " + tick);
            combat.tick();
        }
    }

    @Test
    @DisplayName("WardenDragonEntity wires WD_HIT_STAGGER animation and all Eclipse Blade public API methods")
    void entitySourcePinsEclipseCombatApi() throws IOException {
        String source = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "wardendragon", "WardenDragonEntity.java"),
                StandardCharsets.UTF_8);

        assertTrue(source.contains("TRIGGER_HIT_STAGGER = \"hit_stagger\""));
        assertTrue(source.contains("CLIP_HIT_STAGGER = \"WD_HIT_STAGGER\""));
        assertTrue(source.contains(".triggerableAnim(TRIGGER_HIT_STAGGER, ANIM_HIT_STAGGER)"));
        assertTrue(source.contains("public boolean applySonicPoiseDamage(float amount, @Nullable Entity source)"));
        assertTrue(source.contains("public boolean isResonanceShattered()"));
        assertTrue(source.contains("public float getSonicPoise()"));
        assertTrue(source.contains("public int getResonanceShatterTicks()"));
        assertTrue(source.contains("public void interruptPendingFollowUp()"));
        assertTrue(source.contains("public boolean isSonicRoarImpactWindow()"));
        assertTrue(source.contains("public void onSonicRoarBisected(LivingEntity defender, float counterDamage)"));
        assertTrue(source.contains("else if (this.isResonanceShattered())"));
        assertTrue(source.contains("amount *= RESONANCE_SHATTER_DAMAGE_MULTIPLIER;"));
    }
}
