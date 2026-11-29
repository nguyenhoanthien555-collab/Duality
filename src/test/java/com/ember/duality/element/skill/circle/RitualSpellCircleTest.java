package com.ember.duality.element.skill.circle;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The circle a Ritual actually draws, resolved the way the server resolves it.
 *
 * <p>Modelled on the Sigil suite deliberately: same registry, same resolution path, same grammar. What
 * is being asserted is the one thing a Ritual circle has to earn — that it reads as the tier above a
 * Sigil through <em>complexity</em> rather than size. Radius never appears in a definition; the footprint
 * comes from the skill's radius through the server anchor, so the only levers a circle has are its
 * inscription density, its ring stack and the order its layers come alive in.
 */
class RitualSpellCircleTest {

    /** A Ritual, its element, and the Sigil circle it must out-inscribe. */
    record CircleRow(ResourceLocation element, String ritual, String sigil) {}

    private static final List<CircleRow> ROWS = List.of(
            new CircleRow(ElementIds.FIRE, "infernal_ritual", "infernal_sigil"),
            new CircleRow(ElementIds.WATER, "tidal_ritual", "tidal_sigil"),
            new CircleRow(ElementIds.NATURE, "verdant_ritual", "verdant_sigil"),
            new CircleRow(ElementIds.LIGHTNING, "storm_ritual", "storm_sigil"),
            new CircleRow(ElementIds.ICE, "frost_ritual", "frost_sigil"),
            new CircleRow(ElementIds.EARTH, "seismic_ritual", "seismic_sigil"),
            new CircleRow(ElementIds.WIND, "tempest_ritual", "tempest_sigil"),
            new CircleRow(ElementIds.LIGHT, "solar_ritual", "solar_sigil"),
            new CircleRow(ElementIds.DARKNESS, "abyssal_ritual", "abyssal_sigil")
    );

    @BeforeAll
    static void registerBuiltIns() {
        BuiltInSpellCircles.registerAll();
    }

    private static ResourceLocation skill(String path) {
        return new ResourceLocation("duality", path);
    }

    private static SpellCircleDefinition circleFor(ResourceLocation element, String skillPath) {
        SpellCircleDefinition def = SpellCircleRegistry.resolve(element, skill(skillPath));
        assertNotNull(def, skillPath + " resolves to no circle at all");
        return def;
    }

    @Test
    @DisplayName("All nine Rituals resolve to their own circle rather than their element's baseline")
    void everyRitualHasItsOwnCircle() {
        // Enumerated so a missing element fails by name instead of shrinking a loop.
        assertOwnCircle(ElementIds.FIRE, "infernal_ritual");
        assertOwnCircle(ElementIds.WATER, "tidal_ritual");
        assertOwnCircle(ElementIds.NATURE, "verdant_ritual");
        assertOwnCircle(ElementIds.LIGHTNING, "storm_ritual");
        assertOwnCircle(ElementIds.ICE, "frost_ritual");
        assertOwnCircle(ElementIds.EARTH, "seismic_ritual");
        assertOwnCircle(ElementIds.WIND, "tempest_ritual");
        assertOwnCircle(ElementIds.LIGHT, "solar_ritual");
        assertOwnCircle(ElementIds.DARKNESS, "abyssal_ritual");
    }

    private static void assertOwnCircle(ResourceLocation element, String ritualPath) {
        SpellCircleDefinition ritual = circleFor(element, ritualPath);
        SpellCircleDefinition baseline = SpellCircleRegistry.resolve(element, null);
        assertNotNull(baseline, element + " has no baseline circle");

        assertEquals(new ResourceLocation("duality", "circle/" + ritualPath), ritual.id(),
                ritualPath + " did not resolve to its own authored circle");
        assertNotEquals(baseline.id(), ritual.id(),
                ritualPath + " falls back to its element baseline, so it draws like every other cast");
        assertEquals(element, ritual.elementId(), ritualPath + " draws another element's circle");
    }
    @Test
    @DisplayName("A Ritual's circle is substantially denser than its Sigil's on every density lever there is")
    void aRitualCircleIsDenserThanItsSigil() {
        for (CircleRow row : ROWS) {
            SpellCircleDefinition ritual = circleFor(row.element(), row.ritual());
            SpellCircleDefinition sigil = circleFor(row.element(), row.sigil());

            assertTrue(ritual.glyphCount() > sigil.glyphCount(),
                    row.ritual() + " carries " + ritual.glyphCount() + " glyphs, no more than "
                            + row.sigil() + "'s " + sigil.glyphCount());
            assertTrue(ritual.tickCount() > sigil.tickCount(),
                    row.ritual() + " has no denser tick fringe than " + row.sigil());
            assertTrue(ritual.chordCount() > sigil.chordCount(),
                    row.ritual() + " has no richer chord lattice than " + row.sigil());
            assertTrue(ritual.symbolPoints() > sigil.symbolPoints(),
                    row.ritual() + " inner symbol is no higher-order than " + row.sigil() + "'s");
            assertTrue(ritual.arcSegments() > sigil.arcSegments(),
                    row.ritual() + " arcs are no finer than " + row.sigil() + "'s");

            // The structural difference: a stack of concentric rings the lower tiers do not have at all.
            assertTrue(ritual.ringCount() >= 3,
                    row.ritual() + " has " + ritual.ringCount() + " concentric rings, which does not read"
                            + " as the multi-ring construction the tier is built around");
            assertTrue(ritual.ringCount() <= SpellCircleDefinition.MAX_CONCENTRIC_RINGS,
                    row.ritual() + " asks for more rings than the renderer will draw");
            assertTrue(ritual.ringSpacing() > 0.0f,
                    row.ritual() + " stacks its rings on top of each other");
            assertEquals(0, sigil.ringCount(),
                    row.sigil() + " gained a ring stack, which belongs to the Ritual tier");

            // Complexity, not size: every layer still lives inside the same unit circle.
            assertTrue(ritual.glyphRingRadius() <= 1.0f && ritual.innerRadius() <= 1.0f
                            && ritual.symbolRadius() <= 1.0f && ritual.coreRadius() <= 1.0f,
                    row.ritual() + " authors a layer outside the circle it is drawn in");
            assertTrue(ritual.ringCount() * ritual.ringSpacing() < 1.0f,
                    row.ritual() + " ring stack walks outside its own footprint");
        }
    }
    @Test
    @DisplayName("Every Ritual circle is drawable: real glyph indices, positive stroke, layers inside the ring")
    void everyRitualCircleIsDrawable() {
        for (CircleRow row : ROWS) {
            SpellCircleDefinition def = circleFor(row.element(), row.ritual());

            assertTrue(def.id().getPath().startsWith("circle/"),
                    def.id() + " must live under circle/ so it cannot collide with a skill id");
            assertTrue(ElementIds.isBuiltIn(def.elementId()),
                    def.id() + " is authored for an element that does not exist");
            assertTrue(def.strokeWidth() > 0.0f, def.id() + " draws a zero-width line");
            assertTrue(def.arcSegments() >= 12, def.id() + " would render as a polygon");
            assertTrue(def.coreRadius() > 0.0f, def.id() + " has no drawable core");
            assertNotEquals(0xFFFFFF, def.primaryColor(), def.id() + " is still on the builder's default");

            int[] glyphs = def.glyphs();
            assertEquals(def.glyphCount(), glyphs.length, def.id() + " disagrees on its own glyph count");
            for (int i = 0; i < glyphs.length; i++) {
                assertTrue(glyphs[i] >= 0 && glyphs[i] < SpellGlyphs.count(),
                        def.id() + " glyph " + i + " is index " + glyphs[i]
                                + ", outside the " + SpellGlyphs.count() + " marks that exist");
                assertEquals(glyphs[i], def.glyphAt(i), def.id() + " glyphAt disagrees with glyphs()");
                assertNotNull(SpellGlyphs.strokes(glyphs[i]),
                        def.id() + " glyph " + i + " has no strokes to draw");
            }
        }
    }

    @Test
    @DisplayName("A Ritual circle comes alive over its channel: layers arrive in order, complete only at release")
    void aRitualCircleProgressesThroughItsChannel() {
        for (CircleRow row : ROWS) {
            SpellCircleDefinition def = circleFor(row.element(), row.ritual());

            assertTrue(def.progressiveLayers(),
                    row.ritual() + " draws every layer from the first frame, so a 70-tick channel reads"
                            + " exactly like an instant cast");

            // The footprint is there immediately; nothing else is.
            assertEquals(1.0f, SpellCircleLayer.OUTER_RING.reveal(def, SpellCirclePhase.CHARGING, 0.0f),
                    row.ritual() + " hides where it is about to land");
            assertEquals(0.0f, SpellCircleLayer.ARCANE_CORE.reveal(def, SpellCirclePhase.CHARGING, 0.0f),
                    row.ritual() + " ignites its core before the ritual has begun");
            assertEquals(1.0f, SpellCircleLayer.ARCANE_CORE.reveal(def, SpellCirclePhase.CHARGING, 1.0f),
                    row.ritual() + " never finishes its core, so the release has no telegraph");

            // FORMATION settles before MANIFESTATION starts.
            assertTrue(SpellCircleLayer.RING_STACK.reveal(def, SpellCirclePhase.CHARGING, 0.4f) > 0.0f,
                    row.ritual() + " has laid down no rings a third of the way through forming");
            assertEquals(1.0f, SpellCircleLayer.RING_STACK.reveal(def, SpellCirclePhase.CHARGING, 0.5f),
                    row.ritual() + " is still forming halfway through its channel");
            assertEquals(0.0f, SpellCircleLayer.SPELL_SYMBOL.reveal(def, SpellCirclePhase.CHARGING, 0.5f),
                    row.ritual() + " resolves its spell symbol during formation");

            // The inscription writes itself rather than appearing complete.
            assertEquals(1, def.revealedGlyphs(0.0f, SpellCirclePhase.CHARGING),
                    row.ritual() + " starts fully inscribed");
            assertTrue(def.revealedGlyphs(0.5f, SpellCirclePhase.CHARGING) < def.glyphCount(),
                    row.ritual() + " is fully inscribed halfway through its channel");
            assertEquals(def.glyphCount(), def.revealedGlyphs(1.0f, SpellCirclePhase.CHARGING),
                    row.ritual() + " never finishes inscribing");
            assertEquals(def.glyphCount(), def.revealedGlyphs(0.0f, SpellCirclePhase.RELEASE),
                    row.ritual() + " releases a half-written circle");
        }
    }
    @Test
    @DisplayName("A Ritual circle resolves the same by id as by skill, which is all the packet sends")
    void ritualCirclesResolveByIdForTheClient() {
        for (CircleRow row : ROWS) {
            SpellCircleDefinition server = circleFor(row.element(), row.ritual());
            SpellCircleDefinition client = SpellCircleRegistry.byId(server.id());
            assertSame(server, client,
                    row.ritual() + " cannot be resolved from the id the server puts on the wire");
        }
    }

    @Test
    @DisplayName("No two Rituals read alike, and none reads as its own element's Sigil")
    void ritualCirclesAreMutuallyDistinct() {
        Set<ResourceLocation> ids = new HashSet<>();
        Set<String> signatures = new HashSet<>();
        for (CircleRow row : ROWS) {
            SpellCircleDefinition ritual = circleFor(row.element(), row.ritual());
            assertTrue(ids.add(ritual.id()), "Two Rituals share the circle id " + ritual.id());
            assertTrue(signatures.add(signature(ritual)),
                    row.ritual() + " is visually identical to another Ritual's circle");
            assertNotEquals(signature(circleFor(row.element(), row.sigil())), signature(ritual),
                    row.ritual() + " is indistinguishable from " + row.sigil());
        }
    }

    @Test
    @DisplayName("Adding the Rituals left every Sigil and Basic Charm circle exactly where it was")
    void lowerTierCirclesAreUntouched() {
        for (CircleRow row : ROWS) {
            SpellCircleDefinition sigil = circleFor(row.element(), row.sigil());
            assertEquals(new ResourceLocation("duality", "circle/" + row.sigil()), sigil.id(),
                    row.sigil() + " no longer resolves to its own circle");
            assertEquals(row.element(), sigil.elementId(), row.sigil() + " changed element");
            assertNotEquals(circleFor(row.element(), row.ritual()).id(), sigil.id(),
                    row.sigil() + " was overwritten by " + row.ritual());
            assertEquals(1.0f, SpellCircleLayer.ARCANE_CORE.reveal(sigil, SpellCirclePhase.CHARGING, 0.0f),
                    row.sigil() + " started fading its layers in, which changes how it has always drawn");
        }

        SpellCircleDefinition fireball = circleFor(ElementIds.FIRE, "fireball");
        assertEquals(new ResourceLocation("duality", "circle/fireball"), fireball.id(),
                "fireball no longer resolves to its own circle");
        assertEquals(0, fireball.ringCount(), "fireball gained a Ritual ring stack");
        assertEquals(1.0f, SpellCircleLayer.SPELL_SYMBOL.reveal(fireball, SpellCirclePhase.CHARGING, 0.0f),
                "fireball started fading its layers in");
    }

    /** Everything the renderer reads, flattened — two circles with the same signature draw identically. */
    private static String signature(SpellCircleDefinition def) {
        StringBuilder sb = new StringBuilder();
        sb.append(def.primaryColor()).append(':').append(def.accentColor()).append(':')
                .append(def.coreColor()).append(':').append(def.strokeWidth()).append(':')
                .append(def.arcSegments()).append(':').append(def.outerSpinHz()).append(':')
                .append(def.tickCount()).append(':').append(def.glyphRingRadius()).append(':')
                .append(def.glyphSpinHz()).append(':').append(def.glyphScale()).append(':')
                .append(def.innerRadius()).append(':').append(def.innerSpinHz()).append(':')
                .append(def.chordCount()).append(':').append(def.symbolPoints()).append(':')
                .append(def.symbolSkip()).append(':').append(def.symbolRadius()).append(':')
                .append(def.symbolSpinHz()).append(':').append(def.coreRadius()).append(':')
                .append(def.corePulseHz()).append(':').append(def.ringCount()).append(':')
                .append(def.ringSpacing()).append(':').append(def.progressiveLayers());
        for (int glyph : def.glyphs()) {
            sb.append('/').append(glyph);
        }
        return sb.toString();
    }
}
