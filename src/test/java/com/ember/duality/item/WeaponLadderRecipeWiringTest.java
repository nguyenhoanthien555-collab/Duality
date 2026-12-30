package com.ember.duality.item;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the eleven faction weapons cost what their tooltips and their javadocs say they cost.
 *
 * <p>Same blind spot as {@link LegendaryLadderRecipeWiringTest}: a recipe is the one part of this mod with
 * no compile-time protection at all. Naming an item that does not exist does not fail the build, it fails
 * silently at data load, and the only symptom is a weapon nobody can ever craft. Eleven recipes arrived at
 * once, so eleven chances at that.
 *
 * <p>But the more interesting failure here is not a broken link, it is a <em>cheap</em> one. Each of these
 * weapons declares a cost tier in its own javadoc — Medium, High, Very High, Extreme — and that tier is a
 * claim about where the weapon sits relative to the Artifact Core, which is the pinch point every other
 * branch of progression pays for. A recipe can honour its tier on the day it is written and quietly stop
 * honouring it later, because tier is not a property of the recipe file: it is a property of the whole
 * transitive chain underneath it. Substituting one ingredient for a nicer-sounding one is enough.
 *
 * <p>That is not hypothetical. The first draft of {@code stormchain.json} spent a {@code lightning_orb},
 * which is a plausible thing for a lightning weapon to cost and reads perfectly well in the grid — and
 * {@code lightning_orb} is itself crafted from an Artifact Core, so a Medium-tier weapon had silently
 * become a post-Core one. Nothing in the file said so. {@link #tiersStayOnTheirOwnSideOfTheGate()} is the
 * assertion that caught it, and the reason it is written against the transitive closure rather than
 * against the grid.
 *
 * <p>Resources only, never a loaded class: touching an item class headlessly throws
 * {@code ExceptionInInitializerError: Not bootstrapped}, for the reasons
 * {@link AethernoxBowResourceWiringTest} sets out at length.
 */
class WeaponLadderRecipeWiringTest {

    private static final String RECIPES = "data/duality/recipes/";

    /** The four cost tiers, in the order the ladder climbs them. */
    private enum Tier {
        MEDIUM, HIGH, VERY_HIGH, EXTREME
    }

    /** The alignment a weapon belongs to, which decides which pieces its recipe is allowed to spend. */
    private enum Faction {
        LIGHT, DARKNESS, BALANCE,
        /**
         * Godslayer's Pride alone. It is drawn on the Darkness palette but its recipe spends both pieces
         * and both second-order cores, which is the mythic being the mythic: fifteen names, taken from
         * every side there is. It is held to the Balance rule rather than the Darkness one, deliberately.
         */
        MYTHIC
    }

    /**
     * The tier each weapon's own javadoc names, and the faction whose sprite generator draws it.
     *
     * <p>Pinned here rather than parsed out of the weapon classes. The javadoc phrasing is prose — "the
     * lowest total in the High tier", "which is where a second High-tier recipe belongs" — and a scanner
     * over English would be the least trustworthy part of this suite. The faction half of the table is
     * cross-checked against the generators by {@link #factionsMatchTheSpritesThatWereDrawn()}, so it
     * cannot drift from the art without failing.
     */
    private static final Map<String, Tier> TIER = new LinkedHashMap<>();

    private static final Map<String, Faction> FACTION = new LinkedHashMap<>();

    static {
        weapon("astral_fang", Tier.MEDIUM, Faction.LIGHT);
        weapon("stormchain", Tier.MEDIUM, Faction.LIGHT);

        // Registers as leviathan_fang, singular, while its tooltip keys are the possessive
        // leviathans_fang. The recipe file has to match the registry id, not the tooltip prefix.
        weapon("leviathan_fang", Tier.HIGH, Faction.LIGHT);
        weapon("thunderheart", Tier.HIGH, Faction.LIGHT);
        weapon("umbral_edge", Tier.HIGH, Faction.DARKNESS);
        weapon("soulreaper", Tier.HIGH, Faction.DARKNESS);
        weapon("abyssal_cleaver", Tier.HIGH, Faction.DARKNESS);
        weapon("everguard", Tier.HIGH, Faction.BALANCE);
        weapon("bloodfire_reaver", Tier.HIGH, Faction.BALANCE);

        weapon("voidforged_aegis", Tier.VERY_HIGH, Faction.BALANCE);
        weapon("godslayers_pride", Tier.EXTREME, Faction.MYTHIC);
    }

    private static void weapon(String id, Tier tier, Faction faction) {
        TIER.put(id, tier);
        FACTION.put(id, faction);
    }

    /**
     * The progression pinch points, and how deep each one sits in the chain.
     *
     * <p>These are the items whose presence in a chain <em>is</em> the tier. Greater Essence is two raw
     * pieces; the Artifact Core is built on Greater Essence; the Divine and Corrupted Cores are each built
     * on an Artifact Core; the Eclipse Fragment consumes both of those plus a third Artifact Core. The
     * numbers are that ordering, and {@link #gateDepthsMatchTheShippedChain()} re-derives every one of
     * them from the recipe files rather than trusting the table.
     *
     * <p>Depth of an ordinary material is zero, which is what makes "the deepest gate this chain reaches"
     * a usable measure of tier: side ingredients cannot inflate it. A naive longest-path depth can, and
     * did — {@code lightning_orb} has a four-link chain behind it while being a cheap crafted trinket, so
     * by longest path the Stormchain outranked the Voidforged Aegis.
     */
    private static final Map<String, Integer> GATE = Map.of(
            "duality:greater_essence", 1,
            "duality:artifact_core", 2,
            "duality:divine_core", 3,
            "duality:corrupted_core", 3,
            "duality:eclipse_fragment", 4);

    /** Items dropped directly in Java by Hidden Hunters Lucen & Vesper rather than JSON loot tables. */
    private static final Set<String> JAVA_MOB_DROPS = Set.of(
            "duality:dawnblade_sigil",
            "duality:dusk_fletching");

    /** Weapons that are direct upgrades of an earlier crafted weapon in the ladder (v3.0.0 Pillar 4.3/6.1). */
    private static final Map<String, String> WEAPON_PRECURSOR = Map.of(
            "leviathan_fang", "duality:astral_fang",
            "bloodfire_reaver", "duality:umbral_edge",
            "godslayers_pride", "duality:abyssal_cleaver");

    /** The deepest gate a tier is allowed to reach, and the shallowest it must reach. */
    private static int gateDepthOf(Tier tier) {
        return switch (tier) {
            case MEDIUM -> 1;
            case HIGH -> 2;
            case VERY_HIGH -> 3;
            case EXTREME -> 3; // v3.0.0: godslayers_pride gates on corrupted_core + sovereign_echo_heart + abyssal_cleaver
        };
    }

    // ------------------------------------------------------------------
    // The recipes exist and produce what they are named after
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every one of the eleven weapons is crafted by exactly one recipe named after it")
    void everyWeaponHasOneRecipe() throws IOException {
        Map<String, List<String>> producers = producers();

        for (String id : TIER.keySet()) {
            JsonObject recipe = json(RECIPES + id + ".json");

            assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString(),
                    id + ".json is not a shaped recipe, so the grid layout in it means nothing");
            assertEquals("duality:" + id, recipe.getAsJsonObject("result").get("item").getAsString(),
                    id + ".json produces something other than " + id + ", which is the one mistake a "
                            + "recipe file can make that leaves both items looking fine in isolation");

            // Two files producing the same weapon is not an error at load; it is two recipes in the
            // book, and whichever one the player finds first is the price they pay.
            List<String> mine = producers.getOrDefault("duality:" + id, List.of());
            assertEquals(List.of(id + ".json"), mine,
                    "duality:" + id + " is produced by " + mine + " rather than by " + id
                            + ".json alone, so the tier this suite checks is only one of its prices");
        }
    }

    @Test
    @DisplayName("Every ingredient of the eleven is something a player can actually get")
    void everyIngredientIsObtainable() throws IOException {
        // Scoped to these eleven on purpose. Nine registered materials -- void_shard, celestial_ingot,
        // abyssal_forge_core, chrono_fragment, aetheric_weave, titanium_plate, soul_infused_leather,
        // withered_heart and dragon_soul -- have neither a recipe nor a loot source, and forty-odd
        // pre-existing recipes consume them, so the same sweep run over the whole folder would fail on
        // work this change did not touch. Widening it is a separate job; letting these eleven join that
        // pile is not.
        Set<String> craftable = producers().keySet();
        Set<String> dropped = lootSourced();

        Map<String, Set<String>> unreachable = new TreeMap<>();
        for (String id : TIER.keySet()) {
            for (String ingredient : ingredientsOf(json(RECIPES + id + ".json"))) {
                if (!ingredient.startsWith("duality:")) {
                    continue;   // vanilla
                }
                if (!craftable.contains(ingredient) && !dropped.contains(ingredient)) {
                    unreachable.computeIfAbsent(id, k -> new TreeSet<>()).add(ingredient);
                }
            }
        }

        assertTrue(unreachable.isEmpty(),
                "These weapons cost materials that have neither a recipe nor a loot source, which makes "
                        + "the weapon itself uncraftable no matter how the grid reads: " + unreachable);
    }

    // ------------------------------------------------------------------
    // The ladder
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The gate items sit where the table says they sit, re-derived from the recipes")
    void gateDepthsMatchTheShippedChain() throws IOException {
        // Deriving the gate ordering from the chain and then using it to judge the chain would only prove
        // the files agree with themselves. So the ordering is pinned in GATE and checked here: each gate
        // must be exactly one deeper than the deepest gate it consumes.
        Map<String, Set<String>> chain = closures();

        for (Map.Entry<String, Integer> entry : new TreeMap<>(GATE).entrySet()) {
            String gate = entry.getKey();
            Set<String> below = chain.get(gate);
            assertNotNull(below, gate + " has no recipe at all, so it cannot be a gate anything passes");

            int deepest = 0;
            String deepestGate = "nothing";
            for (String ingredient : below) {
                Integer depth = GATE.get(ingredient);
                if (depth != null && depth > deepest) {
                    deepest = depth;
                    deepestGate = ingredient;
                }
            }

            assertEquals(entry.getValue(), deepest + 1,
                    gate + " is pinned at depth " + entry.getValue() + " but the deepest gate under it "
                            + "is " + deepestGate + " at " + deepest + ", so the ladder in GATE no "
                            + "longer describes the chain that ships");
        }
    }

    @Test
    @DisplayName("Each tier reaches exactly the gate depth its tier is defined by")
    void tiersStayOnTheirOwnSideOfTheGate() throws IOException {
        Map<String, Set<String>> chain = closures();

        for (Map.Entry<String, Tier> entry : TIER.entrySet()) {
            String id = entry.getKey();
            Tier tier = entry.getValue();
            int expected = gateDepthOf(tier);

            int reached = 0;
            String deepest = "nothing";
            for (String ingredient : chain.getOrDefault("duality:" + id, Set.of())) {
                Integer depth = GATE.get(ingredient);
                if (depth != null && depth > reached) {
                    reached = depth;
                    deepest = ingredient;
                }
            }

            assertEquals(expected, reached,
                    id + " is a " + tier + " weapon, which is a claim that the deepest gate in its whole "
                            + "chain sits at depth " + expected + ". The deepest it actually reaches is "
                            + deepest + " at depth " + reached + ". Tier is a property of the transitive "
                            + "chain, not of the grid -- one substituted ingredient moves it.");
        }
    }

    @Test
    @DisplayName("The Medium pair never touches an Artifact Core, however far down you look")
    void mediumStaysBelowTheCore() throws IOException {
        // Stated separately from the depth check even though the depth check subsumes it, because this is
        // the specific thing that went wrong, and a failure message naming the Core is worth more to
        // whoever hits it next than one naming a number.
        Map<String, Set<String>> chain = closures();

        for (Map.Entry<String, Tier> entry : TIER.entrySet()) {
            if (entry.getValue() != Tier.MEDIUM) {
                continue;
            }
            Set<String> below = chain.getOrDefault("duality:" + entry.getKey(), Set.of());
            assertFalse(below.contains("duality:artifact_core"),
                    entry.getKey() + " is Medium tier, but an Artifact Core turns up somewhere in its "
                            + "chain. Every other branch of progression pays for that Core; a Medium "
                            + "weapon sitting behind one is priced as a High weapon while being "
                            + "described as a cheap one.");
        }
    }

    @Test
    @DisplayName("The two deepest recipes are distinct endgame gates")
    void theTopTwoAreDistinguishedByDepth() throws IOException {
        // v3.0.0: voidforged_aegis fills all nine cells with both second-order cores, while
        // godslayers_pride upgrades abyssal_cleaver with corrupted_core, abyssal_ingot, dusk_fletching
        // and the Sovereign boss drop sovereign_echo_heart (7 cells).
        JsonObject aegisRecipe = json(RECIPES + "voidforged_aegis.json");
        JsonObject prideRecipe = json(RECIPES + "godslayers_pride.json");
        assertEquals(9, cells(aegisRecipe), "voidforged_aegis no longer fills the grid");
        assertEquals(7, cells(prideRecipe), "godslayers_pride should use the 7-slot v3.0.0 upgrade shape");

        Set<String> prideGrid = ingredientsOf(prideRecipe);
        assertTrue(prideGrid.contains("duality:abyssal_cleaver"),
                "godslayers_pride should upgrade duality:abyssal_cleaver");
        assertTrue(prideGrid.contains("duality:sovereign_echo_heart"),
                "godslayers_pride should be gated by duality:sovereign_echo_heart");
        assertTrue(closures().get("duality:godslayers_pride").contains("duality:corrupted_core"),
                "godslayers_pride must reach duality:corrupted_core");
    }

    @Test
    @DisplayName("Non-upgrade item counts climb with the tier; upgrade recipes stay at least five cells")
    void itemCountsClimbWithTheTier() throws IOException {
        Map<Tier, Set<Integer>> nonUpgradeCounts = new TreeMap<>();
        for (Map.Entry<String, Tier> entry : TIER.entrySet()) {
            String id = entry.getKey();
            int filled = cells(json(RECIPES + id + ".json"));
            if (WEAPON_PRECURSOR.containsKey(id)) {
                assertTrue(filled >= 5, id + " upgrade recipe should fill at least 5 cells, found " + filled);
            } else {
                nonUpgradeCounts.computeIfAbsent(entry.getValue(), k -> new TreeSet<>()).add(filled);
            }
        }

        nonUpgradeCounts.forEach((tier, sizes) -> assertEquals(1, sizes.size(),
                "The non-upgrade " + tier + " weapons cost " + sizes + " items respectively. A tier whose "
                        + "recipes disagree on size is not a tier a player can read off the grid."));

        int previous = 0;
        for (Tier tier : Tier.values()) {
            Set<Integer> sizes = nonUpgradeCounts.get(tier);
            if (sizes == null) {
                continue;
            }
            int size = sizes.iterator().next();
            assertTrue(size >= previous,
                    tier + " costs " + size + " items where the tier below it costs " + previous);
            previous = size;
        }
    }

    // ------------------------------------------------------------------
    // Alignment
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Each weapon spends the pieces of the faction it was drawn for")
    void recipesSpendTheirOwnFactionsPieces() throws IOException {
        Map<String, Set<String>> chain = closures();
        for (Map.Entry<String, Faction> entry : FACTION.entrySet()) {
            String id = entry.getKey();
            Set<String> grid = ingredientsOf(json(RECIPES + id + ".json"));
            // Upgrade-chain weapons inherit faction pieces through their crafted weapon precursor;
            // base recipes must carry them directly on the crafting grid.
            Set<String> scope = WEAPON_PRECURSOR.containsKey(id)
                    ? chain.getOrDefault("duality:" + id, Set.of())
                    : grid;
            boolean light = scope.contains("duality:light_piece");
            boolean dark = scope.contains("duality:dark_piece");

            switch (entry.getValue()) {
                case LIGHT -> {
                    assertTrue(light, id + " is a Light weapon whose recipe spends no light_piece");
                    assertFalse(grid.contains("duality:dark_piece"),
                            id + " is a Light weapon but its recipe grid spends a dark_piece");
                }
                case DARKNESS -> {
                    assertTrue(dark, id + " is a Darkness weapon whose recipe spends no dark_piece");
                    assertFalse(grid.contains("duality:light_piece"),
                            id + " is a Darkness weapon but its recipe grid spends a light_piece");
                }
                // Balance in this mod is not halfway between the two, it is both at once -- the same
                // reasoning BalanceWeaponTextureGenerator gives for those three sprites being the only
                // ones that carry two accent colours. Their recipes say it too.
                case BALANCE, MYTHIC -> assertTrue(light && dark,
                        id + " spends light_piece=" + light + " dark_piece=" + dark + ", but a Balance "
                                + "recipe costs both sides or it is not a Balance recipe");
            }
        }
    }

    @Test
    @DisplayName("The pinned factions are the factions the sprites were actually drawn on")
    void factionsMatchTheSpritesThatWereDrawn() throws IOException {
        // The generators are where alignment is declared in this repo: there is no faction field on these
        // items in Java, so the palette a sprite was stamped with is the only statement of it. Reading it
        // back here keeps the recipe rule above from drifting away from the art it is meant to follow.
        Map<String, Faction> generators = Map.of(
                "LightWeaponTextureGenerator", Faction.LIGHT,
                "DarknessWeaponTextureGenerator", Faction.DARKNESS,
                "BalanceWeaponTextureGenerator", Faction.BALANCE,
                "GodslayersPrideTextureGenerator", Faction.MYTHIC);

        Map<String, Set<Faction>> drawn = new TreeMap<>();
        for (Map.Entry<String, Faction> entry : generators.entrySet()) {
            String source = testSource("com/ember/duality/" + entry.getKey() + ".java");
            for (String id : TIER.keySet()) {
                if (source.contains("write(\"" + id + "\"")) {
                    drawn.computeIfAbsent(id, k -> new TreeSet<>()).add(entry.getValue());
                }
            }
        }

        for (String id : TIER.keySet()) {
            Set<Faction> found = drawn.get(id);
            assertNotNull(found, id + " has a recipe and a tier but no generator draws its sprite");
            assertEquals(1, found.size(),
                    id + " is stamped by more than one faction palette: " + found);
            assertEquals(FACTION.get(id), found.iterator().next(),
                    id + " is pinned as " + FACTION.get(id) + " here but drawn on the "
                            + found.iterator().next() + " palette, so its recipe is being judged against "
                            + "an alignment its own sprite disagrees with");
        }
    }

    // ------------------------------------------------------------------
    // Reading the recipe folder
    // ------------------------------------------------------------------

    /** Every {@code item} named anywhere in a recipe's ingredient tree, with the result removed. */
    private static Set<String> ingredientsOf(JsonObject recipe) {
        Set<String> items = new HashSet<>();
        collect(recipe, items, true);
        JsonObject result = recipe.getAsJsonObject("result");
        if (result != null && result.has("item")) {
            items.remove(result.get("item").getAsString());
        }
        return items;
    }

    private static void collect(Object node, Set<String> items, boolean skipResult) {
        if (node instanceof JsonObject object) {
            for (Map.Entry<String, com.google.gson.JsonElement> entry : object.entrySet()) {
                if (skipResult && entry.getKey().equals("result")) {
                    continue;
                }
                if (entry.getKey().equals("item") && entry.getValue().isJsonPrimitive()) {
                    items.add(entry.getValue().getAsString());
                } else {
                    collect(entry.getValue(), items, false);
                }
            }
        } else if (node instanceof com.google.gson.JsonArray array) {
            array.forEach(element -> collect(element, items, false));
        }
    }

    /** How many grid cells a shaped recipe fills. */
    private static int cells(JsonObject recipe) {
        int filled = 0;
        for (var row : recipe.getAsJsonArray("pattern")) {
            for (char c : row.getAsString().toCharArray()) {
                if (c != ' ') {
                    filled++;
                }
            }
        }
        return filled;
    }

    /** Item id to the recipe files that produce it, so a second producer cannot hide. */
    private static Map<String, List<String>> producers() throws IOException {
        Map<String, List<String>> out = new TreeMap<>();
        for (String name : recipeFiles()) {
            JsonObject recipe = json(RECIPES + name);
            JsonObject result = recipe.getAsJsonObject("result");
            if (result != null && result.has("item")) {
                out.computeIfAbsent(result.get("item").getAsString(), k -> new ArrayList<>()).add(name);
            }
        }
        out.values().forEach(java.util.Collections::sort);
        return out;
    }

    /**
     * Item id to everything reachable underneath it through recipes, transitively.
     *
     * <p>Breadth-first with a visited set, because the folder is not guaranteed acyclic — a recipe that
     * upgrades an item into a better copy of itself would otherwise spin here forever.
     */
    private static Map<String, Set<String>> closures() throws IOException {
        Map<String, List<String>> byResult = producers();
        Map<String, Set<String>> direct = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : byResult.entrySet()) {
            Set<String> ingredients = new HashSet<>();
            for (String file : entry.getValue()) {
                ingredients.addAll(ingredientsOf(json(RECIPES + file)));
            }
            direct.put(entry.getKey(), ingredients);
        }

        Map<String, Set<String>> out = new TreeMap<>();
        for (String item : direct.keySet()) {
            Set<String> seen = new TreeSet<>();
            Deque<String> queue = new ArrayDeque<>(direct.get(item));
            while (!queue.isEmpty()) {
                String next = queue.removeFirst();
                if (!seen.add(next)) {
                    continue;
                }
                direct.getOrDefault(next, Set.of()).forEach(queue::addLast);
            }
            out.put(item, seen);
        }
        return out;
    }

    /** Every duality item id named anywhere in a loot modifier, loot table, or Java mob drop. */
    private static Set<String> lootSourced() throws IOException {
        Set<String> out = new TreeSet<>(JAVA_MOB_DROPS);
        for (String directory : new String[]{"data/duality/loot_modifiers", "data/duality/loot_tables"}) {
            for (Path file : filesUnder(directory)) {
                String text = Files.readString(file);
                int at = 0;
                while ((at = text.indexOf("\"duality:", at)) >= 0) {
                    int end = text.indexOf('"', at + 1);
                    if (end < 0) {
                        break;
                    }
                    out.add(text.substring(at + 1, end));
                    at = end;
                }
            }
        }
        assertFalse(out.isEmpty(), "No loot sources found on the classpath at all");
        return out;
    }

    private static List<String> recipeFiles() throws IOException {
        List<String> names = new ArrayList<>();
        for (Path file : filesUnder("data/duality/recipes")) {
            if (file.getFileName().toString().endsWith(".json")) {
                names.add(file.getFileName().toString());
            }
        }
        assertFalse(names.isEmpty(), "No recipe files found on the classpath at all");
        return names;
    }

    /** Every file under a packaged resource directory, at any depth. */
    private static List<Path> filesUnder(String directory) throws IOException {
        URL url = WeaponLadderRecipeWiringTest.class.getClassLoader().getResource(directory);
        assertNotNull(url, "Missing resource directory: " + directory);

        Path root;
        try {
            root = Path.of(url.toURI());
        } catch (URISyntaxException | java.nio.file.FileSystemNotFoundException e) {
            throw new IOException("Cannot walk resource directory " + directory, e);
        }

        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile).forEach(files::add);
        }
        return files;
    }

    /** A test source file as text, for reading what the sprite generators declare. */
    private static String testSource(String path) throws IOException {
        Path file = Path.of("src", "test", "java").resolve(path);
        assertTrue(Files.exists(file), "Missing test source: " + file);
        return Files.readString(file);
    }
}
