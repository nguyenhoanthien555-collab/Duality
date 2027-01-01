package com.ember.duality.element.monster;

import com.ember.duality.element.ElementalMonsterCapability;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The monster cooldown rule from §11: the player's cooldown times a configurable multiplier, which may never
 * reduce the base.
 *
 * <p>Only the arithmetic is asserted here. Setting a cooldown needs a live entity and goes through
 * {@code ElementSkillCooldownManager}, which is the existing store and is not duplicated.
 */
class MonsterCooldownScalingTest {

    /** The nine shipped Basic Charm cooldowns, in ticks. */
    private static final int[] SHIPPED_COOLDOWNS = {40, 30, 35, 80, 30, 60, 40, 45, 80};

    @Test
    @DisplayName("The default multiplier is 2.5 to prevent high-tier mob spell spam")
    void defaultMultiplierIsOnePointFive() {
        assertEquals(2.5f, ElementalMonsterCapability.DEFAULT_COOLDOWN_MULTIPLIER);
    }

    @Test
    @DisplayName("Each shipped cooldown respects ceil(base x multiplier) and the 160-tick non-spam floor")
    void shippedCooldownsScaleByOnePointFive() {
        for (int base : SHIPPED_COOLDOWNS) {
            int expected = Math.max(ElementalMonsterSpellcaster.MIN_MONSTER_COOLDOWN_TICKS,
                    (int) Math.ceil(base * 1.5));
            assertEquals(expected, ElementalMonsterSpellcaster.monsterCooldownTicks(base, 1.5f),
                    "base=" + base);
        }
        // Spot-checks against the actual shipped values under the strict 160-tick non-spam floor.
        assertEquals(160, ElementalMonsterSpellcaster.monsterCooldownTicks(40, 1.5f));   // fireball
        assertEquals(160, ElementalMonsterSpellcaster.monsterCooldownTicks(30, 1.5f));   // water_blade
        assertEquals(160, ElementalMonsterSpellcaster.monsterCooldownTicks(80, 1.5f));   // lightning_strike
        assertEquals(200, ElementalMonsterSpellcaster.monsterCooldownTicks(80, 2.5f));   // above floor
    }

    @Test
    @DisplayName("The multiplier can never reduce the base cooldown")
    void neverReducesBase() {
        float[] multipliers = {-10.0f, -1.0f, 0.0f, 0.01f, 0.5f, 0.999f, 1.0f, 1.0001f, 1.5f, 3.0f, 10.0f};
        for (int base : SHIPPED_COOLDOWNS) {
            for (float multiplier : multipliers) {
                int scaled = ElementalMonsterSpellcaster.monsterCooldownTicks(base, multiplier);
                assertTrue(scaled >= base,
                        "base=" + base + " multiplier=" + multiplier + " produced " + scaled);
            }
        }
    }

    @Test
    @DisplayName("A multiplier at or below 1.0 still enforces the strict non-spam floor")
    void unitMultiplierIsIdentity() {
        for (int base : SHIPPED_COOLDOWNS) {
            int expected = Math.max(base, ElementalMonsterSpellcaster.MIN_MONSTER_COOLDOWN_TICKS);
            assertEquals(expected, ElementalMonsterSpellcaster.monsterCooldownTicks(base, 1.0f));
            assertEquals(expected, ElementalMonsterSpellcaster.monsterCooldownTicks(base, 0.0f));
            assertEquals(expected, ElementalMonsterSpellcaster.monsterCooldownTicks(base, -4.0f));
        }
    }

    @Test
    @DisplayName("A fractional result rounds up above the floor, so it can never land below the base")
    void roundsUpNeverDown() {
        // Below the floor, small bases clamp to MIN_MONSTER_COOLDOWN_TICKS.
        assertEquals(ElementalMonsterSpellcaster.MIN_MONSTER_COOLDOWN_TICKS,
                ElementalMonsterSpellcaster.monsterCooldownTicks(1, 1.5f));
        // Above the floor, fractional results still round up (200 * 1.01 = 202.0 -> test 300 * 1.001 = 300.3 -> 301).
        assertEquals(301, ElementalMonsterSpellcaster.monsterCooldownTicks(300, 1.001f));
        assertEquals(221, ElementalMonsterSpellcaster.monsterCooldownTicks(200, 1.101f));
    }

    @Test
    @DisplayName("A non-positive base has no cooldown to scale")
    void nonPositiveBaseStaysZero() {
        assertEquals(0, ElementalMonsterSpellcaster.monsterCooldownTicks(0, 1.5f));
        assertEquals(0, ElementalMonsterSpellcaster.monsterCooldownTicks(-40, 1.5f));
    }

    @Test
    @DisplayName("Scaling is monotonic in the multiplier")
    void monotonicInMultiplier() {
        int base = 40;
        int previous = 0;
        for (float multiplier = 1.0f; multiplier <= 6.0f; multiplier += 0.25f) {
            int scaled = ElementalMonsterSpellcaster.monsterCooldownTicks(base, multiplier);
            assertTrue(scaled >= previous, "Multiplier " + multiplier + " reduced the cooldown");
            previous = scaled;
        }
    }

    @Test
    @DisplayName("Without a registered config the multiplier falls back to the capability default")
    void configuredMultiplierFallsBackWhenConfigAbsent() {
        // ForgeConfigSpec fields are only populated once the mod registers its spec, which never happens in
        // a unit-test JVM. The accessor must still return a usable, at-least-1.0 value.
        float multiplier = ElementalMonsterSpellcaster.configuredCooldownMultiplier();
        assertTrue(multiplier >= 1.0f);
        assertEquals(ElementalMonsterCapability.DEFAULT_COOLDOWN_MULTIPLIER, multiplier);
    }

    @Test
    @DisplayName("CastRejection.allowed() is true only for NONE")
    void onlyNoneIsAllowed() {
        for (ElementalMonsterSpellcaster.CastRejection rejection
                : ElementalMonsterSpellcaster.CastRejection.values()) {
            assertEquals(rejection == ElementalMonsterSpellcaster.CastRejection.NONE, rejection.allowed(),
                    rejection + " must only be allowed when it is NONE");
        }
    }

    @Test
    @DisplayName("A distinct rejection reason exists for each of the nine validations")
    void everyValidationHasItsOwnRejection() {
        // Nine checks plus NONE. A shared reason would make a failure untraceable to the check that caused it.
        assertEquals(10, ElementalMonsterSpellcaster.CastRejection.values().length);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.INVALID_CASTER);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.CASTER_NOT_ELIGIBLE);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.NO_SPELLCASTING_PERMISSION);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.SPELL_NOT_FOUND);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.ELEMENT_MISMATCH);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.ON_COOLDOWN);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.INVALID_TARGET);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.TARGET_NOT_ELIGIBLE);
        assertNotNull(ElementalMonsterSpellcaster.CastRejection.NO_LINE_OF_SIGHT);
    }

    @Test
    @DisplayName("A null caster is rejected without a live level, and validate/tryCast never throw on null")
    void nullInputsRejectedNotThrown() {
        assertSame(ElementalMonsterSpellcaster.CastRejection.INVALID_CASTER,
                ElementalMonsterSpellcaster.validate(null, null, null));
        assertSame(ElementalMonsterSpellcaster.CastRejection.INVALID_CASTER,
                ElementalMonsterSpellcaster.tryCast(null));
    }
}
