package com.ember.duality.element.monster;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.combat.ElementMatchupCalculator;
import com.ember.duality.element.combat.ElementMatchupCalculator.Alignment;
import com.ember.duality.element.persistence.ElementPersistence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The {@code duality:element} persistent tag, and why writing it is the intended behaviour rather than a
 * convenience.
 *
 * <p>{@code ElementMatchupCalculator.getEntityAlignment} has always read this tag first when resolving a
 * non-player entity's alignment — above afflictions, above the hostile-mob default. Before the Elemental
 * Monster feature nothing in the mod wrote it, so the branch was unreachable: the alignment engine declared
 * a canonical elemental identity slot for non-players and no system filled it. {@code ElementalMonsterEvents}
 * is its first writer.
 *
 * <p>It is not a shortcut for the element-pair matchup, which reads the capability through
 * {@code ElementalMonsterApi.getElement} and never touches this tag. The two are independent: the capability
 * says what the monster <i>is</i> for the element-pair table, and this tag tells the pre-existing alignment
 * engine the same thing in the form it already asks for. Removing the write would return the branch to being
 * dead and would leave a Light Monster reading as DARK through the {@code Enemy} default.
 */
class MonsterElementIdentityTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");

    /** The alignment the existing engine gives each declared element. Wind is in neither set. */
    private static final Map<ResourceLocation, Alignment> EXPECTED_ALIGNMENT = Map.of(
            ElementIds.FIRE, Alignment.DARK,
            ElementIds.ICE, Alignment.DARK,
            ElementIds.DARKNESS, Alignment.DARK,
            ElementIds.WATER, Alignment.LIGHT,
            ElementIds.EARTH, Alignment.LIGHT,
            ElementIds.NATURE, Alignment.LIGHT,
            ElementIds.LIGHTNING, Alignment.LIGHT,
            ElementIds.LIGHT, Alignment.LIGHT,
            ElementIds.WIND, Alignment.NEUTRAL
    );

    private static String source(String... parts) {
        Path path = MAIN;
        for (String part : parts) path = path.resolve(part);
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
    @DisplayName("The key written is the key the alignment engine reads")
    void writerAndReaderAgreeOnTheKey() {
        assertEquals("duality:element", ElementalMonsterEvents.ELEMENT_NBT_KEY);

        String calculator = source("element", "combat", "ElementMatchupCalculator.java");
        assertTrue(calculator.contains("tag.contains(\"" + ElementalMonsterEvents.ELEMENT_NBT_KEY + "\")"),
                "getEntityAlignment must still read the key the monster writes");
        assertTrue(calculator.contains("tag.getString(\"" + ElementalMonsterEvents.ELEMENT_NBT_KEY + "\")"));
    }

    @Test
    @DisplayName("The tag does not collide with the affliction store's key")
    void keyIsDistinctFromTheAfflictionStore() {
        // "duality:element" and "duality:elements" differ by one character, and CompoundTag lookups are
        // exact, so writing the identity tag cannot disturb persisted afflictions.
        assertNotEquals(ElementPersistence.NBT_KEY, ElementalMonsterEvents.ELEMENT_NBT_KEY);

        CompoundTag tag = new CompoundTag();
        tag.putString(ElementalMonsterEvents.ELEMENT_NBT_KEY, ElementIds.FIRE.toString());
        assertFalse(tag.contains(ElementPersistence.NBT_KEY),
                "Writing the identity tag must not look like a persisted affliction list");
        assertTrue(tag.contains(ElementalMonsterEvents.ELEMENT_NBT_KEY));
    }

    @Test
    @DisplayName("Every declared element survives the string round-trip the reader performs")
    void everyElementRoundTripsThroughTheTag() {
        for (ResourceLocation elementId : ElementIds.getBuiltInElements()) {
            CompoundTag tag = new CompoundTag();
            // Exactly what the spawn handler writes.
            tag.putString(ElementalMonsterEvents.ELEMENT_NBT_KEY, elementId.toString());

            // Exactly what getEntityAlignment reads back.
            assertTrue(tag.contains(ElementalMonsterEvents.ELEMENT_NBT_KEY));
            ResourceLocation parsed = ResourceLocation.tryParse(
                    tag.getString(ElementalMonsterEvents.ELEMENT_NBT_KEY));
            assertEquals(elementId, parsed, "Lost " + elementId + " through the tag");
            assertEquals(EXPECTED_ALIGNMENT.get(elementId),
                    ElementMatchupCalculator.getElementAlignment(parsed),
                    elementId + " resolved to the wrong alignment");
        }
    }

    @Test
    @DisplayName("The alignment each declared element produces is the existing engine's own answer")
    void declaredElementAlignmentsArePinned() {
        assertEquals(9, EXPECTED_ALIGNMENT.size(), "Every element must have a stated alignment");
        for (Map.Entry<ResourceLocation, Alignment> entry : EXPECTED_ALIGNMENT.entrySet()) {
            assertEquals(entry.getValue(), ElementMatchupCalculator.getElementAlignment(entry.getKey()),
                    entry.getKey() + " alignment changed");
        }
        // A Light Monster reading LIGHT is the point of the write: without the tag it would fall through to
        // the hostile-mob default and be scored as DARK, contradicting the element it was given.
        assertEquals(Alignment.LIGHT, ElementMatchupCalculator.getElementAlignment(ElementIds.LIGHT));
        assertEquals(Alignment.NEUTRAL, ElementMatchupCalculator.getElementAlignment(ElementIds.WIND),
                "Wind is in neither alignment set, so a Wind Monster is deliberately neutral");
    }

    @Test
    @DisplayName("The tag is read before the affliction and the hostile-mob fallbacks")
    void tagOutranksTheFallbacks() {
        String calculator = source("element", "combat", "ElementMatchupCalculator.java");
        int tagCheck = calculator.indexOf("tag.contains(\"duality:element\")");
        int afflictionCheck = calculator.indexOf("ElementAPI.getHighestPriority(entity)");
        int enemyFallback = calculator.indexOf("entity instanceof Enemy");

        assertTrue(tagCheck > 0 && afflictionCheck > 0 && enemyFallback > 0);
        assertTrue(tagCheck < afflictionCheck,
                "A declared identity must outrank a transient affliction");
        assertTrue(afflictionCheck < enemyFallback,
                "Both must outrank the hostile-mob default");
    }

    @Test
    @DisplayName("The tag has exactly one writer and exactly one reader")
    void oneWriterOneReader() {
        String events = source("element", "monster", "ElementalMonsterEvents.java");
        String calculator = source("element", "combat", "ElementMatchupCalculator.java");

        // Written at spawn and restored on join, both through the one named constant.
        assertEquals(2, occurrences(events, "putString(ELEMENT_NBT_KEY"),
                "The tag is written at spawn and restored after a reload, and nowhere else");
        assertTrue(events.contains("contains(ELEMENT_NBT_KEY)"),
                "The restore must not overwrite a tag that is already there");

        // Read in one place, and not by the element-pair path.
        assertEquals(1, occurrences(calculator, "tag.contains(\"duality:element\")"),
                "The tag is tested for in exactly one place");
        assertEquals(1, occurrences(calculator, "tag.getString(\"duality:element\")"),
                "...and read in exactly one place");
        String damageEffect = source("element", "skill", "effect", "DamageEffect.java");
        assertFalse(damageEffect.contains("duality:element"),
                "The element-pair matchup reads the capability, not this tag");
        assertFalse(damageEffect.contains("getPersistentData"),
                "The element-pair matchup must not go through persistent data at all");
    }

    @Test
    @DisplayName("The element-pair matchup reads the capability, so the tag is not a matchup shortcut")
    void pairMatchupIsIndependentOfTheTag() {
        String damageEffect = source("element", "skill", "effect", "DamageEffect.java");
        assertTrue(damageEffect.contains("ElementalMonsterApi.getElement(target)"),
                "The defender's element for the element-pair table comes from the capability");
    }
}
