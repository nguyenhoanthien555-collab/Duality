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
 * The circle a Sigil actually draws, resolved the way the server resolves it.
 *
 * <p>Each assertion goes through {@link SpellCircleRegistry#resolve} with the Sigil's real skill id,
 * so what is checked is the definition a cast would send to the client — not a definition this test
 * built. The interesting property is not that a circle exists but that it reads as a tier above the
 * Basic Charm of the same element while staying inside the same procedural grammar: denser
 * inscription, more glyphs, a higher-order symbol, finer arcs. Radius is deliberately not part of
 * that comparison — the footprint comes from the skill's own radius via the server anchor, so a
 * definition cannot inflate it.
 */
class SigilSpellCircleTest {

    /** A Sigil, its element, and the Basic Charm circle it must out-inscribe. */
    record CirclePair(ResourceLocation element, String sigil, String charm) {}

    private static final List<CirclePair> PAIRS = List.of(
            new CirclePair(ElementIds.FIRE, "infernal_sigil", "fireball"),
            new CirclePair(ElementIds.WATER, "tidal_sigil", "water_blade"),
            new CirclePair(ElementIds.NATURE, "verdant_sigil", "thorn_whip"),
            new CirclePair(ElementIds.LIGHTNING, "storm_sigil", "lightning_strike"),
            new CirclePair(ElementIds.ICE, "frost_sigil", "ice_spear"),
            new CirclePair(ElementIds.EARTH, "seismic_sigil", "rock_spike"),
            new CirclePair(ElementIds.WIND, "tempest_sigil", "wind_blade"),
            new CirclePair(ElementIds.LIGHT, "solar_sigil", "radiant_beam"),
            new CirclePair(ElementIds.DARKNESS, "abyssal_sigil", "void_burst")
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
    @DisplayName("All nine Sigils, Wind included, resolve to their own circle rather than a fallback")
    void everySigilHasItsOwnCircle() {
        // Enumerated so a missing element fails by name instead of shrinking a loop.
        assertOwnCircle(ElementIds.FIRE, "infernal_sigil");
        assertOwnCircle(ElementIds.WATER, "tidal_sigil");
        assertOwnCircle(ElementIds.NATURE, "verdant_sigil");
        assertOwnCircle(ElementIds.LIGHTNING, "storm_sigil");
        assertOwnCircle(ElementIds.ICE, "frost_sigil");
        assertOwnCircle(ElementIds.EARTH, "seismic_sigil");
        assertOwnCircle(ElementIds.WIND, "tempest_sigil");
        assertOwnCircle(ElementIds.LIGHT, "solar_sigil");
        assertOwnCircle(ElementIds.DARKNESS, "abyssal_sigil");
    }

    private static void assertOwnCircle(ResourceLocation element, String sigilPath) {
        SpellCircleDefinition sigil = circleFor(element, sigilPath);
        SpellCircleDefinition baseline = SpellCircleRegistry.resolve(element, null);
        assertNotNull(baseline, element + " has no baseline circle");

        assertEquals(new ResourceLocation("duality", "circle/" + sigilPath), sigil.id(),
                sigilPath + " did not resolve to its own authored circle");
        assertNotEquals(baseline.id(), sigil.id(),
                sigilPath + " falls back to its element baseline, so it draws like every other cast");
        assertEquals(element, sigil.elementId(),
                sigilPath + " draws another element's circle");
    }

    @Test
    @DisplayName("A Sigil's circle is inscribed denser than its Basic Charm's, not merely wider")
    void aSigilCircleIsDenserThanItsCharm() {
        for (CirclePair pair : PAIRS) {
            SpellCircleDefinition sigil = circleFor(pair.element(), pair.sigil());
            SpellCircleDefinition charm = circleFor(pair.element(), pair.charm());

            assertTrue(sigil.glyphCount() > charm.glyphCount(),
                    pair.sigil() + " carries " + sigil.glyphCount() + " glyphs, no more than "
                            + pair.charm() + "'s " + charm.glyphCount());
            assertTrue(sigil.tickCount() > charm.tickCount(),
                    pair.sigil() + " has no denser tick fringe than " + pair.charm());
            assertTrue(sigil.chordCount() > charm.chordCount(),
                    pair.sigil() + " has no richer chord lattice than " + pair.charm());
            assertTrue(sigil.symbolPoints() > charm.symbolPoints(),
                    pair.sigil() + " inner symbol is no higher-order than " + pair.charm() + "'s");
            assertTrue(sigil.arcSegments() > charm.arcSegments(),
                    pair.sigil() + " arcs are no finer than " + pair.charm() + "'s");

            // Density, not size: a Sigil must not simply be a bigger charm circle.
            assertTrue(sigil.glyphRingRadius() <= 1.0f && sigil.innerRadius() <= 1.0f,
                    pair.sigil() + " authors a layer outside the circle it is drawn in");
        }
    }

    @Test
    @DisplayName("Every Sigil circle is drawable: real glyph indices, positive stroke, layers inside the ring")
    void everySigilCircleIsDrawable() {
        for (CirclePair pair : PAIRS) {
            SpellCircleDefinition def = circleFor(pair.element(), pair.sigil());

            assertTrue(def.id().getPath().startsWith("circle/"),
                    def.id() + " must live under circle/ so it cannot collide with a skill id");
            assertTrue(ElementIds.isBuiltIn(def.elementId()),
                    def.id() + " is authored for an element that does not exist");
            assertTrue(def.strokeWidth() > 0.0f, def.id() + " draws a zero-width line");
            assertTrue(def.arcSegments() >= 12, def.id() + " would render as a polygon");
            assertTrue(def.glyphCount() > 0, def.id() + " has an empty glyph ring");
            assertTrue(def.coreRadius() > 0.0f && def.coreRadius() <= 1.0f,
                    def.id() + " has no drawable core");
            assertTrue(def.symbolRadius() <= 1.0f, def.id() + " symbol layer leaves the circle");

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
    @DisplayName("A Sigil's denser ring writes itself over the channel instead of appearing complete")
    void aSigilRingRevealsItselfWhileCharging() {
        for (CirclePair pair : PAIRS) {
            SpellCircleDefinition def = circleFor(pair.element(), pair.sigil());

            assertEquals(1, def.revealedGlyphs(0.0f, SpellCirclePhase.CHARGING),
                    pair.sigil() + " starts fully inscribed, so the channel reads as instant");
            assertEquals(def.glyphCount(), def.revealedGlyphs(1.0f, SpellCirclePhase.CHARGING),
                    pair.sigil() + " never finishes inscribing");
            assertTrue(def.revealedGlyphs(0.5f, SpellCirclePhase.CHARGING) < def.glyphCount(),
                    pair.sigil() + " is complete halfway through its channel");
            assertEquals(def.glyphCount(), def.revealedGlyphs(0.0f, SpellCirclePhase.RELEASE),
                    pair.sigil() + " releases a half-written circle");
        }
    }

    @Test
    @DisplayName("No two Sigils read as the same circle, and none reads as another spell's")
    void sigilCirclesAreMutuallyDistinct() {
        Set<ResourceLocation> ids = new HashSet<>();
        Set<String> signatures = new HashSet<>();
        for (CirclePair pair : PAIRS) {
            SpellCircleDefinition def = circleFor(pair.element(), pair.sigil());
            assertTrue(ids.add(def.id()), "Two Sigils share the circle id " + def.id());
            assertTrue(signatures.add(signature(def)),
                    pair.sigil() + " is visually identical to another Sigil's circle");
        }

        // Against the whole registry, not just against each other.
        Set<String> everything = new HashSet<>();
        for (SpellCircleDefinition def : SpellCircleRegistry.getAll()) {
            assertTrue(everything.add(def.elementId() + "|" + signature(def)),
                    def.id() + " is visually identical to another circle of the same element");
        }
    }

    @Test
    @DisplayName("A Sigil circle resolves the same by id as by skill, which is all the packet sends")
    void sigilCirclesResolveByIdForTheClient() {
        for (CirclePair pair : PAIRS) {
            SpellCircleDefinition server = circleFor(pair.element(), pair.sigil());
            SpellCircleDefinition client = SpellCircleRegistry.byId(server.id());
            assertSame(server, client,
                    pair.sigil() + " cannot be resolved from the id the server puts on the wire");
        }
    }

    @Test
    @DisplayName("Adding the Sigils left every Basic Charm circle exactly where it was")
    void charmCirclesAreUntouched() {
        for (CirclePair pair : PAIRS) {
            SpellCircleDefinition charm = circleFor(pair.element(), pair.charm());
            assertEquals(new ResourceLocation("duality", "circle/" + pair.charm()), charm.id(),
                    pair.charm() + " no longer resolves to its own circle");
            assertEquals(pair.element(), charm.elementId(), pair.charm() + " changed element");
            assertNotEquals(circleFor(pair.element(), pair.sigil()).id(), charm.id(),
                    pair.charm() + " was overwritten by " + pair.sigil());
        }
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
                .append(def.corePulseHz());
        for (int glyph : def.glyphs()) {
            sb.append('/').append(glyph);
        }
        return sb.toString();
    }
}
