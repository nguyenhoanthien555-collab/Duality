package com.ember.duality.element.skill.circle;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The four ritual moments, checked as what they actually are: a pure function of charge progress.
 *
 * <p>No state is tracked anywhere for this, which is the whole point — FORMATION, INVOCATION,
 * MANIFESTATION and RELEASE are derived from the phase and the progress the existing charge packet
 * already carries. So the properties worth asserting are function properties: monotonic, bounded,
 * ordered, and inert for every circle authored before the bands existed.
 */
class SpellCircleLayerTest {

    private static SpellCircleDefinition definition(boolean progressive) {
        return SpellCircleDefinition.builder(
                        new ResourceLocation("duality", "circle/test_layers"), ElementIds.FIRE)
                .glyphRing(0.75f, 0.1f, 0.1f, 0, 1, 2, 3)
                .ringStack(4, 0.05f)
                .progressiveLayers(progressive)
                .build();
    }

    @Test
    @DisplayName("A circle that did not opt in is fully drawn at every progress, so old circles are unchanged")
    void nonProgressiveDefinitionsAreAlwaysFullyDrawn() {
        SpellCircleDefinition flat = definition(false);
        for (SpellCircleLayer layer : SpellCircleLayer.values()) {
            for (float p = 0.0f; p <= 1.0f; p += 0.1f) {
                assertEquals(1.0f, layer.reveal(flat, SpellCirclePhase.CHARGING, p),
                        layer + " faded in on a circle that never asked for it");
            }
        }
    }

    @Test
    @DisplayName("Outside a charge every layer is present: a release must not fade out the moment it exists for")
    void everyLayerIsPresentOutsideCharging() {
        SpellCircleDefinition def = definition(true);
        for (SpellCircleLayer layer : SpellCircleLayer.values()) {
            assertEquals(1.0f, layer.reveal(def, SpellCirclePhase.RELEASE, 0.0f),
                    layer + " is missing at release");
            assertEquals(1.0f, layer.reveal(def, SpellCirclePhase.CANCELLED, 0.0f),
                    layer + " is missing on cancellation");
        }
    }

    @Test
    @DisplayName("Each layer is empty at its start, complete at its end, and never goes backwards between")
    void eachLayerRisesMonotonicallyAcrossItsBand() {
        SpellCircleDefinition def = definition(true);
        for (SpellCircleLayer layer : SpellCircleLayer.values()) {
            if (layer.to() <= layer.from()) {
                assertEquals(1.0f, layer.reveal(def, SpellCirclePhase.CHARGING, 0.0f),
                        layer + " has no band, so it must be present from the first frame");
                continue;
            }

            assertEquals(0.0f, layer.reveal(def, SpellCirclePhase.CHARGING, layer.from()),
                    layer + " has already started before its band opens");
            assertEquals(1.0f, layer.reveal(def, SpellCirclePhase.CHARGING, layer.to()),
                    layer + " is not complete when its band closes");
            assertEquals(1.0f, layer.reveal(def, SpellCirclePhase.CHARGING, 1.0f),
                    layer + " is incomplete at the end of the channel");

            float previous = -1.0f;
            for (int step = 0; step <= 100; step++) {
                float value = layer.reveal(def, SpellCirclePhase.CHARGING, step / 100.0f);
                assertTrue(value >= previous,
                        layer + " goes backwards at progress " + (step / 100.0f));
                assertTrue(value >= 0.0f && value <= 1.0f, layer + " left the 0..1 range");
                previous = value;
            }
        }
    }

    @Test
    @DisplayName("Progress outside 0..1 is clamped rather than extrapolated")
    void progressIsClamped() {
        SpellCircleDefinition def = definition(true);
        assertEquals(0.0f, SpellCircleLayer.ARCANE_CORE.reveal(def, SpellCirclePhase.CHARGING, -5.0f));
        assertEquals(1.0f, SpellCircleLayer.ARCANE_CORE.reveal(def, SpellCirclePhase.CHARGING, 5.0f));
        assertEquals(1.0f, SpellCircleLayer.OUTER_RING.reveal(def, SpellCirclePhase.CHARGING, -5.0f),
                "The footprint must be visible however the progress arrives");
    }

    @Test
    @DisplayName("The bands read as the four ritual moments in order, with the core last")
    void bandsAreOrderedAsTheFourMoments() {
        assertEquals(0.0f, SpellCircleLayer.OUTER_RING.from(), "The footprint is the first thing shown");
        assertTrue(SpellCircleLayer.OUTER_RING.to() <= SpellCircleLayer.OUTER_RING.from(),
                "The footprint must not fade in at all");

        // FORMATION completes before MANIFESTATION opens, and the core ignites last of everything.
        assertTrue(SpellCircleLayer.RING_STACK.to() <= SpellCircleLayer.SPELL_SYMBOL.from(),
                "The spell symbol resolves while the circle is still forming");
        assertTrue(SpellCircleLayer.RING_STACK.from() < SpellCircleLayer.INNER_RING.from(),
                "The inner lattice lights before the formation has begun");
        assertTrue(SpellCircleLayer.INNER_RING.from() < SpellCircleLayer.SPELL_SYMBOL.from(),
                "The symbol resolves before the structure it binds to");
        assertTrue(SpellCircleLayer.SPELL_SYMBOL.from() < SpellCircleLayer.ARCANE_CORE.from(),
                "The core ignites before the symbol it belongs to");
        assertEquals(1.0f, SpellCircleLayer.ARCANE_CORE.to(),
                "The core must complete exactly at the release, not before it");

        for (SpellCircleLayer layer : SpellCircleLayer.values()) {
            assertTrue(layer.from() >= 0.0f && layer.from() <= 1.0f, layer + " opens outside the channel");
            assertTrue(layer.to() >= 0.0f && layer.to() <= 1.0f, layer + " closes outside the channel");
        }
    }
}
