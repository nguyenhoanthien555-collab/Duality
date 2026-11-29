package com.ember.duality.element.combat;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The §12 element-against-element damage table: same element halves, an opposed pair doubles, everything
 * else is neutral.
 *
 * <p>These values live on {@link ElementMatchupCalculator} rather than inside the monster code so the
 * matchup authority stays in one place and nothing duplicates the reaction tables, which are a separate
 * system in {@code ReactionRules} and are not touched here.
 *
 * <p>The alignment matchup on the same class is deliberately unchanged; the last test below pins it, because
 * that is what the global combat handler reads and altering it would move every existing damage number.
 *
 * <p>The two tables are asserted here in isolation. Which of them governs a given damage event — they are
 * mutually exclusive, so a hit is never scaled by both — is {@link ElementMatchupArbitrationTest}.
 */
class ElementPairMatchupTest {

    private static final List<ResourceLocation> ALL_NINE = List.copyOf(ElementIds.getBuiltInElements());

    @Test
    @DisplayName("The specified multipliers are 0.5 for same element and 2.0 for opposed")
    void constantsMatchSpecification() {
        assertEquals(0.5f, ElementMatchupCalculator.SAME_ELEMENT_MULTIPLIER);
        assertEquals(2.0f, ElementMatchupCalculator.OPPOSED_ELEMENT_MULTIPLIER);
    }

    @Test
    @DisplayName("Attacking with the element the defender already is halves the damage")
    void sameElementHalves() {
        for (ResourceLocation elementId : ALL_NINE) {
            assertEquals(0.5f, ElementMatchupCalculator.getElementPairMultiplier(elementId, elementId),
                    "Same-element multiplier wrong for " + elementId);
        }
    }

    @Test
    @DisplayName("Fire against Ice and Ice against Fire both double")
    void fireAndIceAreOpposed() {
        assertEquals(2.0f, ElementMatchupCalculator.getElementPairMultiplier(ElementIds.FIRE, ElementIds.ICE));
        assertEquals(2.0f, ElementMatchupCalculator.getElementPairMultiplier(ElementIds.ICE, ElementIds.FIRE));
        assertTrue(ElementMatchupCalculator.areOpposed(ElementIds.FIRE, ElementIds.ICE));
        assertTrue(ElementMatchupCalculator.areOpposed(ElementIds.ICE, ElementIds.FIRE));
        assertEquals(ElementIds.ICE, ElementMatchupCalculator.getOpposedElement(ElementIds.FIRE));
        assertEquals(ElementIds.FIRE, ElementMatchupCalculator.getOpposedElement(ElementIds.ICE));
    }

    @Test
    @DisplayName("Light against Darkness and Darkness against Light both double")
    void lightAndDarknessAreOpposed() {
        assertEquals(2.0f,
                ElementMatchupCalculator.getElementPairMultiplier(ElementIds.LIGHT, ElementIds.DARKNESS));
        assertEquals(2.0f,
                ElementMatchupCalculator.getElementPairMultiplier(ElementIds.DARKNESS, ElementIds.LIGHT));
        assertTrue(ElementMatchupCalculator.areOpposed(ElementIds.LIGHT, ElementIds.DARKNESS));
        assertTrue(ElementMatchupCalculator.areOpposed(ElementIds.DARKNESS, ElementIds.LIGHT));
        assertEquals(ElementIds.DARKNESS, ElementMatchupCalculator.getOpposedElement(ElementIds.LIGHT));
        assertEquals(ElementIds.LIGHT, ElementMatchupCalculator.getOpposedElement(ElementIds.DARKNESS));
    }

    @Test
    @DisplayName("Only the two specified pairs are opposed; every other pairing is neutral")
    void exactlyTwoOpposedPairs() {
        int opposedCount = 0;
        for (ResourceLocation attack : ALL_NINE) {
            for (ResourceLocation defend : ALL_NINE) {
                float multiplier = ElementMatchupCalculator.getElementPairMultiplier(attack, defend);
                if (attack.equals(defend)) {
                    assertEquals(0.5f, multiplier, attack + " vs itself");
                    continue;
                }
                if (multiplier == 2.0f) {
                    opposedCount++;
                    boolean isFireIce = (attack.equals(ElementIds.FIRE) && defend.equals(ElementIds.ICE))
                            || (attack.equals(ElementIds.ICE) && defend.equals(ElementIds.FIRE));
                    boolean isLightDark = (attack.equals(ElementIds.LIGHT) && defend.equals(ElementIds.DARKNESS))
                            || (attack.equals(ElementIds.DARKNESS) && defend.equals(ElementIds.LIGHT));
                    assertTrue(isFireIce || isLightDark,
                            "Unexpected opposed pair: " + attack + " vs " + defend);
                } else {
                    assertEquals(1.0f, multiplier, attack + " vs " + defend + " must be neutral");
                }
            }
        }
        // Two pairs, each counted in both directions.
        assertEquals(4, opposedCount);
    }

    @Test
    @DisplayName("Elements with no opposite report none, and a null element is never a matchup")
    void unopposedAndNullElements() {
        assertNull(ElementMatchupCalculator.getOpposedElement(ElementIds.WATER));
        assertNull(ElementMatchupCalculator.getOpposedElement(ElementIds.EARTH));
        assertNull(ElementMatchupCalculator.getOpposedElement(ElementIds.NATURE));
        assertNull(ElementMatchupCalculator.getOpposedElement(ElementIds.LIGHTNING));
        assertNull(ElementMatchupCalculator.getOpposedElement(ElementIds.WIND));
        assertNull(ElementMatchupCalculator.getOpposedElement(null));

        assertFalse(ElementMatchupCalculator.areOpposed(ElementIds.FIRE, null));
        assertFalse(ElementMatchupCalculator.areOpposed(null, ElementIds.ICE));
        assertFalse(ElementMatchupCalculator.areOpposed(null, null));
    }

    @Test
    @DisplayName("A null element is neutral, which is what makes the damage hook inert for non-monsters")
    void nullElementIsNeutral() {
        // This is the property the damage path depends on: an ordinary target has no declared element, so
        // multiplying by this changes nothing and the existing pipeline is unaffected.
        assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(ElementIds.FIRE, null));
        assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(null, ElementIds.FIRE));
        assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(null, null));
        for (ResourceLocation elementId : ALL_NINE) {
            assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(elementId, null));
        }
    }

    @Test
    @DisplayName("An unregistered element ID is neutral rather than an error")
    void unknownElementIsNeutral() {
        ResourceLocation unknown = new ResourceLocation("duality", "not_an_element");
        assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(ElementIds.FIRE, unknown));
        assertEquals(1.0f, ElementMatchupCalculator.getElementPairMultiplier(unknown, ElementIds.FIRE));
        assertEquals(0.5f, ElementMatchupCalculator.getElementPairMultiplier(unknown, unknown),
                "Identity still halves, because same-element is a comparison and not a lookup");
    }

    @Test
    @DisplayName("Opposition is symmetric for every pair of elements")
    void oppositionIsSymmetric() {
        for (ResourceLocation a : ALL_NINE) {
            for (ResourceLocation b : ALL_NINE) {
                assertEquals(ElementMatchupCalculator.areOpposed(a, b),
                        ElementMatchupCalculator.areOpposed(b, a),
                        "Opposition must be symmetric for " + a + " / " + b);
            }
        }
    }

    @Test
    @DisplayName("The pre-existing alignment matchup is unchanged")
    void alignmentMatchupUntouched() {
        // Pinned as a regression guard: the global LivingHurtEvent handler reads this, so the element-pair
        // addition above must not have altered it.
        assertEquals(2.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.LIGHT, ElementMatchupCalculator.Alignment.DARK));
        assertEquals(2.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.DARK, ElementMatchupCalculator.Alignment.LIGHT));
        assertEquals(1.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.LIGHT, ElementMatchupCalculator.Alignment.LIGHT));
        assertEquals(1.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.DARK, ElementMatchupCalculator.Alignment.DARK));
        assertEquals(1.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.NEUTRAL, ElementMatchupCalculator.Alignment.DARK));
        assertEquals(1.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.NEUTRAL, ElementMatchupCalculator.Alignment.LIGHT));

        assertEquals(ElementMatchupCalculator.Alignment.DARK,
                ElementMatchupCalculator.getElementAlignment(ElementIds.FIRE));
        assertEquals(ElementMatchupCalculator.Alignment.DARK,
                ElementMatchupCalculator.getElementAlignment(ElementIds.ICE));
        assertEquals(ElementMatchupCalculator.Alignment.DARK,
                ElementMatchupCalculator.getElementAlignment(ElementIds.DARKNESS));
        assertEquals(ElementMatchupCalculator.Alignment.LIGHT,
                ElementMatchupCalculator.getElementAlignment(ElementIds.WATER));
        assertEquals(ElementMatchupCalculator.Alignment.LIGHT,
                ElementMatchupCalculator.getElementAlignment(ElementIds.LIGHT));
        assertEquals(ElementMatchupCalculator.Alignment.NEUTRAL,
                ElementMatchupCalculator.getElementAlignment(null));
    }

    @Test
    @DisplayName("Alignment and element-pair matchups are independent answers to different questions")
    void alignmentAndPairAreIndependent() {
        // Fire and Ice are both DARK, so the alignment engine calls that pairing neutral. The element-pair
        // table calls it opposed. Both are correct for what they measure, which is exactly why the monster
        // damage path reads the second and the global handler keeps reading the first.
        assertEquals(ElementMatchupCalculator.Alignment.DARK,
                ElementMatchupCalculator.getElementAlignment(ElementIds.FIRE));
        assertEquals(ElementMatchupCalculator.Alignment.DARK,
                ElementMatchupCalculator.getElementAlignment(ElementIds.ICE));
        assertEquals(1.0f, ElementMatchupCalculator.getMatchupMultiplier(
                ElementMatchupCalculator.Alignment.DARK, ElementMatchupCalculator.Alignment.DARK));
        assertEquals(2.0f,
                ElementMatchupCalculator.getElementPairMultiplier(ElementIds.FIRE, ElementIds.ICE));
    }
}
