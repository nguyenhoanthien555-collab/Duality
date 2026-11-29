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
    @DisplayName("The default multiplier is 1.5, as specified")
    void defaultMultiplierIsOnePointFive() {
        assertEquals(1.5f, ElementalMonsterCapability.DEFAULT_COOLDOWN_MULTIPLIER);
    }

    @Test
    @DisplayName("Each shipped cooldown scales to ceil(base x 1.5)")
    void shippedCooldownsScaleByOnePointFive() {
        for (int base : SHIPPED_COOLDOWNS) {
            int expected = (int) Math.ceil(base * 1.5);
            assertEquals(expected, ElementalMonsterSpellcaster.monsterCooldownTicks(base, 1.5f),
                    "base=" + base);
        }
        // Spot-checks against the actual shipped values.
        assertEquals(60, ElementalMonsterSpellcaster.monsterCooldownTicks(40, 1.5f));   // fireball
        assertEquals(45, ElementalMonsterSpellcaster.monsterCooldownTicks(30, 1.5f));   // water_blade
        assertEquals(120, ElementalMonsterSpellcaster.monsterCooldownTicks(80, 1.5f));  // lightning_strike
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
    @DisplayName("A multiplier at or below 1.0 leaves the cooldown exactly at the player's")
    void unitMultiplierIsIdentity() {
        for (int base : SHIPPED_COOLDOWNS) {
            assertEquals(base, ElementalMonsterSpellcaster.monsterCooldownTicks(base, 1.0f));
            assertEquals(base, ElementalMonsterSpellcaster.monsterCooldownTicks(base, 0.0f));
            assertEquals(base, ElementalMonsterSpellcaster.monsterCooldownTicks(base, -4.0f));
        }
    }

    @Test
    @DisplayName("A fractional result rounds up, so it can never land below the base")
    void roundsUpNeverDown() {
        // 1 x 1.5 = 1.5. Truncating would give 1, which is the base and not a penalty at all; rounding up
        // gives 2. 3 x 1.1 = 3.3 truncates to 3 and must become 4.
        assertEquals(2, ElementalMonsterSpellcaster.monsterCooldownTicks(1, 1.5f));
        assertEquals(4, ElementalMonsterSpellcaster.monsterCooldownTicks(3, 1.1f));
        assertEquals(11, ElementalMonsterSpellcaster.monsterCooldownTicks(10, 1.01f));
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
