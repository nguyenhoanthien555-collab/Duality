package com.ember.duality.element.behavior;

import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.item.ElementCharmTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Intensity is the Element Charm ladder's headline dimension, and it has to reach the ground.
 *
 * <p>The ladder adds +0 to +4 intensity across its five rungs, {@code ApplyElementEffect} adds that to
 * the skill's base, {@code ElementManager} stores it under a maxIntensity ceiling of 10, the sync layer
 * ships it to the client and the charm tooltip quotes it. Every link in that chain worked. The last one
 * did not exist: not one of the nine {@code element/behavior} classes read the value, so a Masterwork
 * charm's aura burned, slowed and shredded for exactly what a Basic charm's did, and the only rung
 * difference a player could feel was the duration multiplier.
 *
 * <p>What is asserted here is the property that was missing, not the arithmetic that replaced it: the
 * five rungs must produce five <em>different</em> magnitudes, in increasing order of harm, for every
 * behaviour that has a magnitude at all.
 */
class ElementIntensityScalingTest {

    private static final Path BEHAVIOR = Path.of(
            "src", "main", "java", "com", "ember", "duality", "element", "behavior");

    /** Every behaviour with a numeric magnitude. Water is excluded deliberately — see the test below. */
    private static final List<String> SCALING_BEHAVIORS = List.of(
            "FireBehavior", "IceBehavior", "EarthBehavior", "NatureBehavior",
            "WindBehavior", "LightningBehavior", "LightBehavior", "DarknessBehavior");

    private static String source(String simpleName) {
        Path path = BEHAVIOR.resolve(simpleName + ".java");
        assertTrue(Files.isRegularFile(path),
                "Cannot read " + path.toAbsolutePath() + " — tests must run from the project directory");
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new AssertionError("Could not read " + path, e);
        }
    }

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }

    @Test
    @DisplayName("Intensity 1 is the unscaled baseline")
    void baselineIsUnchanged() {
        assertEquals(1.5f, ElementBehavior.scaleByIntensity(1.5f, 1), 1.0e-6f,
                "intensity 1 must leave a configured value exactly as configured, or every server "
                        + "operator's ElementConfig value silently changes meaning");
        assertEquals(-0.25, ElementBehavior.scaleByIntensity(-0.25, 1), 1.0e-9);
    }

    @Test
    @DisplayName("The curve is sublinear and bounded by maxIntensity")
    void curveIsSublinearAndBounded() {
        // base * (1 + 0.25 * (intensity - 1))
        assertEquals(3.0f, ElementBehavior.scaleByIntensity(1.5f, 5), 1.0e-6f);
        assertEquals(4.875f, ElementBehavior.scaleByIntensity(1.5f, 10), 1.0e-6f);

        // Clamped at both ends: below 1 because intensity is never legitimately 0, above 10 because
        // that is the maxIntensity every element is registered with.
        assertEquals(ElementBehavior.scaleByIntensity(1.5f, 1), ElementBehavior.scaleByIntensity(1.5f, 0), 1.0e-6f);
        assertEquals(ElementBehavior.scaleByIntensity(1.5f, 1), ElementBehavior.scaleByIntensity(1.5f, -7), 1.0e-6f);
        assertEquals(ElementBehavior.scaleByIntensity(1.5f, 10), ElementBehavior.scaleByIntensity(1.5f, 99), 1.0e-6f);

        // Sublinear on purpose: a linear curve would take a Masterwork fire aura to ~120 total burn
        // damage against a Basic charm's 15, which rebalances the element system instead of repairing
        // one dead field.
        assertTrue(ElementBehavior.scaleByIntensity(1.0f, 5) < 5.0f,
                "the intensity curve must stay well under linear");
    }

    @Test
    @DisplayName("A negative magnitude gets worse for the target and never flips sign")
    void negativeMagnitudesDeepen() {
        double basic = ElementBehavior.scaleByIntensity(-0.15, 1);
        double masterwork = ElementBehavior.scaleByIntensity(-0.15, 5);
        assertTrue(masterwork < basic, "a higher rung must deepen a debuff, not soften it");
        assertTrue(masterwork < 0.0, "scaling must never invert a debuff into a buff");
        assertTrue(masterwork > -1.0, "a MULTIPLY_BASE debuff must stay above -100% at every rung");
        // The ceiling matters too: intensity 10 on the deepest configured slow must not immobilise.
        assertTrue(ElementBehavior.scaleByIntensity(-0.25, 10) > -1.0,
                "even maxIntensity must leave the target able to move");
    }

    @Test
    @DisplayName("Every charm rung lands on a different magnitude")
    void everyRungIsDistinct() {
        ElementCharmTier[] tiers = ElementCharmTier.values();
        assertEquals(5, tiers.length, "the ladder is Basic through Masterwork");

        Set<Float> burnPerProc = new LinkedHashSet<>();
        List<Float> ordered = new ArrayList<>();
        for (ElementCharmTier tier : tiers) {
            // A charm cast applies its element at the skill's base intensity plus the tier's bonus.
            // Every charm skill but Lightning and Void Burst has a base of 1.
            int intensity = 1 + tier.getIntensityBonus();
            float scaled = ElementBehavior.scaleByIntensity(1.5f, intensity);
            burnPerProc.add(scaled);
            ordered.add(scaled);
        }

        assertEquals(tiers.length, burnPerProc.size(),
                "each rung must produce its own magnitude — a repeated value is the plateau this "
                        + "test exists to catch: " + ordered);
        for (int i = 1; i < ordered.size(); i++) {
            assertTrue(ordered.get(i) > ordered.get(i - 1),
                    "rung " + tiers[i] + " must land harder than " + tiers[i - 1] + ": " + ordered);
        }
        assertNotEquals(ordered.get(0), ordered.get(ordered.size() - 1),
                "Masterwork must not feel like Basic");
        assertEquals(2.0f, ordered.get(ordered.size() - 1) / ordered.get(0), 1.0e-6f,
                "Masterwork doubles the aura's bite; if this figure moves, the charm guide entry and "
                        + "the tier tooltip both need updating with it");
    }

    @Test
    @DisplayName("Lightning and Void Burst start a rung higher and stay distinct")
    void baseTwoSkillsAlsoDifferentiate() {
        Set<Double> magnitudes = new LinkedHashSet<>();
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            magnitudes.add(ElementBehavior.scaleByIntensity(1.5, 2 + tier.getIntensityBonus()));
        }
        assertEquals(ElementCharmTier.values().length, magnitudes.size(),
                "the two intensity-2 skills must differentiate across rungs as well: " + magnitudes);
        assertTrue(ElementBehavior.scaleByIntensity(1.5, 6) < ElementBehavior.scaleByIntensity(1.5, 10),
                "the Masterwork rung of a base-2 skill must still sit below the maxIntensity ceiling, "
                        + "so stacking has somewhere to go");
    }

    @Test
    @DisplayName("Every behaviour with a magnitude actually consults intensity")
    void behavioursConsultIntensity() {
        for (String name : SCALING_BEHAVIORS) {
            String src = source(name);
            assertTrue(src.contains("scaleByIntensity"),
                    name + " has a numeric magnitude but does not scale it by intensity — the charm "
                            + "ladder's intensity rung buys nothing in this element");
        }
    }

    @Test
    @DisplayName("Water has no magnitude to scale, and that is recorded rather than faked")
    void waterIsAnHonestException() {
        String src = source("WaterBehavior");
        assertEquals(0, occurrences(src, "scaleByIntensity"),
                "WaterBehavior sets a boolean Wet flag and clears fire; there is no magnitude for "
                        + "intensity to scale, and inventing one would be a new mechanic rather than a fix");
        assertTrue(src.contains("WET_KEY"), "Water's contribution is the Wet flag reactions read");
    }

    @Test
    @DisplayName("Earth reconciles a changed stagger, not just a missing one")
    void earthReconcilesChangedAmounts() {
        String src = source("EarthBehavior");
        assertEquals(2, occurrences(src, "Double.compare"),
                "both of Earth's modifiers must reconcile a changed amount. The attack-speed branch "
                        + "only ever checked for absence, which was harmless while the value was a "
                        + "constant and wrong as soon as it varied by charm rung: re-applying Earth at "
                        + "a higher rung would keep the first cast's stagger forever");
        assertTrue(src.contains("Left flat on purpose"),
                "Earth's knockback resistance is granted to the afflicted entity, so it must stay "
                        + "unscaled with a note saying why");
    }
}
