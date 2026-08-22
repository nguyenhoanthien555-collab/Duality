package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether any artifact or relic still hides its real behaviour behind an authored tooltip.
 *
 * <p>{@code EquipmentTooltip.appendBehaviour} prefers an authored {@code .desc} key and returns
 * early, so wherever one exists the generated effect lines — the ones produced by the very
 * {@code EquipmentEffect} objects the engine executes — are never rendered. That override was
 * intended as an escape hatch for genuinely authored copy. In practice all 51 profile items carried
 * one, every one of them was placeholder text from an earlier sprint, and not a single one matched
 * the implementation: Titan Core advertised "+10 Hearts (+20 HP)" against a real {@code max_health}
 * of 4.0, Relic of War advertised "+30% Attack Damage" against a real +12% universal spell bonus,
 * Relic of Peace advertised Resistance II and Regeneration II it never granted. The generated lines
 * were computed and discarded for the entire artifact and relic set.
 *
 * <p>The keys are gone, so the tooltips are now derived from the effects themselves and cannot
 * drift. This test is what stops them coming back: it fails the moment an artifact or relic authors
 * a {@code .desc} again, because doing so silently re-hides everything the item actually does.
 *
 * <p>Membership comes from the Curios item tags rather than a list held here. Those tags are the
 * authoritative slot rosters, they ship as resources so they load headlessly — the profile table
 * itself is Java that cannot be class-loaded outside ModLauncher — and a new artifact added to a tag
 * is therefore covered without anyone remembering to update this file.
 *
 * <p>{@code .origin} and {@code .lore} are deliberately not restricted. Both are flavour, both are
 * rendered in their own slots by the same tooltip, and neither makes a mechanical claim.
 */
class EquipmentTooltipIntegrityTest {

    /** Curios tags whose members are all rendered through {@link com.ember.duality.equipment.EquipmentTooltip}. */
    private static final List<String> PROFILE_TAGS = List.of(
            "data/curios/tags/items/duality_artifact.json",
            "data/curios/tags/items/duality_relic.json");

    private static List<String> profileItemIds() throws IOException {
        // A TreeSet because the two tags overlap: several artifacts are tagged for a second slot.
        TreeSet<String> ids = new TreeSet<>();
        for (String tag : PROFILE_TAGS) {
            JsonArray values = json(tag).getAsJsonArray("values");
            for (int i = 0; i < values.size(); i++) {
                String id = values.get(i).getAsString();
                assertTrue(id.startsWith("duality:"), tag + " lists a foreign item: " + id);
                ids.add(id.substring("duality:".length()));
            }
        }
        assertFalse(ids.isEmpty(), "No items found in the artifact and relic tags");
        return new ArrayList<>(ids);
    }

    @Test
    @DisplayName("No artifact or relic authors a .desc, which would suppress its real effect lines")
    void noProfileItemAuthorsADescriptionKey() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        List<String> offenders = new ArrayList<>();
        for (String id : profileItemIds()) {
            String key = "item.duality." + id + ".desc";
            if (lang.has(key)) {
                offenders.add(key + " = " + lang.get(key).getAsString());
            }
        }

        assertTrue(offenders.isEmpty(),
                offenders.size() + " artifact/relic tooltip(s) override the generated effect lines. "
                        + "EquipmentTooltip renders an authored .desc instead of the effects the engine "
                        + "actually applies, so the item advertises whatever this string says and hides "
                        + "everything it really does. Delete the key and let the effects describe "
                        + "themselves:\n  " + String.join("\n  ", offenders));
    }

    @Test
    @DisplayName("Every artifact and relic has a display name, so no slot renders a raw key")
    void everyProfileItemHasADisplayName() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        List<String> missing = new ArrayList<>();
        for (String id : profileItemIds()) {
            if (!lang.has("item.duality." + id)) {
                missing.add(id);
            }
        }

        assertTrue(missing.isEmpty(), "Tagged items with no display name: " + missing);
    }
}
