package com.ember.duality.element.skill.circle;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour of the authored circle grammar: what a definition guarantees the renderer, whatever an
 * author writes into it.
 *
 * <p>The renderer trusts these values every frame without re-validating them, so the clamps here are
 * what stops an authoring slip from emitting degenerate geometry or a circle wider than its own area.
 */
class SpellCircleDefinitionTest {

    private static final ResourceLocation ID = new ResourceLocation("duality", "circle/test");

    private static SpellCircleDefinition.Builder builder() {
        return SpellCircleDefinition.builder(ID, ElementIds.FIRE);
    }

    @Test
    @DisplayName("An id and an element are mandatory: a circle with neither cannot be resolved or drawn")
    void identityIsMandatory() {
        assertThrows(NullPointerException.class,
                () -> SpellCircleDefinition.builder(null, ElementIds.FIRE));
        assertThrows(NullPointerException.class,
                () -> SpellCircleDefinition.builder(ID, null));
    }

    @Test
    @DisplayName("Hostile authored numbers are clamped into a drawable range instead of reaching the buffer")
    void authoredValuesAreClamped() {
        SpellCircleDefinition def = builder()
                .stroke(-1.0f)
                .arcSegments(2)
                .glyphRing(9.0f, 0.0f, -5.0f, 0, 1)
                .innerRing(0.0f, 0.0f, -4)
                .symbol(2, -3, Float.NaN, 0.0f)
                .core(-0.5f, 0.0f)
                .outerRing(0.0f, -12)
                .build();

        assertTrue(def.strokeWidth() >= 0.002f, "A zero stroke would emit zero-area quads");
        assertEquals(12, def.arcSegments(), "Fewer than twelve segments cannot read as a circle");
        assertEquals(1.0f, def.glyphRingRadius(), 1.0e-6, "No layer may sit outside the outer edge");
        assertTrue(def.glyphScale() >= 0.01f);
        assertTrue(def.innerRadius() > 0.0f && def.innerRadius() <= 1.0f,
                "A non-positive radius falls back to the authored default, not to zero");
        assertEquals(0, def.chordCount(), "A negative chord count means no lattice, not a crash");
        assertEquals(0, def.symbolPoints(), "Two points cannot form a symbol, so the layer is dropped");
        assertTrue(def.symbolSkip() >= 1);
        assertTrue(def.symbolRadius() > 0.0f && def.symbolRadius() <= 1.0f, "NaN must not survive as a radius");
        assertTrue(def.coreRadius() > 0.0f && def.coreRadius() <= 1.0f);
        assertEquals(0, def.tickCount(), "A negative tick count means no fringe");
    }

    @Test
    @DisplayName("Every authored radius stays inside the circle's own footprint")
    void everyRadiusStaysInsideTheFootprint() {
        SpellCircleDefinition def = builder()
                .glyphRing(0.79f, -0.2f, 0.11f, 0, 1, 2)
                .innerRing(0.54f, 0.3f, 6)
                .symbol(7, 3, 0.36f, -0.1f)
                .core(0.17f, 1.5f)
                .build();

        assertTrue(def.glyphRingRadius() <= 1.0f);
        assertTrue(def.innerRadius() <= 1.0f);
        assertTrue(def.symbolRadius() <= 1.0f);
        assertTrue(def.coreRadius() <= 1.0f);
        assertTrue(def.coreRadius() < def.symbolRadius(),
                "The core must not creep out over the symbol it sits inside");
    }

    @Test
    @DisplayName("A definition cannot be mutated through the glyph array it exposes")
    void glyphArrayIsDefensivelyCopied() {
        SpellCircleDefinition def = builder().glyphRing(0.8f, 0.1f, 0.1f, 4, 5, 6).build();

        int[] first = def.glyphs();
        assertNotSame(first, def.glyphs(), "Each read must hand out its own copy");
        first[0] = 99;

        assertEquals(4, def.glyphs()[0], "Mutating a handed-out array must not change the definition");
        assertEquals(4, def.glyphAt(0), "The allocation-free accessor must agree with the copy");
        assertEquals(3, def.glyphCount());
    }

    @Test
    @DisplayName("Reading past the ring is survivable: the renderer indexes this every frame")
    void glyphAccessorToleratesOutOfRange() {
        SpellCircleDefinition def = builder().glyphRing(0.8f, 0.1f, 0.1f, 4, 5, 6).build();
        assertEquals(4, def.glyphAt(-1));
        assertEquals(4, def.glyphAt(3));
        assertEquals(4, def.glyphAt(Integer.MAX_VALUE));

        SpellCircleDefinition empty = builder().build();
        assertEquals(0, empty.glyphCount());
        assertEquals(0, empty.glyphAt(0), "A circle with no glyph ring still answers safely");
    }

    @Test
    @DisplayName("The glyph ring writes itself as the charge fills, and is whole for any finished phase")
    void revealedGlyphsFollowCharge() {
        SpellCircleDefinition def = builder()
                .glyphRing(0.8f, 0.1f, 0.1f, 0, 1, 2, 3, 4, 5, 6, 7)
                .build();

        assertEquals(1, def.revealedGlyphs(0.0f, SpellCirclePhase.CHARGING),
                "The first sigil is struck as the cast begins, so the ring never starts blank");
        assertEquals(4, def.revealedGlyphs(0.5f, SpellCirclePhase.CHARGING));
        assertEquals(8, def.revealedGlyphs(1.0f, SpellCirclePhase.CHARGING));
        assertEquals(1, def.revealedGlyphs(-3.0f, SpellCirclePhase.CHARGING), "Progress is clamped, not trusted");
        assertEquals(8, def.revealedGlyphs(7.0f, SpellCirclePhase.CHARGING));

        assertEquals(8, def.revealedGlyphs(0.0f, SpellCirclePhase.RELEASE),
                "A resolved spell shows its whole word regardless of what the charge read");
        assertEquals(8, def.revealedGlyphs(0.0f, SpellCirclePhase.CANCELLED));

        assertTrue(def.revealedGlyphs(0.3f, SpellCirclePhase.CHARGING)
                        <= def.revealedGlyphs(0.6f, SpellCirclePhase.CHARGING),
                "Revealing must be monotonic: a circle never un-writes a sigil");
        assertEquals(0, builder().build().revealedGlyphs(1.0f, SpellCirclePhase.CHARGING),
                "No ring means nothing to reveal");
    }

    @Test
    @DisplayName("A spell variant inherits its element's grammar and overrides only what it states")
    void copyForInheritsThenDiverges() {
        SpellCircleDefinition.Builder base = builder()
                .colors(0xFF5A18, 0xFFC24A, 0xFFF0B0)
                .stroke(0.022f)
                .outerRing(0.22f, 12)
                .glyphRing(0.79f, -0.26f, 0.115f, 4, 3, 0)
                .symbol(7, 3, 0.36f, -0.14f);

        ResourceLocation variantId = new ResourceLocation("duality", "circle/test_variant");
        SpellCircleDefinition variant = base.copyFor(variantId)
                .symbol(3, 1, 0.32f, -0.30f)
                .build();
        SpellCircleDefinition original = base.build();

        assertEquals(variantId, variant.id(), "A variant is its own registry entry");
        assertEquals(original.elementId(), variant.elementId(), "It is still the same element");
        assertEquals(original.primaryColor(), variant.primaryColor(), "Palette and weight are inherited");
        assertEquals(original.strokeWidth(), variant.strokeWidth(), 1.0e-6);
        assertEquals(original.tickCount(), variant.tickCount());

        assertEquals(7, original.symbolPoints());
        assertEquals(3, variant.symbolPoints(),
                "Two spells of one element are told apart by the symbol layer");
        assertArrayEquals(original.glyphs(), variant.glyphs(),
                "A variant that did not restate its glyph ring keeps its element's word");

        SpellCircleDefinition changedAfterCopy = base.symbol(9, 4, 0.30f, 0.0f).build();
        assertEquals(3, variant.symbolPoints(),
                "A copy is a snapshot: editing the base afterwards must not reach the variant");
        assertEquals(9, changedAfterCopy.symbolPoints());
    }
}
