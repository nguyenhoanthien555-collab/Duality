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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the eleven faction weapons' shipped text and assets still describe the weapons that exist.
 *
 * <p>Same constraint and same reasoning as {@link AethernoxBowResourceWiringTest}: shipped resources and
 * Java <em>source</em> only, never a loaded class, because touching an item class headlessly throws
 * {@code ExceptionInInitializerError: Not bootstrapped}.
 *
 * <p>This suite exists because eighty-four translation keys arrived in one go. Every one of them is a
 * literal string on the Java side and a separate literal string in {@code en_us.json}, with nothing but
 * care holding the two together — a key typed one way in the item and another way in the language file
 * compiles, ships, and renders as a raw {@code item.duality.…} identifier in a player's tooltip. An
 * argument count that stops matching is quieter still: the number simply does not appear, or a bare
 * {@code %s} does.
 *
 * <p>Three independent statements of each arity are therefore compared: the count pinned in
 * {@link #ARITY} here, the count the Java call site actually passes, and the count of placeholders in the
 * shipped text. Deriving any one of them from another would only prove a file agrees with itself, which
 * is the failure mode {@link AethernoxBowResourceWiringTest} documents at length.
 */
class WeaponLadderResourceWiringTest {

    /**
     * The weapons as {@code ModItems} registers them, which is what a display name and a model are keyed on.
     *
     * <p>Note {@code leviathan_fang}: its registry id is singular and its tooltip keys are possessive
     * ({@code leviathans_fang}). That is pre-existing and is pinned deliberately by
     * {@link #leviathanFangKeepsBothOfItsSpellings()} rather than quietly normalised here, because
     * renaming half of it is exactly how the whole tooltip block would go missing.
     */
    private static final List<String> REGISTRY_IDS = List.of(
            "astral_fang", "stormchain", "leviathan_fang", "thunderheart",
            "umbral_edge", "soulreaper", "abyssal_cleaver", "godslayers_pride",
            "everguard", "bloodfire_reaver", "voidforged_aegis");

    /** The five sprite stages {@code godslayers_pride.json} swaps between on {@code duality:trophy_stage}. */
    private static final List<String> GODSLAYER_STAGE_MODELS = List.of(
            "godslayers_pride", "godslayers_pride_2", "godslayers_pride_3",
            "godslayers_pride_4", "godslayers_pride_5");

    /**
     * Every translation key the eleven weapons render, and how many arguments each is handed.
     *
     * <p>Pinned rather than derived, for the reason in this class's javadoc. Ordered by weapon so a
     * failure names a weapon a reader can go and open.
     */
    private static final Map<String, Integer> ARITY = new LinkedHashMap<>();

    private static void tip(String item, String leaf, int arity) {
        ARITY.put("item.duality." + item + ".tooltip." + leaf, arity);
    }

    static {
        // --- Light: Astral Fang, Stormchain, Leviathan's Fang, Thunderheart ---
        tip("astral_fang", "title", 0);
        tip("astral_fang", "lore", 0);
        tip("astral_fang", "stacks.header", 1);
        tip("astral_fang", "stacks.speed", 2);
        tip("astral_fang", "stacks.live", 5);
        tip("astral_fang", "stacks.physical", 2);
        tip("astral_fang", "stacks.light", 2);
        tip("astral_fang", "stacks.active_only", 0);
        tip("astral_fang", "light_hit", 1);

        tip("stormchain", "title", 0);
        tip("stormchain", "lore", 0);
        tip("stormchain", "charge", 2);
        tip("stormchain", "gain", 2);
        tip("stormchain", "discharge", 2);
        tip("stormchain", "falloff", 1);
        tip("stormchain", "cooldown", 1);
        tip("stormchain", "no_banking", 0);

        tip("leviathans_fang", "title", 0);
        tip("leviathans_fang", "lore", 0);
        tip("leviathans_fang", "count.header", 1);
        tip("leviathans_fang", "count.true_damage", 3);
        tip("leviathans_fang", "count.pierces", 0);
        tip("leviathans_fang", "count.window", 1);
        tip("leviathans_fang", "count.cooldown", 1);
        tip("leviathans_fang", "count.per_target", 0);

        tip("thunderheart", "title", 0);
        tip("thunderheart", "lore", 0);
        tip("thunderheart", "energize", 2);
        tip("thunderheart", "gain", 2);
        tip("thunderheart", "armed", 0);
        tip("thunderheart", "strike", 1);
        tip("thunderheart", "light", 1);
        tip("thunderheart", "reset", 0);

        // --- Darkness: Umbral Edge, Soulreaper, Abyssal Cleaver, Godslayer's Pride ---
        tip("umbral_edge", "title", 0);
        tip("umbral_edge", "lore", 0);
        tip("umbral_edge", "strike.header", 2);
        tip("umbral_edge", "strike.fraction", 0);
        tip("umbral_edge", "strike.cooldown", 1);
        tip("umbral_edge", "conceal.header", 1);
        tip("umbral_edge", "conceal.assist", 1);
        tip("umbral_edge", "conceal.breaks", 0);

        tip("soulreaper", "title", 0);
        tip("soulreaper", "lore", 0);
        tip("soulreaper", "reap.header", 1);
        tip("soulreaper", "reap.current", 0);
        tip("soulreaper", "souls.header", 3);
        tip("soulreaper", "souls.source", 0);
        tip("soulreaper", "souls.held", 2);
        tip("soulreaper", "reap.heal", 1);
        // The boss-kill announcement, reached through a ternary the same way Godslayer's Pride reaches its own.
        ARITY.put("item.duality.soulreaper.message.soul", 3);
        ARITY.put("item.duality.soulreaper.message.full", 3);

        tip("abyssal_cleaver", "title", 0);
        tip("abyssal_cleaver", "lore", 0);
        tip("abyssal_cleaver", "shred.header", 1);
        tip("abyssal_cleaver", "shred.window", 1);
        tip("abyssal_cleaver", "shred.cooldown", 1);
        tip("abyssal_cleaver", "shred.note", 0);

        tip("godslayers_pride", "title", 0);
        tip("godslayers_pride", "lore", 0);
        tip("godslayers_pride", "progress", 3);
        tip("godslayers_pride", "stage", 2);
        tip("godslayers_pride", "gain.header", 2);
        tip("godslayers_pride", "gain.distinct", 0);
        tip("godslayers_pride", "gain.universal", 0);
        tip("godslayers_pride", "gain.cap", 1);
        // Not tooltip lines: these two are the chat announcement, and they are the one pair in this table
        // reached through a ternary rather than a literal argument. See translatableSites().
        ARITY.put("item.duality.godslayers_pride.message.trophy", 2);
        ARITY.put("item.duality.godslayers_pride.message.complete", 2);

        // --- Balance: Everguard, Bloodfire Reaver, Voidforged Aegis ---
        tip("everguard", "title", 0);
        tip("everguard", "lore", 0);
        tip("everguard", "brace.header", 3);
        tip("everguard", "brace.live", 3);
        tip("everguard", "brace.stats", 0);
        tip("everguard", "brace.reset", 1);
        tip("everguard", "brace.window", 1);
        // The A3 parry line: one argument (PARRY_STACKS), rendered between the window and the note.
        tip("everguard", "brace.parry", 1);
        tip("everguard", "brace.note", 0);

        tip("bloodfire_reaver", "title", 0);
        tip("bloodfire_reaver", "lore", 0);
        tip("bloodfire_reaver", "seething.header", 3);
        tip("bloodfire_reaver", "seething.live", 3);
        tip("bloodfire_reaver", "seething.window", 1);
        // One argument, not two. The stack lifetime moved out to phantom.window when the header stopped
        // claiming a per-stack duration WeaponStacks does not keep -- one expiry covers the whole board.
        tip("bloodfire_reaver", "phantom.header", 1);
        tip("bloodfire_reaver", "phantom.live", 2);
        tip("bloodfire_reaver", "phantom.window", 1);
        tip("bloodfire_reaver", "phantom.armed", 0);
        tip("bloodfire_reaver", "phantom.hit", 2);
        tip("bloodfire_reaver", "phantom.note", 0);
        tip("bloodfire_reaver", "kill", 2);

        tip("voidforged_aegis", "title", 0);
        tip("voidforged_aegis", "lore", 0);
        tip("voidforged_aegis", "ward.header", 2);
        tip("voidforged_aegis", "ward.live", 4);
        tip("voidforged_aegis", "ward.physical", 2);
        tip("voidforged_aegis", "ward.magic", 2);
        // The A3 parry line: one argument (1 + PARRY_BONUS_STACKS), the doubled grant.
        tip("voidforged_aegis", "ward.parry", 1);
        tip("voidforged_aegis", "ward.reset", 1);
        tip("voidforged_aegis", "ward.note", 0);
    }

    /** Key prefixes the pinned table owns, for finding lines nothing renders any more. */
    private static final Set<String> OWNED_PREFIXES = new TreeSet<>();

    static {
        for (String key : ARITY.keySet()) {
            int at = key.indexOf(".tooltip.");
            if (at < 0) {
                at = key.indexOf(".message.");
            }
            OWNED_PREFIXES.add(key.substring(0, at + 1));
        }
    }

    // ------------------------------------------------------------------
    // Text
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every weapon has a display name, so none of them is a raw key in a hotbar")
    void everyWeaponIsNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        for (String id : REGISTRY_IDS) {
            String key = "item.duality." + id;
            assertTrue(lang.has(key), "No display name for " + key);
            assertFalse(lang.get(key).getAsString().isBlank(), key + " is named with blank text");
        }
    }

    @Test
    @DisplayName("Every line has exactly as many placeholders as the weapon passes arguments")
    void placeholdersMatchArgumentCounts() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        ARITY.forEach((key, expected) -> {
            assertTrue(lang.has(key), "No line for " + key + ", so it renders as its own raw key");
            String value = lang.get(key).getAsString();
            assertEquals(expected, placeholders(value),
                    key + " takes " + expected + " arguments but its text has " + placeholders(value)
                            + " placeholders, so a number is dropped or renders raw: " + value);
        });
    }

    @Test
    @DisplayName("ARITY records the argument count the weapon actually passes, not a stale one")
    void arityMatchesWhatTheWeaponActuallyPasses() throws IOException {
        Map<String, Site> sites = translatableSites();

        for (Map.Entry<String, Integer> entry : ARITY.entrySet()) {
            String key = entry.getKey();
            Site site = sites.get(key);
            assertNotNull(site,
                    "Nothing under src/main/java passes " + key + " to Component.translatable. Either the "
                            + "line moved somewhere this scan cannot see it or the key is now assembled from "
                            + "parts; both leave the placeholder check above verifying a key no player ever "
                            + "sees, so fix the call rather than dropping the entry.");
            assertEquals(entry.getValue(), site.arity(),
                    key + " is handed " + site.arity() + " arguments by " + site.file() + " but ARITY says "
                            + entry.getValue() + ", so the placeholder check above is measuring the shipped "
                            + "text against a count the weapon stopped using");
        }
    }

    @Test
    @DisplayName("The key set is exactly the one the weapons render, with nothing stranded")
    void keySetIsExact() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        Set<String> shipped = new TreeSet<>();
        for (String key : lang.keySet()) {
            boolean owned = OWNED_PREFIXES.stream().anyMatch(key::startsWith)
                    && (key.contains(".tooltip.") || key.contains(".message."));
            if (owned) {
                shipped.add(key);
            }
        }

        Set<String> stranded = new TreeSet<>(shipped);
        stranded.removeAll(ARITY.keySet());
        assertTrue(stranded.isEmpty(),
                "Lines nothing renders any more, left behind by a rework: " + stranded);

        Set<String> absent = new TreeSet<>(ARITY.keySet());
        absent.removeAll(shipped);
        assertTrue(absent.isEmpty(), "Lines a weapon renders but no language file defines: " + absent);
    }

    @Test
    @DisplayName("No line mixes bare and indexed placeholders, which reorders arguments silently")
    void noLineMixesOrderedAndIndexedPlaceholders() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        List<String> offenders = new ArrayList<>();
        List<String> gaps = new ArrayList<>();
        for (String key : ARITY.keySet()) {
            String value = lang.get(key).getAsString();
            String stripped = value.replace("%%", "");
            int bare = count(BARE, stripped);
            Set<Integer> indexed = indices(stripped);

            // Minecraft's own formatter accepts both forms, and accepts them in the same string. A string
            // holding both is still a defect: the bare holes consume arguments from a counter the indexed
            // ones do not advance, so adding one line's worth of text can shift every number after it.
            if (bare > 0 && !indexed.isEmpty()) {
                offenders.add(key + ": " + value);
            }
            // "%1$s %3$s" renders the third argument and silently discards the second.
            if (!indexed.isEmpty() && indexed.size() != indexed.stream().max(Integer::compareTo).orElse(0)) {
                gaps.add(key + ": " + value);
            }
        }

        assertTrue(offenders.isEmpty(), "Lines mixing %s with %1$s: " + offenders);
        assertTrue(gaps.isEmpty(), "Lines skipping an argument index, which drops that argument: " + gaps);
    }

    @Test
    @DisplayName("Leviathan's Fang keeps both of its spellings, so neither half is orphaned")
    void leviathanFangKeepsBothOfItsSpellings() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        // Registry id singular, tooltip keys possessive. Renaming one without the other is silent: the
        // display name would fall back to a raw key, or the whole tooltip block would.
        assertTrue(lang.has("item.duality.leviathan_fang"),
                "The display name is keyed on the registry id leviathan_fang, and it is gone");

        long possessive = lang.keySet().stream()
                .filter(key -> key.startsWith("item.duality.leviathans_fang.tooltip.")).count();
        assertEquals(8, possessive,
                "The Fang's tooltip block is keyed on leviathans_fang and should hold eight lines, found "
                        + possessive);

        long singular = lang.keySet().stream()
                .filter(key -> key.startsWith("item.duality.leviathan_fang.tooltip.")).count();
        assertEquals(0, singular,
                "Tooltip lines exist under the singular spelling as well, which means a half-finished "
                        + "rename: the item passes the possessive keys, so these render for nobody");
    }

    // ------------------------------------------------------------------
    // Assets
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every weapon has a model, and every model names a texture that exists")
    void modelsAndTexturesAreWired() throws IOException {
        List<String> models = new ArrayList<>(REGISTRY_IDS);
        models.addAll(GODSLAYER_STAGE_MODELS);

        for (String name : new TreeSet<>(models)) {
            JsonObject model = json("assets/duality/models/item/" + name + ".json");
            JsonObject textures = model.getAsJsonObject("textures");
            assertNotNull(textures, name + "'s model names no textures");

            for (Map.Entry<String, com.google.gson.JsonElement> entry : textures.entrySet()) {
                String reference = entry.getValue().getAsString();
                if (!reference.startsWith("duality:")) {
                    continue;
                }
                String path = "assets/duality/textures/" + reference.substring("duality:".length()) + ".png";
                try (InputStream png = getClass().getClassLoader().getResourceAsStream(path)) {
                    assertNotNull(png, name + "'s model names " + reference + ", which does not exist");
                }
            }
        }
    }

    @Test
    @DisplayName("Godslayer's Pride has one model override per stage its Java actually reaches")
    void trophyStageOverridesCoverEveryStage() throws IOException {
        JsonObject model = json("assets/duality/models/item/godslayers_pride.json");
        JsonArray overrides = model.getAsJsonArray("overrides");
        assertNotNull(overrides, "The mythic has no overrides, so it never changes as trophies are taken");

        // Stage 1 is the base model, so the overrides are stages 2..N. A sixth threshold added in Java with
        // no sixth model is invisible: the item just stops evolving at five and nothing says so.
        // The thresholds live in GodslayerRules (the Minecraft-free home of the Pride's arithmetic);
        // the item class aliases them, so this reads the rules file directly.
        String source = javaSource("com/ember/duality/item/GodslayerRules.java");
        Matcher thresholds = Pattern.compile("STAGE_THRESHOLDS\\s*=\\s*\\{([^}]*)}").matcher(source);
        assertTrue(thresholds.find(), "GodslayerRules no longer declares STAGE_THRESHOLDS as a literal");
        int stages = thresholds.group(1).split(",").length;

        assertEquals(stages - 1, overrides.size(),
                "GodslayersPrideItem reaches " + stages + " stages but the model defines " + overrides.size()
                        + " overrides, so the highest stages render as a lower one");

        Set<Integer> declared = new TreeSet<>();
        for (int i = 0; i < overrides.size(); i++) {
            JsonObject override = overrides.get(i).getAsJsonObject();
            JsonObject predicate = override.getAsJsonObject("predicate");
            assertNotNull(predicate, "An override with no predicate applies to nothing");
            assertTrue(predicate.has("duality:trophy_stage"),
                    "An override keys on " + predicate.keySet() + " rather than duality:trophy_stage, which "
                            + "is the property DefaultProfiles actually registers");
            declared.add(predicate.get("duality:trophy_stage").getAsInt());

            String referenced = override.get("model").getAsString();
            assertTrue(referenced.startsWith("duality:item/"),
                    "An override points outside the mod's own models: " + referenced);
            String name = referenced.substring("duality:item/".length());
            assertTrue(GODSLAYER_STAGE_MODELS.contains(name),
                    "An override points at " + name + ", which is not one of the five authored stages");
        }

        Set<Integer> expected = new TreeSet<>();
        for (int stage = 2; stage <= stages; stage++) {
            expected.add(stage);
        }
        assertEquals(expected, declared, "The override thresholds are not one per stage above the first");
    }

    @Test
    @DisplayName("The trophy_stage property the model reads is the one the client registers")
    void trophyStagePropertyIsRegistered() throws IOException {
        String source = javaSource("com/ember/duality/client/DefaultProfiles.java");
        assertTrue(source.contains("\"trophy_stage\""),
                "Nothing registers a trophy_stage item property, so every override in the model is dead and "
                        + "the mythic renders as stage one forever");
        assertTrue(source.contains("Duality.MOD_ID"),
                "trophy_stage is registered without the mod's namespace, which puts it in minecraft: "
                        + "alongside every other mod's and is not what the model asks for");
    }

    // ------------------------------------------------------------------
    // The true-strike damage type
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A true strike kill reads as a sentence, not as a raw death key")
    void trueStrikeDeathMessagesAreTranslated() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        JsonObject type = json("data/duality/damage_type/true_strike.json");

        // Vanilla builds the key from message_id, and it looks up two of them: the plain one and a
        // ".player" variant when a player dealt the blow. Neither is passed through translatable anywhere
        // in this mod, so nothing else in this suite would notice them missing.
        String messageId = type.get("message_id").getAsString();
        assertEquals("duality.true_strike", messageId,
                "The true strike's message_id moved, so the death messages below are keyed on nothing");

        String plain = "death.attack." + messageId;
        assertTrue(lang.has(plain), "No death message for " + plain);
        assertEquals(1, placeholders(lang.get(plain).getAsString()),
                plain + " must name the victim and nothing else");

        String byPlayer = plain + ".player";
        assertTrue(lang.has(byPlayer), "No player-killer death message for " + byPlayer);
        assertEquals(2, placeholders(lang.get(byPlayer).getAsString()),
                byPlayer + " must name the victim and the killer");
    }

    @Test
    @DisplayName("A true strike bypasses armour, enchantments and resistance -- and nothing else")
    void trueStrikeIsTaggedForExactlyWhatItClaims() throws IOException {
        for (String tag : new String[]{"bypasses_armor", "bypasses_enchantments", "bypasses_resistance"}) {
            JsonArray values = json("data/minecraft/tags/damage_type/" + tag + ".json").getAsJsonArray("values");
            boolean present = false;
            for (int i = 0; i < values.size(); i++) {
                present |= values.get(i).getAsString().equals("duality:true_strike");
            }
            assertTrue(present, "duality:true_strike is not in " + tag + ", so the tooltip overstates it");
        }

        // Deliberately absent, and the mod ships no such tag file at all. The Fang zeroes invulnerableTime
        // around the strike instead, which lands the hit without also making it unblockable by a shield or
        // by a totem's grace window. The check is written for either state so that adding the file for some
        // other damage type does not have to mean adding this one to it.
        String path = "data/minecraft/tags/damage_type/bypasses_invulnerability.json";
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(path)) {
            if (stream != null) {
                JsonArray invulnerable = json(path).getAsJsonArray("values");
                for (int i = 0; i < invulnerable.size(); i++) {
                    assertFalse(invulnerable.get(i).getAsString().equals("duality:true_strike"),
                            "duality:true_strike was added to bypasses_invulnerability. That tag is for "
                                    + "damage no creature can be protected from at all; the strike only "
                                    + "needs the hit tick to be free, which the caller already arranges.");
                }
            }
        }

        assertEquals("never", json("data/duality/damage_type/true_strike.json").get("scaling").getAsString(),
                "The strike scales with difficulty again, so the flat number the tooltip promises is not flat");
    }

    // ------------------------------------------------------------------
    // Placeholder counting
    // ------------------------------------------------------------------

    private static final Pattern BARE = Pattern.compile("%s");
    private static final Pattern INDEXED = Pattern.compile("%(\\d+)\\$s");

    /**
     * How many arguments a translation value consumes.
     *
     * <p>Not {@link AethernoxBowResourceWiringTest#holes} because that counts {@code %s} only, and every
     * multi-argument line in this block is written with indexed placeholders — the house form already used
     * by {@code the_call_of_god.passives.*} — so {@code holes} would report every one of them as zero.
     *
     * <p>{@code %%} is stripped first: it renders as a literal percent and is not an argument. Almost every
     * line here ends in a percentage, so counting those would overstate all of them.
     */
    private static int placeholders(String template) {
        String stripped = template.replace("%%", "");
        Set<Integer> indexed = indices(stripped);
        int highest = indexed.stream().max(Integer::compareTo).orElse(0);
        return count(BARE, stripped) + highest;
    }

    private static Set<Integer> indices(String stripped) {
        Set<Integer> found = new TreeSet<>();
        Matcher matcher = INDEXED.matcher(stripped);
        while (matcher.find()) {
            found.add(Integer.parseInt(matcher.group(1)));
        }
        return found;
    }

    private static int count(Pattern pattern, String stripped) {
        // The bare pattern would also match the tail of "%1$s", so index forms are removed first.
        Matcher matcher = pattern.matcher(INDEXED.matcher(stripped).replaceAll(""));
        int total = 0;
        while (matcher.find()) {
            total++;
        }
        return total;
    }

    // ------------------------------------------------------------------
    // Reading the call sites
    // ------------------------------------------------------------------

    /** One {@code Component.translatable} call: where it is, and how many arguments follow the key. */
    private record Site(String file, int arity) {
    }

    /**
     * Every {@code Component.translatable} call under {@code src/main/java}, indexed by the key it passes.
     *
     * <p>Read from source rather than reflected, for the reason in this class's javadoc. Two details are
     * not incidental:
     *
     * <ul>
     *   <li>Comments are stripped first. Prose contains apostrophes, and an apostrophe in a javadoc is
     *       indistinguishable from the start of a character literal to a scanner this simple — one
     *       sentence mentioning {@code Component.translatable} would otherwise send it looking for a
     *       closing quote that does not exist.</li>
     *   <li>The key is taken as <em>every</em> string literal appearing before the first top-level comma,
     *       not just the first one. {@code GodslayersPrideEvents} selects between its two announcement
     *       keys with a ternary inside the argument list, so a scanner that insisted on a literal
     *       immediately after the parenthesis would find neither of them.</li>
     * </ul>
     */
    private static Map<String, Site> translatableSites() throws IOException {
        Path root = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(root),
                "No such directory: " + root.toAbsolutePath() + ". This suite runs from the project root; "
                        + "if that has changed, the path needs to move with it.");

        Map<String, Site> sites = new TreeMap<>();
        Map<String, List<String>> duplicates = new TreeMap<>();

        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = stripComments(Files.readString(file, StandardCharsets.UTF_8));
                String name = root.relativize(file).toString().replace('\\', '/');

                String anchor = "translatable(";
                for (int at = source.indexOf(anchor); at >= 0; at = source.indexOf(anchor, at + 1)) {
                    scan(source, at + anchor.length(), name, sites, duplicates);
                }
            }
        }

        // A key rendered from two places is not automatically wrong, but it is wrong for anything in ARITY:
        // two call sites can pass different argument counts and only one of them can match the text.
        for (Map.Entry<String, List<String>> entry : duplicates.entrySet()) {
            if (ARITY.containsKey(entry.getKey())) {
                assertEquals(1, entry.getValue().size(),
                        entry.getKey() + " is passed to Component.translatable from more than one place: "
                                + entry.getValue() + ". Only one of them can agree with the shipped text.");
            }
        }
        return sites;
    }

    /** Parse one argument list, recording every key literal it opens with against its argument count. */
    private static void scan(String source, int from, String file,
                             Map<String, Site> sites, Map<String, List<String>> duplicates) {
        Set<String> keys = new LinkedHashSet<>();
        int depth = 0;
        int args = 0;
        int i = from;

        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '"' || c == '\'') {
                int end = skipLiteral(source, i);
                if (depth == 0 && args == 0 && c == '"') {
                    keys.add(source.substring(i + 1, end - 1));
                }
                i = end;
                continue;
            }
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                if (depth == 0) {
                    break;
                }
                depth--;
            } else if (c == ',' && depth == 0) {
                args++;
            }
            i++;
        }

        for (String key : keys) {
            Site existing = sites.put(key, new Site(file, args));
            if (existing != null) {
                duplicates.computeIfAbsent(key, k -> new ArrayList<>(List.of(existing.file()))).add(file);
            }
        }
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
        throw new AssertionError("Unterminated literal at offset " + from);
    }

    /** Source with comments blanked out, string and character literals left intact. */
    private static String stripComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '"' || c == '\'') {
                int end = skipLiteral(source, i);
                out.append(source, i, end);
                i = end;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                while (i < source.length() && source.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
                out.append('\n');
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static String javaSource(String relativePath) throws IOException {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such source file: " + file.toAbsolutePath());
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
