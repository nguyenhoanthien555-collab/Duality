package com.ember.duality.registry;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether every registered item is reachable in the Creative tab, and reachable exactly once.
 *
 * <p>{@code ModCreativeTab} states that nothing registered is hidden, and that claim is only as good as
 * the hand-written list backing it. It has already been wrong once in a way nobody could see from the
 * code: the nine {@code *_CHARM} constants are only the Basic rung, so naming them individually left
 * thirty-six registered Charm tiers out of the tab entirely, and the fix was to iterate
 * {@link ModItems#allCharmVariants()} instead. An item that is registered but absent here is invisible
 * in a creative world and to anyone testing it, which is exactly the kind of gap a source check closes
 * cheaply.
 *
 * <p>Read as source text rather than by class-loading the registries: {@code DeferredRegister} and
 * {@code CreativeModeTab.builder()} both need ModLauncher, and the tab's display list is a lambda that
 * never runs outside a game. The two files are parsed with the same rules, so a rename that keeps the
 * convention keeps passing and one that breaks it fails loudly.
 */
class CreativeTabCompletenessTest {

    /** The Charm rung prefixes {@code ModItems.charmItemName} produces; Basic keeps the bare id. */
    private static final List<String> CHARM_PREFIXES =
            List.of("", "improved_", "advanced_", "superior_", "masterwork_");

    private static String source(String className) throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality", "registry", className));
    }

    /**
     * Every item id the mod registers.
     *
     * <p>Three registration shapes exist and all three are counted: the plain {@code ITEMS.register("id",
     * ...)} constants, the Sigil/Ritual helper, and the Charm ladder, whose five rungs per element are
     * generated from one base name and so never appear as literals.
     */
    private static TreeSet<String> registeredIds(String modItems) {
        TreeSet<String> ids = new TreeSet<>();
        Matcher direct = Pattern.compile("ITEMS\\.register\\(\\s*\"([a-z0-9_]+)\"").matcher(modItems);
        while (direct.find()) {
            ids.add(direct.group(1));
        }
        Matcher sigil = Pattern.compile("registerSigil\\(\"([a-z0-9_]+)\"").matcher(modItems);
        while (sigil.find()) {
            ids.add(sigil.group(1));
        }
        Matcher charm = Pattern.compile("registerCharmVariants\\(\"([a-z0-9_]+)\"").matcher(modItems);
        while (charm.find()) {
            for (String prefix : CHARM_PREFIXES) {
                ids.add(prefix + charm.group(1));
            }
        }
        assertTrue(ids.size() > 100, "Only found " + ids.size() + " registered ids; the parse has drifted");
        return ids;
    }

    /**
     * Maps each {@code ModItems} constant onto the id it registers.
     *
     * <p>Asserted rather than assumed: the whole test leans on constant name being the id upper-cased,
     * so if a future constant breaks that convention this fails here with the offender named instead of
     * silently reporting the item as missing from the tab.
     */
    private static Map<String, String> constantToId(String modItems) {
        Map<String, String> byConstant = new LinkedHashMap<>();
        Matcher m = Pattern.compile(
                        "RegistryObject<Item>\\s+([A-Z0-9_]+)\\s*=\\s*[^;]*?register\\w*\\(\\s*\"([a-z0-9_]+)\"",
                        Pattern.DOTALL)
                .matcher(modItems);
        while (m.find()) {
            byConstant.putIfAbsent(m.group(1), m.group(2));
        }
        assertFalse(byConstant.isEmpty(), "No ModItems constants parsed at all");

        List<String> offenders = new ArrayList<>();
        byConstant.forEach((constant, id) -> {
            if (!constant.equals(id.toUpperCase(java.util.Locale.ROOT))) {
                offenders.add(constant + " registers \"" + id + "\"");
            }
        });
        assertTrue(offenders.isEmpty(),
                "ModItems constants are named after their id upper-cased everywhere else, and this test "
                        + "resolves tab entries that way: " + offenders);
        return byConstant;
    }

    @Test
    @DisplayName("Every registered item is reachable in the Creative tab")
    void nothingRegisteredIsHiddenFromTheTab() throws IOException {
        String modItems = source("ModItems.java");
        String tab = source("ModCreativeTab.java");

        Map<String, String> byConstant = constantToId(modItems);
        TreeSet<String> covered = new TreeSet<>();

        Matcher named = Pattern.compile("ModItems\\.([A-Z0-9_]+)\\.get\\(\\)").matcher(tab);
        TreeSet<String> unknown = new TreeSet<>();
        while (named.find()) {
            String constant = named.group(1);
            String id = byConstant.get(constant);
            if (id == null) {
                unknown.add(constant);
            } else {
                covered.add(id);
            }
        }
        assertTrue(unknown.isEmpty(), "The tab names constants that ModItems does not register: " + unknown);

        // The Charm ladder is deliberately not listed item by item, so the iteration stands in for all
        // forty-five rungs. If that call is ever replaced by an explicit list, this stops covering them
        // and the missing-ids assertion below is what catches the regression.
        assertTrue(tab.contains("allCharmVariants()"),
                "The tab no longer iterates the Charm ladder, which is how thirty-six rungs went missing "
                        + "the first time");
        Matcher charm = Pattern.compile("registerCharmVariants\\(\"([a-z0-9_]+)\"").matcher(modItems);
        while (charm.find()) {
            for (String prefix : CHARM_PREFIXES) {
                covered.add(prefix + charm.group(1));
            }
        }

        TreeSet<String> missing = new TreeSet<>(registeredIds(modItems));
        missing.removeAll(covered);
        assertTrue(missing.isEmpty(),
                "These items are registered but appear in no Creative tab entry, so they cannot be "
                        + "obtained or inspected in a creative world: " + missing);
    }

    @Test
    @DisplayName("No item is listed twice, and the tab icon is itself obtainable from the tab")
    void everyEntryAppearsOnceAndTheIconIsAnEntry() throws IOException {
        String tab = source("ModCreativeTab.java");

        Matcher iconMatcher = Pattern.compile("\\.icon\\(\\(\\)\\s*->\\s*new ItemStack\\(ModItems\\.([A-Z0-9_]+)")
                .matcher(tab);
        assertTrue(iconMatcher.find(), "Could not find the tab icon declaration");
        String icon = iconMatcher.group(1);

        // Strip staged JEI-discovery upgrade variants (LegendaryStage.upgrade(...)) so uniqueness checks
        // apply to base item registrations while allowing Stage II/III previews in the tab.
        String stripped = tab.replaceAll("LegendaryStage\\.upgrade\\([\\s\\S]*?\\)\\);", "");
        Map<String, Integer> occurrences = new LinkedHashMap<>();
        Matcher named = Pattern.compile("ModItems\\.([A-Z0-9_]+)\\.get\\(\\)").matcher(stripped);
        while (named.find()) {
            occurrences.merge(named.group(1), 1, Integer::sum);
        }

        // The icon legitimately appears twice — once naming the icon, once as an entry — and that second
        // appearance is the point: an icon that is not also listed would advertise an item the tab does
        // not hand out. Everything else appearing twice is a duplicate row in the same tab.
        assertEquals(2, occurrences.getOrDefault(icon, 0),
                icon + " is the tab icon, so it should appear exactly twice: as the icon and as an entry");

        TreeSet<String> duplicated = new TreeSet<>();
        occurrences.forEach((constant, count) -> {
            if (count > 1 && !constant.equals(icon)) {
                duplicated.add(constant + " x" + count);
            }
        });
        assertTrue(duplicated.isEmpty(), "These items are listed more than once in the tab: " + duplicated);
    }

    @Test
    @DisplayName("The Patchouli guide stack stays guarded against the mod being absent")
    void theGuideEntryStaysGuarded() throws IOException {
        String tab = source("ModCreativeTab.java");

        // Patchouli is declared mandatory=false. BuiltInRegistries.ITEM.get returns AIR for an absent id
        // rather than null, and accepting an AIR stack throws while the tab is populating, which takes
        // out every entry above it too -- not just the book.
        assertTrue(tab.contains("patchouli") && tab.contains("Items.AIR"),
                "The guide stack must stay guarded against Items.AIR: without it the whole tab fails to "
                        + "populate whenever Patchouli is not installed");
    }
}
