package com.ember.duality.element.skill.circle;

import com.ember.duality.item.ElementCharmTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether a Charm's rung is visible on the circle it draws, and whether it stays honest about size.
 *
 * <p>Two properties matter and they pull against each other. The ladder has to be <em>legible</em>: a
 * player who spent five upgrades should see the difference, which means every rung must differ from the
 * one below it rather than plateauing in pairs the way {@link ElementCharmTier}'s own intensity bonus
 * once did. And it has to stay <em>honest</em>: the radius reaching the client is the area the skill
 * will hit, so nothing here may touch it.
 *
 * <p>The scalars are asserted as monotonic and bounded rather than against exact figures wherever the
 * exact figure is a tuning choice — except at the ends, which are the contract: Basic must draw exactly
 * what it drew before the rung existed, and Masterwork must stay inside the budget the definitions were
 * authored against.
 */
class SpellCircleRungTest {

    /** The authored default fringe count on {@link SpellCircleDefinition.Builder}. */
    private static final int DEFAULT_TICKS = 24;

    @Test
    @DisplayName("A Basic cast, and a cast with no Charm at all, draws exactly what it always drew")
    void basicIsUnchanged() {
        // The whole ladder is additive from Basic, so this is what guarantees every Sigil, every Ritual
        // and every Elemental Monster's spell -- none of which carry a Charm -- look untouched.
        assertEquals(0, SpellCircleRung.rungsAboveBasic(1));
        assertEquals(1.0f, SpellCircleRung.strokeMultiplier(1), 1.0e-6);
        assertEquals(1.0f, SpellCircleRung.spinMultiplier(1), 1.0e-6);
        assertEquals(DEFAULT_TICKS, SpellCircleRung.tickCount(DEFAULT_TICKS, 1));
    }

    @Test
    @DisplayName("Every rung differs from the one below it, on all three dimensions")
    void everyRungIsDistinguishable() {
        for (int rung = 2; rung <= ElementCharmTier.rungCount(); rung++) {
            assertTrue(SpellCircleRung.strokeMultiplier(rung) > SpellCircleRung.strokeMultiplier(rung - 1),
                    "Rung " + rung + " draws no heavier than rung " + (rung - 1)
                            + ", so that upgrade bought nothing visible");
            assertTrue(SpellCircleRung.spinMultiplier(rung) > SpellCircleRung.spinMultiplier(rung - 1),
                    "Rung " + rung + " turns no faster than rung " + (rung - 1));
            assertTrue(SpellCircleRung.tickCount(DEFAULT_TICKS, rung)
                            > SpellCircleRung.tickCount(DEFAULT_TICKS, rung - 1),
                    "Rung " + rung + " has no denser a fringe than rung " + (rung - 1));
        }
    }

    @Test
    @DisplayName("Masterwork stays inside the geometry budget the definitions were authored against")
    void masterworkStaysWithinBudget() {
        int top = ElementCharmTier.rungCount();

        assertEquals(1.16f, SpellCircleRung.strokeMultiplier(top), 1.0e-5,
                "A stroke much heavier than this closes the gaps between the concentric rings and the "
                        + "stack reads as a filled disc");
        assertEquals(1.24f, SpellCircleRung.spinMultiplier(top), 1.0e-5,
                "Faster than this and the glyph ring stops reading as writing");
        assertEquals(36, SpellCircleRung.tickCount(DEFAULT_TICKS, top),
                "The fringe is drawn per frame per circle, so its count is a real budget");
    }

    @Test
    @DisplayName("A circle authored with no fringe never grows one, at any rung")
    void anUnfringedCircleStaysUnfringed() {
        // Density is intensity; a fringe appearing where the author left it out is a different circle.
        for (int rung = 1; rung <= ElementCharmTier.rungCount(); rung++) {
            assertEquals(0, SpellCircleRung.tickCount(0, rung),
                    "Rung " + rung + " invented a fringe on a circle authored without one");
        }
    }

    @Test
    @DisplayName("A rung off the end of the ladder clamps instead of scaling without bound")
    void offLadderRungsClamp() {
        int top = ElementCharmTier.rungCount();

        assertEquals(SpellCircleRung.strokeMultiplier(top), SpellCircleRung.strokeMultiplier(top + 4), 1.0e-6,
                "A rung above the ladder must draw as the top rung, not as a stroke nothing bounds");
        assertEquals(SpellCircleRung.spinMultiplier(1), SpellCircleRung.spinMultiplier(0), 1.0e-6);
        assertEquals(SpellCircleRung.strokeMultiplier(1), SpellCircleRung.strokeMultiplier(-3), 1.0e-6,
                "A negative rung must not produce a stroke narrower than the authored one");
    }

    @Test
    @DisplayName("The rung scales nothing that describes the area a spell covers")
    void rungNeverTouchesSize() {
        // Stated as a structural assertion because it is the property most likely to be broken by someone
        // making the ladder feel stronger: SpellCircleAnchor takes the radius from the skill and
        // SkillTargetSelector resolves against the same anchor, so a rung-scaled radius would draw a
        // footprint the spell does not fill. The class must therefore expose no radius or scale hook.
        for (var method : SpellCircleRung.class.getDeclaredMethods()) {
            String name = method.getName().toLowerCase(java.util.Locale.ROOT);
            assertTrue(!name.contains("radius") && !name.contains("scale") && !name.contains("size"),
                    "SpellCircleRung declares " + method.getName() + ". The circle's footprint is the "
                            + "skill's area and must not move with a Charm's rung");
        }
    }
}
