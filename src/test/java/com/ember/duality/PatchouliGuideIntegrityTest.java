package com.ember.duality;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Section R area 16 — whether the shipped Duality Guide is a book Patchouli can actually render.
 *
 * <p>Every failure mode here is silent in the same way {@link ShippedJsonIntegrityTest} describes.
 * Patchouli loads the book during resource reload and logs what it cannot resolve; the player simply
 * gets a book with a missing entry, a blank category, a missing-model icon, an empty recipe frame, or a
 * literal {@code $(k:duality.open_codex)} printed on the page. Nothing fails the build, and nothing in
 * a normal play session points at the file responsible.
 *
 * <p>One check goes past structure and into content. A {@code patchouli:crafting} page renders the real
 * recipe grid beside prose that describes it, and the two drift independently: the guide claimed "Four
 * Void Crystals" for a recipe that consumes two. So where a page states a quantity for an ingredient,
 * that quantity is checked against the recipe. Pages that describe an ingredient without counting it
 * are left alone — the grid is on the page, so silence is not an error, only a wrong number is.
 */
class PatchouliGuideIntegrityTest {

    private static final String BOOK_ID = "duality_guide";
    private static final String CONTENT = "assets/duality/patchouli_books/" + BOOK_ID + "/en_us";
    private static final String BOOK_DEFINITION = "data/duality/patchouli_books/" + BOOK_ID + "/book.json";
    private static final String RECIPES = "data/duality/recipes";

    /** {@code $(k:name)} — Patchouli resolves these against a live {@code KeyMapping} named {@code key.name}. */
    private static final Pattern KEYBIND_MACRO = Pattern.compile("\\$\\(k:([^)]+)\\)");

    /** A well-formed macro: {@code $(} … no nested parens … {@code )}. */
    private static final Pattern MACRO = Pattern.compile("\\$\\([^()]*\\)");

    /**
     * Keybinds owned by other mods or by vanilla. Their existence is not this mod's to guarantee, but
     * the spelling is: these are the exact names Curios and vanilla register.
     */
    private static final Set<String> EXTERNAL_KEYBINDS = Set.of("sneak", "curios.open.desc");

    private static final Map<String, Integer> NUMBER_WORDS = new LinkedHashMap<>();

    static {
        NUMBER_WORDS.put("a", 1);
        NUMBER_WORDS.put("an", 1);
        NUMBER_WORDS.put("one", 1);
        NUMBER_WORDS.put("two", 2);
        NUMBER_WORDS.put("three", 3);
        NUMBER_WORDS.put("four", 4);
        NUMBER_WORDS.put("five", 5);
        NUMBER_WORDS.put("six", 6);
        NUMBER_WORDS.put("seven", 7);
        NUMBER_WORDS.put("eight", 8);
        NUMBER_WORDS.put("nine", 9);
        NUMBER_WORDS.put("ten", 10);
    }

    // ═══════════════════════════════════════════
    // RESOURCE ACCESS
    // ═══════════════════════════════════════════

    /** Same derivation {@link ShippedJsonIntegrityTest} uses, so this works from build/resources/main. */
    private static Path resourceRoot() throws URISyntaxException {
        URL anchor = PatchouliGuideIntegrityTest.class.getClassLoader()
                .getResource("assets/duality/sounds.json");
        assertNotNull(anchor, "assets/duality/sounds.json is not on the test classpath");
        return Path.of(anchor.toURI()).getParent().getParent().getParent();
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<Path> jsonUnder(String relativeDir) throws IOException, URISyntaxException {
        Path dir = resourceRoot().resolve(relativeDir);
        assertTrue(Files.isDirectory(dir), relativeDir + " is missing from the shipped resources");
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
        }
    }

    private static List<Path> entries() throws IOException, URISyntaxException {
        return jsonUnder(CONTENT + "/entries");
    }

    private static List<Path> categories() throws IOException, URISyntaxException {
        return jsonUnder(CONTENT + "/categories");
    }

    /** Short label for failure messages: {@code entries/mechanics/elites.json}. */
    private static String label(Path file) throws URISyntaxException {
        return resourceRoot().resolve(CONTENT).relativize(file).toString().replace('\\', '/');
    }

    private static boolean itemModelExists(String itemId) throws URISyntaxException {
        String[] parts = itemId.split(":", 2);
        String namespace = parts.length == 2 ? parts[0] : "minecraft";
        String path = parts.length == 2 ? parts[1] : parts[0];
        return Files.isRegularFile(resourceRoot()
                .resolve("assets/" + namespace + "/models/item/" + path + ".json"));
    }

    // ═══════════════════════════════════════════
    // STRUCTURE
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The book definition declares what Patchouli needs to build the book")
    void bookDefinitionIsComplete() throws IOException, URISyntaxException {
        Path file = resourceRoot().resolve(BOOK_DEFINITION);
        assertTrue(Files.isRegularFile(file),
                BOOK_DEFINITION + " is missing — Patchouli reads book.json from data/, not assets/, "
                        + "and without it the whole book is absent with no error the player can see");
        JsonObject book = json(file);
        for (String required : List.of("name", "landing_text", "version")) {
            assertTrue(book.has(required), "book.json must declare " + required);
        }
        assertFalse(book.get("name").getAsString().isBlank(), "book.json name must not be blank");

        // The book item renders with this model. A missing one is the purple-and-black cube.
        if (book.has("model")) {
            String model = book.get("model").getAsString();
            String[] parts = model.split(":", 2);
            String namespace = parts.length == 2 ? parts[0] : "minecraft";
            String path = parts.length == 2 ? parts[1] : parts[0];
            assertTrue(Files.isRegularFile(resourceRoot()
                            .resolve("assets/" + namespace + "/models/item/" + path + ".json")),
                    "book.json model " + model + " has no shipped item model");
        }
    }

    @Test
    @DisplayName("The book claims no creative tab of its own, so it is listed exactly once")
    void bookDeclaresNoCreativeTabOfItsOwn() throws IOException, URISyntaxException {
        JsonObject book = json(resourceRoot().resolve(BOOK_DEFINITION));
        assertFalse(book.has("creative_tab"),
                "book.json must not declare creative_tab. Patchouli places the book itself when it finds "
                        + "that field, and ModCreativeTab already lists the same stack in section 7 — so "
                        + "declaring it puts two copies of one book in two tabs, which reads to a player "
                        + "as a duplicated item. The book is granted on first join and listed in the "
                        + "Duality tab either way, so the field buys nothing.");
    }

    @Test
    @DisplayName("Every category declares a name, description, icon and sort position")
    void categoriesAreComplete() throws IOException, URISyntaxException {
        List<Path> files = categories();
        assertFalse(files.isEmpty(), "the guide ships no categories");

        Set<Integer> sortnums = new TreeSet<>();
        for (Path file : files) {
            JsonObject cat = json(file);
            String where = label(file);
            for (String required : List.of("name", "description", "icon", "sortnum")) {
                assertTrue(cat.has(required), where + " must declare " + required);
            }
            assertFalse(cat.get("name").getAsString().isBlank(), where + " name must not be blank");
            assertFalse(cat.get("description").getAsString().isBlank(),
                    where + " description must not be blank — it is the subtitle on the landing page");
            String icon = cat.get("icon").getAsString();
            if (icon.startsWith("duality:")) {
                assertTrue(itemModelExists(icon), where + " icon " + icon + " has no shipped item model");
            }
            assertTrue(sortnums.add(cat.get("sortnum").getAsInt()),
                    where + " reuses sortnum " + cat.get("sortnum")
                            + " — categories with equal sort positions order unpredictably");
        }
    }

    @Test
    @DisplayName("Every entry declares its fields and points at a category that exists")
    void entriesAreCompleteAndCategorised() throws IOException, URISyntaxException {
        Set<String> known = new TreeSet<>();
        for (Path file : categories()) {
            known.add("duality:" + file.getFileName().toString().replace(".json", ""));
        }

        List<Path> files = entries();
        assertFalse(files.isEmpty(), "the guide ships no entries");

        for (Path file : files) {
            JsonObject entry = json(file);
            String where = label(file);
            for (String required : List.of("name", "category", "icon", "sortnum", "pages")) {
                assertTrue(entry.has(required), where + " must declare " + required);
            }
            assertFalse(entry.get("name").getAsString().isBlank(), where + " name must not be blank");

            String category = entry.get("category").getAsString();
            assertTrue(known.contains(category),
                    where + " is filed under " + category + ", which ships no category file — "
                            + "Patchouli drops such an entry and the book loses the page silently. "
                            + "Known: " + known);

            // Convention, not a Patchouli rule: the folder mirrors the category. A mismatch means an
            // entry was moved without its category being updated, which is invisible in the book.
            String folder = file.getParent().getFileName().toString();
            assertEquals("duality:" + folder, category,
                    where + " sits in the " + folder + " folder but claims " + category);

            String icon = entry.get("icon").getAsString();
            if (icon.startsWith("duality:")) {
                assertTrue(itemModelExists(icon), where + " icon " + icon + " has no shipped item model");
            }

            JsonArray pages = entry.getAsJsonArray("pages");
            assertFalse(pages.isEmpty(), where + " declares no pages");
        }
    }

    @Test
    @DisplayName("Entry sort positions run 0..n-1 within each category, with no gaps or ties")
    void entrySortNumbersAreContiguous() throws IOException, URISyntaxException {
        Map<String, List<Integer>> byCategory = new TreeMap<>();
        for (Path file : entries()) {
            JsonObject entry = json(file);
            byCategory.computeIfAbsent(entry.get("category").getAsString(), k -> new ArrayList<>())
                    .add(entry.get("sortnum").getAsInt());
        }
        for (Map.Entry<String, List<Integer>> e : byCategory.entrySet()) {
            List<Integer> sorted = e.getValue().stream().sorted().toList();
            List<Integer> expected = new ArrayList<>();
            for (int i = 0; i < sorted.size(); i++) {
                expected.add(i);
            }
            assertEquals(expected, sorted,
                    e.getKey() + " sort positions are " + sorted + " — a tie orders unpredictably and a "
                            + "gap means an entry was removed or misfiled");
        }
    }

    @Test
    @DisplayName("Every page declares a type, and no text page is blank")
    void pagesAreWellFormed() throws IOException, URISyntaxException {
        for (Path file : entries()) {
            JsonArray pages = json(file).getAsJsonArray("pages");
            String where = label(file);
            for (int i = 0; i < pages.size(); i++) {
                JsonObject page = pages.get(i).getAsJsonObject();
                assertTrue(page.has("type"), where + " page " + i + " declares no type");
                String type = page.get("type").getAsString();
                assertTrue(type.startsWith("patchouli:"),
                        where + " page " + i + " type '" + type + "' is not a Patchouli page type");
                if ("patchouli:text".equals(type)) {
                    assertTrue(page.has("text") && !page.get("text").getAsString().isBlank(),
                            where + " page " + i + " is a text page with no text");
                }
            }
        }
    }

    // ═══════════════════════════════════════════
    // MACROS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Every formatting macro is closed, so none renders as literal text")
    void macrosAreWellFormed() throws IOException, URISyntaxException {
        List<String> offenders = new ArrayList<>();
        for (Path file : allGuideFiles()) {
            String where = label(file);
            for (Map.Entry<String, String> text : textsOf(json(file)).entrySet()) {
                String body = text.getValue();
                int opened = countOccurrences(body, "$(");
                long closed = MACRO.matcher(body).results().count();
                if (opened != closed) {
                    offenders.add(where + " " + text.getKey() + ": " + opened
                            + " macro openings but " + closed + " well-formed macros");
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "An unclosed $( prints verbatim on the page instead of formatting: " + offenders);
    }

    @Test
    @DisplayName("Every keybind macro names a keybind this mod actually registers")
    void keybindMacrosResolve() throws IOException, URISyntaxException {
        // Patchouli turns $(k:foo) into a lookup for a KeyMapping named "key.foo". An unmatched name
        // renders as the literal macro text.
        String keybindSources = readKeybindSources();
        String lang = Files.readString(resourceRoot().resolve("assets/duality/lang/en_us.json"),
                StandardCharsets.UTF_8);

        Set<String> used = new TreeSet<>();
        for (Path file : allGuideFiles()) {
            for (String body : textsOf(json(file)).values()) {
                Matcher m = KEYBIND_MACRO.matcher(body);
                while (m.find()) {
                    used.add(m.group(1));
                }
            }
        }
        assertFalse(used.isEmpty(), "no $(k:...) macros found — did the guide stop referencing keybinds?");

        List<String> unresolved = new ArrayList<>();
        List<String> untranslated = new ArrayList<>();
        for (String name : used) {
            if (EXTERNAL_KEYBINDS.contains(name)) {
                continue;
            }
            String mappingName = "key." + name;
            if (!keybindSources.contains('"' + mappingName + '"')) {
                unresolved.add(name);
            }
            if (!lang.contains('"' + mappingName + '"')) {
                untranslated.add(name);
            }
        }
        assertTrue(unresolved.isEmpty(),
                "These $(k:...) macros name no registered KeyMapping, so they print verbatim: " + unresolved);
        assertTrue(untranslated.isEmpty(),
                "These keybinds are registered but have no en_us entry, so the page shows the raw key: "
                        + untranslated);
    }

    private static String readKeybindSources() throws IOException {
        StringBuilder sb = new StringBuilder();
        try (Stream<Path> walk = Files.walk(Path.of("src", "main", "java", "com", "ember", "duality"))) {
            for (Path p : walk.filter(p -> p.getFileName().toString().equals("ModKeybinds.java")).toList()) {
                sb.append(Files.readString(p, StandardCharsets.UTF_8)).append('\n');
            }
        }
        assertFalse(sb.isEmpty(), "no ModKeybinds source found");
        return sb.toString();
    }

    // ═══════════════════════════════════════════
    // CRAFTING PAGES AGAINST REAL RECIPES
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Every crafting page points at a recipe the mod ships")
    void craftingPagesReferenceShippedRecipes() throws IOException, URISyntaxException {
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (Path file : entries()) {
            JsonArray pages = json(file).getAsJsonArray("pages");
            for (int i = 0; i < pages.size(); i++) {
                JsonObject page = pages.get(i).getAsJsonObject();
                if (!"patchouli:crafting".equals(page.get("type").getAsString())) {
                    continue;
                }
                for (String key : List.of("recipe", "recipe2")) {
                    if (!page.has(key)) {
                        continue;
                    }
                    checked++;
                    String recipeId = page.get(key).getAsString();
                    if (recipeFile(recipeId) == null) {
                        missing.add(label(file) + " page " + i + " -> " + recipeId);
                    }
                }
            }
        }
        assertTrue(checked > 0, "no crafting pages found — did the guide stop showing recipes?");
        assertTrue(missing.isEmpty(),
                "These crafting pages name recipes that are not shipped, so the page renders an empty "
                        + "grid: " + missing);
    }

    @Test
    @DisplayName("Where a crafting page states a quantity, it is the quantity the recipe consumes")
    void craftingPageQuantitiesMatchTheRecipe() throws IOException, URISyntaxException {
        List<String> wrong = new ArrayList<>();
        int compared = 0;

        for (Path file : entries()) {
            JsonArray pages = json(file).getAsJsonArray("pages");
            for (int i = 0; i < pages.size(); i++) {
                JsonObject page = pages.get(i).getAsJsonObject();
                if (!"patchouli:crafting".equals(page.get("type").getAsString()) || !page.has("recipe")) {
                    continue;
                }
                Path recipe = recipeFile(page.get("recipe").getAsString());
                if (recipe == null) {
                    continue; // reported by craftingPagesReferenceShippedRecipes
                }
                String prose = stripMacros(page.has("text") ? page.get("text").getAsString() : "");
                for (Map.Entry<String, Integer> ingredient : ingredientCounts(json(recipe)).entrySet()) {
                    String name = humanName(ingredient.getKey());
                    List<Integer> stated = statedQuantities(prose, name);
                    if (stated.isEmpty()) {
                        continue; // the page shows the grid; not counting an ingredient is not an error
                    }
                    compared++;
                    if (!stated.contains(ingredient.getValue())) {
                        wrong.add(label(file) + " page " + i + ": text says " + stated + " "
                                + name + ", recipe consumes " + ingredient.getValue());
                    }
                }
            }
        }
        assertTrue(compared > 0, "no crafting-page quantities were compared — did the prose form change?");
        assertTrue(wrong.isEmpty(), "Crafting prose disagrees with the recipe grid beside it: " + wrong);
    }

    /** Resolves a recipe id to its shipped file, or null. */
    private static Path recipeFile(String recipeId) throws URISyntaxException {
        String path = recipeId.contains(":") ? recipeId.split(":", 2)[1] : recipeId;
        Path file = resourceRoot().resolve(RECIPES + "/" + path + ".json");
        return Files.isRegularFile(file) ? file : null;
    }

    /** How many of each ingredient item the recipe consumes. */
    private static Map<String, Integer> ingredientCounts(JsonObject recipe) {
        Map<String, Integer> counts = new TreeMap<>();
        if (recipe.has("pattern") && recipe.has("key")) {
            StringBuilder grid = new StringBuilder();
            for (JsonElement row : recipe.getAsJsonArray("pattern")) {
                grid.append(row.getAsString());
            }
            for (Map.Entry<String, JsonElement> slot : recipe.getAsJsonObject("key").entrySet()) {
                int n = countOccurrences(grid.toString(), slot.getKey());
                for (String id : itemIds(slot.getValue())) {
                    counts.merge(id, n, Integer::sum);
                }
            }
        } else if (recipe.has("ingredients")) {
            for (JsonElement ingredient : recipe.getAsJsonArray("ingredients")) {
                for (String id : itemIds(ingredient)) {
                    counts.merge(id, 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    /** Every concrete item id an ingredient node can be satisfied by. Tags are skipped: unnameable. */
    private static Set<String> itemIds(JsonElement node) {
        Set<String> ids = new TreeSet<>();
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            if (obj.has("item")) {
                ids.add(obj.get("item").getAsString());
            }
            for (Map.Entry<String, JsonElement> child : obj.entrySet()) {
                if (child.getValue().isJsonObject() || child.getValue().isJsonArray()) {
                    ids.addAll(itemIds(child.getValue()));
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray()) {
                ids.addAll(itemIds(child));
            }
        }
        return ids;
    }

    /** {@code duality:ancient_bow_limb} renders in prose as "Ancient Bow Limb". */
    private static String humanName(String itemId) {
        String path = itemId.contains(":") ? itemId.split(":", 2)[1] : itemId;
        StringBuilder sb = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }

    /**
     * Every quantity the prose attaches to this ingredient — "two Void Crystals" yields 2.
     *
     * <p>All of them, not the first: a page may legitimately mention an ingredient twice at different
     * counts, as the Relic of Void page does when it notes that each Void Crystal can itself be built
     * from four Echo Cores. Agreement with any one mention is enough.
     */
    private static List<Integer> statedQuantities(String prose, String ingredientName) {
        Pattern pattern = Pattern.compile(
                "\\b(\\d+|" + String.join("|", NUMBER_WORDS.keySet()) + ")\\s+"
                        + Pattern.quote(ingredientName) + "e?s?\\b",
                Pattern.CASE_INSENSITIVE);
        List<Integer> found = new ArrayList<>();
        Matcher m = pattern.matcher(prose);
        while (m.find()) {
            String token = m.group(1).toLowerCase(Locale.ROOT);
            found.add(token.chars().allMatch(Character::isDigit)
                    ? Integer.parseInt(token)
                    : NUMBER_WORDS.get(token));
        }
        return found;
    }

    // ═══════════════════════════════════════════
    // SHARED HELPERS
    // ═══════════════════════════════════════════

    /** Book definition, categories and entries — everything carrying renderable text. */
    private static List<Path> allGuideFiles() throws IOException, URISyntaxException {
        List<Path> files = new ArrayList<>();
        files.add(resourceRoot().resolve(BOOK_DEFINITION));
        files.addAll(categories());
        files.addAll(entries());
        return files;
    }

    /** Every renderable string in a guide file, keyed by where it came from. */
    private static Map<String, String> textsOf(JsonObject root) {
        Map<String, String> texts = new LinkedHashMap<>();
        for (String key : List.of("landing_text", "description", "text")) {
            if (root.has(key) && root.get(key).isJsonPrimitive()) {
                texts.put(key, root.get(key).getAsString());
            }
        }
        if (root.has("pages")) {
            JsonArray pages = root.getAsJsonArray("pages");
            for (int i = 0; i < pages.size(); i++) {
                JsonObject page = pages.get(i).getAsJsonObject();
                for (String key : List.of("text", "title")) {
                    if (page.has(key) && page.get(key).isJsonPrimitive()) {
                        texts.put("page " + i + " " + key, page.get(key).getAsString());
                    }
                }
            }
        }
        return texts;
    }

    private static String stripMacros(String text) {
        return MACRO.matcher(text).replaceAll(" ");
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int at = haystack.indexOf(needle, from);
            if (at < 0) {
                return count;
            }
            count++;
            from = at + needle.length();
        }
    }
}
