package com.ember.duality.element.skill.effect;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shape of a blast: full damage at the point it landed on, less further out, never nothing at the rim.
 *
 * <p>Only the pure curve is asserted here. {@link RadialFalloff#forTarget} needs a live entity and a loaded
 * config and so is covered by the source-structural checks at the bottom, which lock the two things most
 * likely to break it silently: the ruler it measures with, and which casts get stamped in the first place.
 */
class RadialFalloffTest {

    /** The infernal ritual's own release radius, so the numbers here mean something in game terms. */
    private static final double RADIUS = 9.0;
    private static final double EDGE = RadialFalloff.DEFAULT_EDGE_MULTIPLIER;
    private static final double CURVE = RadialFalloff.DEFAULT_CURVE;

    private static String source(String relative) throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality", "element", relative));
    }

    @Test
    @DisplayName("A target standing on the epicentre takes the whole hit")
    void epicentreTakesFullDamage() {
        assertEquals(1.0, RadialFalloff.multiplier(0.0, RADIUS, EDGE, CURVE), 1.0e-9,
                "Aiming a ritual precisely has to be worth something, and full damage at the centre is that");
    }

    @Test
    @DisplayName("The rim keeps the configured floor, and nothing past it drops below that floor")
    void rimKeepsTheFloor() {
        assertEquals(EDGE, RadialFalloff.multiplier(RADIUS, RADIUS, EDGE, CURVE), 1.0e-9,
                "A blast that does nothing at its own edge is indistinguishable from one that missed");

        // Selection measures horizontally to the nearest part of the collision box, so a wide entity
        // straddling the rim is inside the disc while its own centre is outside it. That target must clamp
        // to the floor rather than fall off the end of the curve into a negative multiplier.
        assertEquals(EDGE, RadialFalloff.multiplier(RADIUS + 4.0, RADIUS, EDGE, CURVE), 1.0e-9);
        assertEquals(EDGE, RadialFalloff.multiplier(1_000.0, RADIUS, EDGE, CURVE), 1.0e-9);
    }

    @Test
    @DisplayName("Damage only ever decreases on the way out, so running outward always helps")
    void damageDecreasesOutward() {
        double previous = RadialFalloff.multiplier(0.0, RADIUS, EDGE, CURVE);
        for (double d = 0.5; d <= RADIUS; d += 0.5) {
            double current = RadialFalloff.multiplier(d, RADIUS, EDGE, CURVE);
            assertTrue(current < previous,
                    "At " + d + " blocks the blast hits no softer than at " + (d - 0.5)
                            + ", so there is a band where backing away buys nothing");
            assertTrue(current >= EDGE && current <= 1.0,
                    "At " + d + " blocks the multiplier left its own bounds: " + current);
            previous = current;
        }
    }

    @Test
    @DisplayName("The exponent bends the curve both ways from linear")
    void theExponentBendsTheCurve() {
        double half = RADIUS / 2.0;
        double linear = RadialFalloff.multiplier(half, RADIUS, EDGE, 1.0);

        assertEquals(EDGE + (1.0 - EDGE) * 0.5, linear, 1.0e-9,
                "The shipped default is linear, so halfway out is halfway between full and the floor");
        assertTrue(RadialFalloff.multiplier(half, RADIUS, EDGE, 2.0) < linear,
                "An exponent above 1 must concentrate the damage nearer the centre");
        assertTrue(RadialFalloff.multiplier(half, RADIUS, EDGE, 0.5) > linear,
                "An exponent below 1 must hold the damage further out");
    }

    @Test
    @DisplayName("A cast with no resolved footprint lands exactly as it did before falloff existed")
    void noFootprintMeansNoFalloff() {
        // This is the path every non-radial cast takes: a single-target hit, a projectile impact, a field
        // pulse. None of them are stamped, so the radius arrives as zero and damage must pass through
        // untouched rather than collapsing to the rim floor.
        assertEquals(1.0, RadialFalloff.multiplier(4.0, 0.0, EDGE, CURVE), 1.0e-9);
        assertEquals(1.0, RadialFalloff.multiplier(4.0, -3.0, EDGE, CURVE), 1.0e-9);
    }

    @Test
    @DisplayName("A malformed input can never reach a health value as a NaN or an amplification")
    void malformedInputsAreSurvivable() {
        assertEquals(1.0, RadialFalloff.multiplier(Double.NaN, RADIUS, EDGE, CURVE), 1.0e-9);
        assertEquals(1.0, RadialFalloff.multiplier(4.0, Double.NaN, EDGE, CURVE), 1.0e-9);
        assertEquals(1.0, RadialFalloff.multiplier(4.0, Double.POSITIVE_INFINITY, EDGE, CURVE), 1.0e-9);

        // A bad edge or exponent degrades to the default rather than disabling the guard: both are still
        // bounded, and in particular a multiplier above 1 would turn a falloff into a damage buff.
        for (double bad : new double[]{Double.NaN, -1.0, 4.0}) {
            double withBadEdge = RadialFalloff.multiplier(4.0, RADIUS, bad, CURVE);
            assertTrue(withBadEdge > 0.0 && withBadEdge <= 1.0,
                    "An edge multiplier of " + bad + " produced " + withBadEdge);
        }
        for (double bad : new double[]{Double.NaN, 0.0, -2.0}) {
            double withBadCurve = RadialFalloff.multiplier(4.0, RADIUS, EDGE, bad);
            assertTrue(withBadCurve >= EDGE && withBadCurve <= 1.0,
                    "A curve exponent of " + bad + " produced " + withBadCurve);
        }
    }

    @Test
    @DisplayName("The headless fallbacks answer, and answer what the config actually ships")
    void fallbacksMatchTheShippedConfig() throws IOException {
        // ForgeConfigSpec fields are null in a unit-test JVM, so these accessors are on their fallback
        // path here. They must still answer: a throw would take DamageEffect down with it.
        assertTrue(RadialFalloff.isEnabled(), "Falloff ships on");
        assertEquals(RadialFalloff.DEFAULT_EDGE_MULTIPLIER, RadialFalloff.edgeMultiplier(), 1.0e-9);
        assertEquals(RadialFalloff.DEFAULT_CURVE, RadialFalloff.curve(), 1.0e-9);

        // And the fallback has to be the same number an operator sees in their config file, or the game
        // would balance differently before the config loaded than after.
        String config = source("ElementConfig.java");
        assertTrue(config.contains("\"enable_area_falloff\", true"),
                "The config default must agree with RadialFalloff.isEnabled()'s fallback");
        assertTrue(config.contains("\"edge_multiplier\", " + RadialFalloff.DEFAULT_EDGE_MULTIPLIER),
                "edge_multiplier's declared default has drifted from DEFAULT_EDGE_MULTIPLIER");
        assertTrue(config.contains("\"curve_exponent\", " + RadialFalloff.DEFAULT_CURVE),
                "curve_exponent's declared default has drifted from DEFAULT_CURVE");
    }

    @Test
    @DisplayName("Only a radial release is stamped, and a lingering field is deliberately not")
    void onlyTheRadialReleaseIsStamped() throws IOException {
        String executor = source("skill/ElementSkillExecutor.java");

        assertTrue(executor.contains("skill.getTargetMode() == TargetMode.AREA")
                        && executor.contains("context.withRadialFalloff("),
                "Nothing stamps a footprint, so the falloff can never engage");
        assertTrue(executor.contains("SkillTargetSelector.resolveAreaOrigin(skill, context)")
                        && executor.contains("SkillTargetSelector.resolveAreaRadius(skill, context)"),
                "The stamp must come from the selector's own resolution, not from a second derivation of "
                        + "the same disc -- that is how the drawn footprint and the hit area drifted apart");
        assertTrue(executor.contains("skill.getPipeline().execute(resolved, skill, targets)"),
                "The pipeline must run on the stamped context or the stamp reaches no effect");
        assertTrue(executor.contains("SkillFieldManager.register(skill, context)"),
                "A field must be registered with the unstamped context: it is a volume you stand in and "
                        + "pulses evenly, where a blast propagates out from a point");
    }

    @Test
    @DisplayName("Distance is measured with the same ruler that decided the target was hit at all")
    void distanceUsesTheSelectorsRuler() throws IOException {
        String falloff = source("skill/effect/RadialFalloff.java");
        assertTrue(falloff.contains("SkillTargetSelector.horizontalDistanceSqr("),
                "Re-implementing the distance metric here could hand a target selected at the rim a "
                        + "distance past the rim");

        String damage = source("skill/effect/DamageEffect.java");
        assertTrue(damage.contains("RadialFalloff.forTarget(context, target)"),
                "The curve exists but nothing multiplies it into the damage");
    }
}
