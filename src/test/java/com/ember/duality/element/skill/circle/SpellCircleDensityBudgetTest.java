package com.ember.duality.element.skill.circle;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The upper bound on circle complexity — the other half of the tier contract.
 *
 * <p>{@code SigilSpellCircleTest} and {@code RitualSpellCircleTest} prove each tier is denser than the one
 * below it. Nothing proved that density stops anywhere, and every lever they push is a per-frame,
 * per-circle geometry cost paid on top of whatever else is on screen. A Ritual authored at 400 ticks and a
 * 60-point star would pass both of those suites while filling its footprint with a solid disc of stroke.
 *
 * <p>So the ceilings here are deliberately just above what is shipped: they are a regression guard on
 * "more impressive", not a design target. Whoever raises one is choosing to, and can say why in the diff.
 * What they cannot bound is whether the result looks cluttered on a real screen — that stays
 * RUNTIME-UNVERIFIED.
 */
class SpellCircleDensityBudgetTest {

    /** Fringe ticks on the outer ring. Shipped high is the Tidal Ritual's standing-water edge at 120. */
    private static final int MAX_TICKS = 128;
    /** Chords in the inner lattice. Shipped high is 32; past this the lattice reads as fill. */
    private static final int MAX_CHORDS = 36;
    /** Points in the star figure. A 36-point star is already indistinguishable from a ring. */
    private static final int MAX_SYMBOL_POINTS = 36;
    /** Glyphs in the ring. Rituals ship 18; more cannot be told apart at the scale they are drawn. */
    private static final int MAX_GLYPHS = 24;
    /** Arc subdivision. Shipped high is the Ritual walk at 216, which is smooth well past need. */
    private static final int MAX_ARC_SEGMENTS = 216;
    /** Revolutions per second, any ring. Faster than this strobes rather than turns. */
    private static final float MAX_SPIN_HZ = 1.2f;
    /** Core pulses per second. Shipped high is Thunder Step's 4.5, a strobe that suits an instant dash. */
    private static final float MAX_CORE_PULSE_HZ = 5.0f;

    @BeforeAll
    static void registerBuiltIns() {
        BuiltInSpellCircles.registerAll();
    }

    private static SpellCircleDefinition circle(String skillPath) {
        SpellCircleDefinition def = SpellCircleRegistry.resolve(null,
                new ResourceLocation("duality", skillPath));
        assertNotNull(def, skillPath + " resolves to no circle");
        return def;
    }

    /**
     * A single number standing in for how much stroke a circle puts on screen.
     *
     * <p>Not the renderer's real vertex count — that lives in {@code SpellCircleGeometry} and needs a
     * buffer. It is the sum of the authored element counts, each of which becomes marks per frame, and it
     * is monotonic in every one of them. Good enough to order two circles by, which is all it is used for.
     */
    private static int density(SpellCircleDefinition d) {
        return d.tickCount()
                + d.chordCount()
                + d.symbolPoints()
                + d.glyphCount() * 4
                + d.ringCount() * 8
                + d.arcSegments() / 4;
    }

    @Test
    @DisplayName("No circle exceeds the density budget, Rituals included")
    void everyCircleStaysInsideTheBudget() {
        int checked = 0;
        for (SpellCircleDefinition d : SpellCircleRegistry.getAll()) {
            String id = d.id().toString();
            checked++;

            assertTrue(d.tickCount() <= MAX_TICKS, id + " draws " + d.tickCount() + " fringe ticks");
            assertTrue(d.chordCount() <= MAX_CHORDS, id + " draws " + d.chordCount() + " chords");
            assertTrue(d.symbolPoints() <= MAX_SYMBOL_POINTS,
                    id + " draws a " + d.symbolPoints() + "-point figure, which is a ring with extra cost");
            assertTrue(d.glyphCount() <= MAX_GLYPHS, id + " inscribes " + d.glyphCount() + " glyphs");
            assertTrue(d.arcSegments() <= MAX_ARC_SEGMENTS,
                    id + " subdivides its arcs " + d.arcSegments() + " ways");
            assertTrue(d.ringCount() <= SpellCircleDefinition.MAX_CONCENTRIC_RINGS,
                    id + " stacks " + d.ringCount() + " rings past the record's own ceiling");

            for (float spin : List.of(d.outerSpinHz(), d.glyphSpinHz(), d.innerSpinHz(), d.symbolSpinHz())) {
                assertTrue(Math.abs(spin) <= MAX_SPIN_HZ,
                        id + " spins a ring at " + spin + " Hz, which reads as flicker");
            }
            assertTrue(d.corePulseHz() >= 0.0f && d.corePulseHz() <= MAX_CORE_PULSE_HZ,
                    id + " pulses its core at " + d.corePulseHz() + " Hz");

            // Every drawn feature has to sit inside the footprint the anchor stamped, or the circle claims
            // ground the spell does not hit.
            assertTrue(d.glyphRingRadius() <= 1.0f && d.innerRadius() <= 1.0f
                            && d.symbolRadius() <= 1.0f && d.coreRadius() <= 1.0f,
                    id + " places a feature outside its own rim");
            assertTrue(d.ringCount() * d.ringSpacing() < 1.0f,
                    id + " stacks rings deeper than its own radius, so the innermost collapse into a blot");
        }
        assertTrue(checked >= 40,
                "Expected every registered circle to be swept — nine elements, their spells and two tiers."
                        + " Saw " + checked);
    }

    @Test
    @DisplayName("Density rises by tier and stops at the Ritual: charm below Sigil below Ritual below the cap")
    void densityRisesByTierAndThenStops() {
        record Row(String charm, String sigil, String ritual) {}
        List<Row> rows = List.of(
                new Row("fireball", "infernal_sigil", "infernal_ritual"),
                new Row("water_blade", "tidal_sigil", "tidal_ritual"),
                new Row("thorn_whip", "verdant_sigil", "verdant_ritual"),
                new Row("lightning_strike", "storm_sigil", "storm_ritual"),
                new Row("ice_spear", "frost_sigil", "frost_ritual"),
                new Row("rock_spike", "seismic_sigil", "seismic_ritual"),
                new Row("wind_blade", "tempest_sigil", "tempest_ritual"),
                new Row("radiant_beam", "solar_sigil", "solar_ritual"),
                new Row("shadow_bolt", "abyssal_sigil", "abyssal_ritual"));

        List<Integer> ritualDensities = new ArrayList<>();
        for (Row row : rows) {
            int charm = density(circle(row.charm()));
            int sigil = density(circle(row.sigil()));
            int ritual = density(circle(row.ritual()));
            ritualDensities.add(ritual);

            assertTrue(sigil > charm, row.sigil() + " (" + sigil + ") is no more inscribed than "
                    + row.charm() + " (" + charm + "), so the tier is invisible");
            assertTrue(ritual > sigil, row.ritual() + " (" + ritual + ") is no more inscribed than "
                    + row.sigil() + " (" + sigil + ")");

            // A tier step, not a leap: a Ritual four times its Sigil is the clutter this bounds.
            assertTrue(ritual < sigil * 3,
                    row.ritual() + " is " + ((double) ritual / sigil) + " times its Sigil's inscription,"
                            + " which stops being a tier and starts being a wall of stroke");
        }

        int densest = ritualDensities.stream().mapToInt(Integer::intValue).max().orElseThrow();
        int sparsest = ritualDensities.stream().mapToInt(Integer::intValue).min().orElseThrow();
        assertTrue(densest < sparsest * 2,
                "The nine Rituals must read as one tier: densest " + densest + " against sparsest "
                        + sparsest + " means two of them are different tiers by eye");
    }

    @Test
    @DisplayName("Only the Rituals carry a ring stack, and every one of them does")
    void theRingStackIsTheRitualTiersOwnSignature() {
        List<String> rituals = List.of("infernal_ritual", "tidal_ritual", "verdant_ritual", "storm_ritual",
                "frost_ritual", "seismic_ritual", "tempest_ritual", "solar_ritual", "abyssal_ritual");

        for (String name : rituals) {
            SpellCircleDefinition d = circle(name);
            assertTrue(d.ringCount() > 0, name + " has no ring stack, so it reads as a large Sigil");
            assertTrue(d.progressiveLayers(),
                    name + " appears complete instead of assembling over its channel");
        }

        int withStack = 0;
        for (SpellCircleDefinition d : SpellCircleRegistry.getAll()) {
            if (d.ringCount() > 0) withStack++;
        }
        assertEquals(rituals.size(), withStack,
                "The ring stack is what makes a Ritual a Ritual; exactly the nine may have one");
    }
}
