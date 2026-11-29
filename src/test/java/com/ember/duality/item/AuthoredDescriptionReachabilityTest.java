package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether authored item text is text a player can actually read.
 *
 * <p>A translation key nothing looks up is invisible and completely silent about it. Twenty crafting
 * materials shipped a written {@code .desc} — "Endgame Material — Ancient bow component for forging
 * Aethernox Bow", and nineteen more like it, each naming the boss that drops the material or the recipe
 * that wants it — and not one of them ever appeared in game. They are plain
 * {@link net.minecraft.world.item.Item} registrations: no {@code appendHoverText} of their own emitted
 * the key, and with no {@code EquipmentProfile} behind them {@code EquipmentTooltip} returned before it
 * could. The text was authored, shipped, translated, and unreachable.
 *
 * <p>There are exactly two mechanisms that render a {@code .desc}, and this test pins the roster of each
 * so a key cannot be added to an item that has neither. {@link ElementCharmItem} renders one for every
 * Charm, Sigil and Ritual focus. {@code ModTooltips} renders one for any other Duality item, which is
 * what now carries the materials. Artifacts and relics are the third case and are excluded by
 * {@link EquipmentTooltipIntegrityTest} instead — for them an authored {@code .desc} is not unreachable
 * but worse, because it suppresses the effect lines generated from what the engine really applies.
 *
 * <p>Rosters come from the Curios item tags and the shipped item models rather than from a list held
 * here: both load headlessly, and both are the same files the game reads, so an item added to the mod is
 * covered without anyone remembering to edit this file.
 */
class AuthoredDescriptionReachabilityTest {

    private static final Pattern AUTHORED =
            Pattern.compile("^item\\.duality\\.([a-z0-9_]+)\\.(desc|lore|origin)$");

    private static final String CHARM_TAG = "data/curios/tags/items/duality_element_charm.json";
    private static final List<String> PROFILE_TAGS = List.of(
            "data/curios/tags/items/duality_artifact.json",
            "data/curios/tags/items/duality_relic.json");

    /** Item ids named by a Curios tag, without the namespace. */
    private static TreeSet<String> tagged(String... tags) throws IOException {
        TreeSet<String> ids = new TreeSet<>();
        for (String tag : tags) {
            JsonArray values = json(tag).getAsJsonArray("values");
            for (int i = 0; i < values.size(); i++) {
                String id = values.get(i).getAsString();
                if (id.startsWith("duality:")) {
                    ids.add(id.substring("duality:".length()));
                }
            }
        }
        assertTrue(!ids.isEmpty(), "No items found in " + String.join(", ", tags));
        return ids;
    }

    /** Every authored suffix key in the language file, as id to the list of suffixes it carries. */
    private static Map<String, List<String>> authoredByItem() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        Map<String, List<String>> found = new LinkedHashMap<>();
        for (String key : lang.keySet()) {
            Matcher match = AUTHORED.matcher(key);
            if (match.matches()) {
                found.computeIfAbsent(match.group(1), id -> new ArrayList<>()).add(match.group(2));
            }
        }
        return found;
    }

    /**
     * Whether an item of this id is still registered. An item model is the proxy: every registered
     * Duality item ships one, and the models are resources so this works without class-loading a
     * registry, which throws outside ModLauncher.
     */
    private static boolean itemExists(String id) {
        return AuthoredDescriptionReachabilityTest.class.getClassLoader()
                .getResource("assets/duality/models/item/" + id + ".json") != null;
    }

    @Test
    @DisplayName("Every authored .desc, .lore and .origin belongs to an item that still exists")
    void noAuthoredTextOutlivesItsItem() throws IOException {
        Map<String, List<String>> authored = authoredByItem();
        // Without this the walk below could find nothing and pass by covering nothing.
        assertTrue(authored.size() > 30, "Only " + authored.size() + " authored keys found; the language"
                + " file was not read and this assertion is vacuous");

        List<String> stale = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : authored.entrySet()) {
            if (!itemExists(entry.getKey())) {
                stale.add("item.duality." + entry.getKey() + "." + String.join("/", entry.getValue()));
            }
        }

        assertTrue(stale.isEmpty(), stale.size() + " authored key(s) name an item that ships no model,"
                + " so either the item was removed and its text was left behind, or the id is"
                + " misspelled and the real item renders a raw key: " + stale);
    }

    @Test
    @DisplayName("No artifact or relic slot item carries a description only a material path would render")
    void noProfileItemReliesOnTheMaterialPath() throws IOException {
        // ModTooltips renders a .desc for any Duality item with no EquipmentProfile. Artifacts and
        // relics have one, so they never reach that path: for them an authored .desc is read by
        // EquipmentTooltip instead, where it replaces the effect lines generated from what the engine
        // actually applies. EquipmentTooltipIntegrityTest fails on that, and this asserts the same
        // boundary from the other side so the two rosters cannot drift apart unnoticed.
        TreeSet<String> profiled = tagged(PROFILE_TAGS.toArray(new String[0]));
        TreeSet<String> charms = tagged(CHARM_TAG);

        List<String> overlap = new ArrayList<>(profiled);
        overlap.retainAll(charms);
        assertTrue(overlap.isEmpty(), "Items in both the profile tags and the element-charm tag would"
                + " have two different tooltip renderers competing for the same lines: " + overlap);

        List<String> authored = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : authoredByItem().entrySet()) {
            if (entry.getValue().contains("desc") && profiled.contains(entry.getKey())) {
                authored.add(entry.getKey());
            }
        }
        assertTrue(authored.isEmpty(), authored.size() + " artifact/relic item(s) author a .desc. That"
                + " key is not unreachable for them — it is worse, because EquipmentTooltip renders it"
                + " instead of the effect lines the engine generates: " + authored);
    }

    @Test
    @DisplayName("Every Charm, Sigil and Ritual focus has the description its tooltip always emits")
    void everyCharmHasADescription() throws IOException {
        // ElementCharmItem appends getDescriptionId() + ".desc" unconditionally, with no
        // Language.has guard, so a missing key here renders the raw key text to the player.
        JsonObject lang = json("assets/duality/lang/en_us.json");
        TreeSet<String> ids = tagged(CHARM_TAG);

        List<String> missing = new ArrayList<>();
        for (String id : ids) {
            // Charm tier variants share the base element's key: ElementCharmItem overrides
            // getDescriptionId to drop the tier prefix, and the tier word comes from getNameKey.
            String base = id.replaceFirst("^(improved|advanced|superior|masterwork)_", "");
            if (!lang.has("item.duality." + base + ".desc")) {
                missing.add(id + " -> item.duality." + base + ".desc");
            }
        }

        assertTrue(missing.isEmpty(), missing.size() + " charm-slot item(s) would render a raw"
                + " translation key as their description line: " + missing);
    }
}
