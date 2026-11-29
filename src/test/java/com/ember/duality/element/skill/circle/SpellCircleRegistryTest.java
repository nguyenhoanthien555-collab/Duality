package com.ember.duality.element.skill.circle;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The registry is what lets one renderer cover every element and every spell, and what lets a client
 * resolve a circle it was only sent an id for.
 *
 * <p>These tests exercise the built-in grammar as production registers it, because the properties that
 * matter are properties of the authored set: every element has a baseline, a spell that authored its own
 * circle does not read as its element's, and the id the packet carries resolves to the same definition
 * the server picked.
 */
class SpellCircleRegistryTest {

    @BeforeAll
    static void registerBuiltIns() {
        BuiltInSpellCircles.registerAll();
    }

    @Test
    @DisplayName("Registering the built-ins twice is a no-op, so a reload cannot double the registry")
    void registrationIsIdempotent() {
        int size = SpellCircleRegistry.size();
        BuiltInSpellCircles.registerAll();
        BuiltInSpellCircles.registerAll();

        assertEquals(size, SpellCircleRegistry.size(), "registerAll must guard itself");
        assertEquals(52, size, "9 element baselines plus 43 per-spell circles");
    }

    @Test
    @DisplayName("Every element in the repo has a baseline circle, so no cast is left with nothing to draw")
    void everyElementHasABaseline() {
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            SpellCircleDefinition def = SpellCircleRegistry.resolve(element, null);
            assertNotNull(def, "Element " + element + " has no circle");
            assertEquals(element, def.elementId());
        }
    }

    @Test
    @DisplayName("A skill's own circle wins; a skill without one falls back to its element's baseline")
    void resolutionPrefersTheSkillThenTheElement() {
        ResourceLocation fireball = new ResourceLocation("duality", "fireball");
        SpellCircleDefinition bySkill = SpellCircleRegistry.resolve(ElementIds.FIRE, fireball);
        SpellCircleDefinition baseline = SpellCircleRegistry.resolve(ElementIds.FIRE, null);

        assertNotNull(bySkill);
        assertNotNull(baseline);
        assertNotEquals(baseline.id(), bySkill.id(), "An authored spell circle must not resolve to the baseline");

        SpellCircleDefinition unknownSkill = SpellCircleRegistry.resolve(
                ElementIds.FIRE, new ResourceLocation("duality", "no_such_skill"));
        assertSame(baseline, unknownSkill, "An unauthored skill still draws its element");

        assertNull(SpellCircleRegistry.resolve(null, null), "Nothing to resolve means draw nothing");
        assertNull(SpellCircleRegistry.resolve(new ResourceLocation("duality", "no_such_element"), null));
    }

    @Test
    @DisplayName("A skill's circle resolves the same by id as by skill, which is what the packet relies on")
    void idResolutionMatchesSkillResolution() {
        ResourceLocation blizzard = new ResourceLocation("duality", "blizzard");
        SpellCircleDefinition server = SpellCircleRegistry.resolve(ElementIds.ICE, blizzard);
        assertNotNull(server);

        SpellCircleDefinition client = SpellCircleRegistry.byId(server.id());
        assertSame(server, client,
                "The client is sent an id because it cannot look up a server-datapack skill");

        assertNull(SpellCircleRegistry.byId(null));
        assertNull(SpellCircleRegistry.byId(new ResourceLocation("duality", "circle/nonexistent")));
    }

    @Test
    @DisplayName("Two spells of one element never read as the same circle")
    void spellsOfOneElementAreDistinguishable() {
        ResourceLocation[] fireSkills = {
                new ResourceLocation("duality", "fireball"),
                new ResourceLocation("duality", "fire_blast"),
                new ResourceLocation("duality", "flame_pillar")
        };

        Set<ResourceLocation> ids = new HashSet<>();
        Set<String> signatures = new HashSet<>();
        for (ResourceLocation skill : fireSkills) {
            SpellCircleDefinition def = SpellCircleRegistry.resolve(ElementIds.FIRE, skill);
            assertNotNull(def, skill + " has no circle");
            assertEquals(ElementIds.FIRE, def.elementId(), "A variant stays in its element's family");
            assertTrue(ids.add(def.id()), "Two fire spells share a circle id: " + def.id());
            assertTrue(signatures.add(signature(def)),
                    skill + " is visually identical to another fire spell's circle");
        }
    }

    @Test
    @DisplayName("Every registered circle is drawable and belongs to an element that exists")
    void everyRegisteredCircleIsDrawable() {
        Set<ResourceLocation> seen = new HashSet<>();
        for (SpellCircleDefinition def : SpellCircleRegistry.getAll()) {
            assertTrue(seen.add(def.id()), "Duplicate circle id " + def.id());
            assertTrue(ElementIds.isBuiltIn(def.elementId()),
                    def.id() + " is authored for an element that does not exist: " + def.elementId());
            assertTrue(def.id().getPath().startsWith("circle/"),
                    def.id() + " must live under the circle namespace so ids cannot collide with skills");

            assertTrue(def.arcSegments() >= 12, def.id() + " cannot read as a circle");
            assertTrue(def.strokeWidth() > 0.0f, def.id() + " would emit zero-area quads");
            assertTrue(def.glyphCount() > 0, def.id() + " has no glyph ring, so it has nothing to write");
            assertTrue(def.glyphRingRadius() <= 1.0f && def.innerRadius() <= 1.0f
                            && def.symbolRadius() <= 1.0f && def.coreRadius() <= 1.0f,
                    def.id() + " has a layer outside its own footprint");

            for (int i = 0; i < def.glyphCount(); i++) {
                int glyph = def.glyphAt(i);
                assertTrue(glyph >= 0 && glyph < SpellGlyphs.count(),
                        def.id() + " uses sigil " + glyph + ", which is not in the script");
            }
        }
    }

    @Test
    @DisplayName("Each element's baseline carries its own visual language rather than a shared default")
    void elementBaselinesAreVisuallyDistinct() {
        Set<String> signatures = new HashSet<>();
        for (ResourceLocation element : ElementIds.getBuiltInElements()) {
            SpellCircleDefinition def = SpellCircleRegistry.resolve(element, null);
            assertNotNull(def);
            assertTrue(signatures.add(signature(def)),
                    element + " reads as an existing element's circle");
            assertNotEquals(0xFFFFFF, def.primaryColor(),
                    element + " is still on the builder's white default");
        }
    }

    /** The properties a player actually reads a circle by: palette, weight, symmetry, motion, word. */
    private static String signature(SpellCircleDefinition def) {
        StringBuilder sb = new StringBuilder()
                .append(def.primaryColor()).append('|')
                .append(def.accentColor()).append('|')
                .append(def.strokeWidth()).append('|')
                .append(def.tickCount()).append('|')
                .append(def.outerSpinHz()).append('|')
                .append(def.symbolPoints()).append('/').append(def.symbolSkip()).append('|')
                .append(def.chordCount()).append('|')
                .append(def.corePulseHz()).append('|');
        for (int i = 0; i < def.glyphCount(); i++) {
            sb.append(def.glyphAt(i)).append(',');
        }
        return sb.toString();
    }
}
