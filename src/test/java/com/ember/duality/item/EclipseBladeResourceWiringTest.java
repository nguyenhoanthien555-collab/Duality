package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.holes;
import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the Eclipse Blade's shipped text and forge chain still describe the weapon that exists.
 *
 * <p>Same constraint and same reasoning as {@link AethernoxBowResourceWiringTest}: shipped resources
 * only, because the item classes cannot be loaded outside the ModLauncher runtime.
 *
 * <p>The blade earns its own suite for a reason the bow does not have. Its numbers reach the player
 * through three independent channels — the tooltip, the guide, and the smithing table's own slot
 * labels — and the smithing labels are the ones nothing else covers. They are plain strings handed to
 * {@code SmithingTemplateItem}'s constructor, so they can name an ingredient the recipe stopped
 * accepting and still compile, still render, and still read as authoritative to a player standing at
 * the table. That is exactly what had happened: the addition slot moved from Greater Essence to the
 * Eclipse Fragment and the label stayed behind.
 */
class EclipseBladeResourceWiringTest {

    private static final String TOOLTIP = "item.duality.eclipse_blade.tooltip.";

    /** Every tooltip key the blade renders, and how many arguments it is handed. */
    private static final Map<String, Integer> TOOLTIP_ARITY = new LinkedHashMap<>();

    static {
        TOOLTIP_ARITY.put(TOOLTIP + "title", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "stage", 3);
        TOOLTIP_ARITY.put(TOOLTIP + "relic", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "lore1", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "lore2", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "marks.header", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "marks.roll", 4);
        TOOLTIP_ARITY.put(TOOLTIP + "marks.duration", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "marks.bias_holy", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "marks.bias_unholy", 1);
        // Three, not two: the header now states the burst base as well as the mark threshold and the
        // cooldown. It used to name the multiplier with nothing on the tooltip for it to be a multiple
        // of, so the detonation's size was the one number a player could only learn by hitting something
        // and watching a health bar. arityMatchesWhatTheItemActuallyPasses() reads the Java, so this
        // entry can no longer drift away from the call the way it did when the argument was added.
        TOOLTIP_ARITY.put(TOOLTIP + "detonate.header", 3);
        TOOLTIP_ARITY.put(TOOLTIP + "detonate.holy", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "detonate.unholy", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "detonate.full", 2);
        TOOLTIP_ARITY.put(TOOLTIP + "detonate.balance", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "detonate.allies", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "branch.holy", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "branch.unholy", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "branch.absolute", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "passives.header", 0);
        TOOLTIP_ARITY.put(TOOLTIP + "passives.edge_unholy", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "passives.edge_holy", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "passives.harvest_holy", 1);
        TOOLTIP_ARITY.put(TOOLTIP + "passives.harvest_unholy", 2);
        TOOLTIP_ARITY.put(TOOLTIP + "passives.presence", 1);
    }

    /** The three detonation sound events, one per resolved state. */
    private static final Set<String> SOUND_EVENTS = Set.of(
            "eclipse_detonate_holy", "eclipse_detonate_unholy", "eclipse_detonate_balance");

    @Test
    @DisplayName("Every tooltip line has exactly as many placeholders as the item passes arguments")
    void tooltipPlaceholdersMatchArgumentCounts() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        TOOLTIP_ARITY.forEach((key, expected) -> {
            assertTrue(lang.has(key), "No tooltip line for " + key);
            String value = lang.get(key).getAsString();
            assertEquals(expected, holes(value),
                    key + " takes " + expected + " arguments but its text has " + holes(value)
                            + " placeholders, so a number is dropped or renders as a raw %s: " + value);
        });
    }

    @Test
    @DisplayName("TOOLTIP_ARITY records the argument count the item actually passes, not a stale one")
    void arityMatchesWhatTheItemActuallyPasses() throws IOException {
        String source = javaSource("com/ember/duality/item/EclipseBladeItem.java");

        // The map is the only thing tying the lang file's placeholder count to the call site, and until
        // now nothing checked it against the call site. When the detonation header gained an argument the
        // map still said two, which means tooltipPlaceholdersMatchArgumentCounts() was happily verifying
        // the wrong number -- the lang line could have kept two placeholders and dropped the burst damage
        // in game with this whole suite green. Reading the Java closes that gap.
        for (Map.Entry<String, Integer> entry : TOOLTIP_ARITY.entrySet()) {
            int passed = translatableArity(source, entry.getKey());
            assertEquals(entry.getValue(), passed,
                    entry.getKey() + " is handed " + passed + " arguments by EclipseBladeItem but "
                            + "TOOLTIP_ARITY says " + entry.getValue() + ", so the placeholder check above "
                            + "is measuring the lang line against a count the item stopped using");
        }
    }

    @Test
    @DisplayName("The tooltip key set is exactly the one the item renders, with nothing stranded")
    void tooltipKeySetIsExact() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        Set<String> actual = new TreeSet<>();
        lang.keySet().forEach(key -> {
            if (key.startsWith(TOOLTIP)) {
                actual.add(key);
            }
        });

        Set<String> expected = new TreeSet<>(TOOLTIP_ARITY.keySet());
        Set<String> stranded = new TreeSet<>(actual);
        stranded.removeAll(expected);
        assertTrue(stranded.isEmpty(),
                "Tooltip lines nothing renders any more, left behind by a rework: " + stranded);

        Set<String> absent = new TreeSet<>(expected);
        absent.removeAll(actual);
        assertTrue(absent.isEmpty(), "Tooltip lines the item renders but no language file defines: " + absent);
    }

    @Test
    @DisplayName("The mark-roll odds line carries all four weights, so it cannot advertise stale odds")
    void markRollLineIsFullyParameterised() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        // Four arguments, because the roll has four numbers: the aligned weight for each of the two
        // states, and the neutral split. These were literals on both sides at once, which is why the
        // count matters more than the values -- a re-tune that dropped one would leave the other three
        // shifted by a position and render the wrong number in the wrong place.
        String roll = lang.get(TOOLTIP + "marks.roll").getAsString();
        assertEquals(4, holes(roll), "The mark-roll line no longer takes all four weights: " + roll);

        for (String key : new String[]{TOOLTIP + "marks.bias_holy", TOOLTIP + "marks.bias_unholy"}) {
            String value = lang.get(key).getAsString();
            assertEquals(1, holes(value), key + " no longer takes the forge bias as an argument: " + value);
            assertTrue(value.contains("+%s%%"),
                    key + " states the bias without a percent sign, so the tilt reads as a flat number: " + value);
        }
    }

    @Test
    @DisplayName("Every forge branch has a display name, so an upgraded blade is not a raw key")
    void forgeBranchesAreNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        for (String key : new String[]{"item.duality.eclipse_blade",
                "item.duality.eclipse_blade.stage2.holy", "item.duality.eclipse_blade.stage2.unholy",
                "item.duality.eclipse_blade.stage3"}) {
            assertTrue(lang.has(key), "No display name for " + key);
            assertFalse(lang.get(key).getAsString().isBlank(), key + " is named with blank text");
        }
    }

    @Test
    @DisplayName("The not-ready message takes the mark threshold rather than stating a fixed number")
    void notReadyMessageTakesTheThreshold() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        String key = "message.duality.eclipse_blade.not_ready";
        assertTrue(lang.has(key), "No not-ready message, so a failed detonation is silent");
        assertEquals(1, holes(lang.get(key).getAsString()),
                "The not-ready message must take the threshold, or it will name the wrong one after a re-tune");
    }

    @Test
    @DisplayName("Every detonation sound exists, is subtitled, and references no custom .ogg asset")
    void soundEventsAreComposedFromVanillaFiles() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        JsonObject lang = json("assets/duality/lang/en_us.json");

        for (String event : SOUND_EVENTS) {
            assertTrue(sounds.has(event), "The blade plays " + event + " but sounds.json does not define it");
            JsonObject entry = sounds.getAsJsonObject(event);

            assertTrue(entry.has("subtitle"), event + " has no subtitle, so it is silent for captions");
            String subtitle = entry.get("subtitle").getAsString();
            assertTrue(lang.has(subtitle), event + " names subtitle " + subtitle + ", which is not translated");

            JsonArray list = entry.getAsJsonArray("sounds");
            assertNotNull(list, event + " defines no sounds at all");
            for (var element : list) {
                String name = element.isJsonObject()
                        ? element.getAsJsonObject().get("name").getAsString()
                        : element.getAsString();
                assertFalse(name.startsWith("duality:"),
                        event + " references " + name + ", but the blade ships no .ogg files");
            }
        }
    }

    @Test
    @DisplayName("The smithing table's own labels name the ingredient the recipe actually accepts")
    void smithingTemplateLabelsMatchTheRecipe() throws IOException {
        JsonObject recipe = json("data/duality/recipes/eclipse_blade_smithing.json");
        JsonObject lang = json("assets/duality/lang/en_us.json");

        assertEquals("minecraft:smithing_transform", recipe.get("type").getAsString(),
                "The blade is forged by transform, not by upgrade -- an upgrade recipe would keep the "
                        + "sword's own name and enchantments instead of producing the blade");
        assertEquals("duality:eclipse_smithing_template",
                recipe.getAsJsonObject("template").get("item").getAsString(),
                "The recipe no longer requires the Eclipse template");
        assertEquals("duality:eclipse_blade", recipe.getAsJsonObject("result").get("item").getAsString(),
                "The recipe no longer produces the blade");

        String base = recipe.getAsJsonObject("base").get("item").getAsString();
        String addition = recipe.getAsJsonObject("addition").get("item").getAsString();

        // The labels are free text with nothing checking them, so this is the whole point of the test:
        // the addition moved from Greater Essence to the Eclipse Fragment and the label did not follow,
        // leaving the table telling players to insert an item it would refuse.
        String additionName = lang.get("item.duality." + addition.substring("duality:".length())).getAsString();
        String slotLabel = lang.get("item.duality.smithing_template.eclipse_upgrade.additions_slot_description")
                .getAsString();
        String ingredients = lang.get("item.duality.smithing_template.eclipse_upgrade.ingredients").getAsString();

        assertTrue(slotLabel.contains(additionName),
                "The addition slot label says \"" + slotLabel + "\" but the recipe accepts " + additionName);
        assertTrue(ingredients.contains(additionName),
                "The ingredients line says \"" + ingredients + "\" but the recipe accepts " + additionName);

        assertEquals("minecraft:netherite_sword", base, "The blade's base is no longer a netherite sword");
        String appliesTo = lang.get("item.duality.smithing_template.eclipse_upgrade.applies_to").getAsString();
        assertTrue(appliesTo.toLowerCase().contains("netherite sword"),
                "The applies-to line says \"" + appliesTo + "\" but the recipe takes " + base);
    }

    @Test
    @DisplayName("The blade has a model and a texture")
    void modelIsWired() throws IOException {
        JsonObject model = json("assets/duality/models/item/eclipse_blade.json");
        JsonObject textures = model.getAsJsonObject("textures");
        assertNotNull(textures, "The blade model names no textures");

        for (var entry : textures.entrySet()) {
            String reference = entry.getValue().getAsString();
            if (!reference.startsWith("duality:")) {
                continue;
            }
            String path = "assets/duality/textures/" + reference.substring("duality:".length()) + ".png";
            try (InputStream png = getClass().getClassLoader().getResourceAsStream(path)) {
                assertNotNull(png, "The blade model names " + reference + ", which does not exist");
            }
        }
    }

    // ------------------------------------------------------------------
    // Source helpers
    // ------------------------------------------------------------------

    /** Read rather than class-loaded, for the reason in this class's javadoc. */
    private static String javaSource(String relativePath) throws IOException {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file),
                "No such source file: " + file.toAbsolutePath() + ". This suite runs from the project "
                        + "root; if that has changed, the path above needs to move with it.");
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /**
     * How many arguments {@code Component.translatable} is handed after this key.
     *
     * <p>Top-level commas only, so {@code String.format("%.1f", x)} counts as the single argument it is
     * rather than as two, and a comma inside a string literal counts as nothing at all. The key is
     * anchored on its own closing quote, so {@code detonate.holy} cannot match {@code detonate.holy_2}.
     */
    private static int translatableArity(String source, String key) {
        String anchor = "translatable(\"" + key + "\"";
        int at = source.indexOf(anchor);
        assertTrue(at >= 0,
                "EclipseBladeItem does not pass " + key + " to Component.translatable as a literal. "
                        + "Either the line moved to another class or the key is now assembled from parts; "
                        + "both leave this check reading nothing, so fix it rather than dropping the key.");

        int i = at + anchor.length();
        int depth = 0;
        int args = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '"' || c == '\'') {
                i = skipLiteral(source, i);
                continue;
            }
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                if (depth == 0) {
                    return args;
                }
                depth--;
            } else if (c == ',' && depth == 0) {
                args++;
            }
            i++;
        }
        throw new AssertionError("Unbalanced parentheses after " + key + " in EclipseBladeItem");
    }

    /** Index just past the string or character literal beginning at {@code from}. */
    private static int skipLiteral(String source, int from) {
        char quote = source.charAt(from);
        int i = from + 1;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote) {
                return i + 1;
            }
            i++;
        }
        throw new AssertionError("Unterminated literal in EclipseBladeItem at offset " + from);
    }
}
