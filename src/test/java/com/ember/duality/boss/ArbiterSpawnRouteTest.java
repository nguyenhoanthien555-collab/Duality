package com.ember.duality.boss;

import com.ember.duality.content.ContentException;
import com.ember.duality.content.ContentSource;
import com.ember.duality.content.ContentValidator;
import com.ember.duality.relic.DialogueDB;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Arbiter's spawn-route contracts: how this entity may and may not enter a world.
 *
 * <p>The core promise is B2's card: no natural spawn path, no spawn egg, no mob-spawn table —
 * the only door into the world is {@code ArbiterBossHandler.manifest()}, and the gate decides
 * whether that door opens. Most of these pins are source-greps rather than loaded classes for
 * the house reason: {@code ModEntities} and {@code VoiceRegistry} touch {@code RegistryObject}
 * state that does not exist in a plain JVM. The classes that <em>are} loadable headlessly
 * ({@link ArbiterRules}, {@link DialogueDB}, the content validator) are asserted for real.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §4-5 — the summoned Threshold, preparation
 * 09_THE_ARBITER.md §9.1 — the Relic's witness lines (pinned verbatim below)
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules
 */
class ArbiterSpawnRouteTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");

    // ------------------------------------------------------------------
    // Reading production source, the house way
    // ------------------------------------------------------------------

    /** Every production .java file, comments stripped, as (name, source) pairs. */
    private static List<Map.Entry<String, String>> allProductionSource() throws IOException {
        assertTrue(Files.isDirectory(MAIN_JAVA),
                "No such directory: " + MAIN_JAVA.toAbsolutePath() + ". This suite runs from the "
                        + "project root; if that has changed, the path needs to move with it.");
        List<Map.Entry<String, String>> sources = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN_JAVA)) {
            List<Path> sorted = files.filter(p -> p.toString().endsWith(".java")).sorted().toList();
            for (Path file : sorted) {
                // Sorted before collecting: Files.walk order is filesystem-dependent, and this
                // suite asserts on file identity.
                String name = MAIN_JAVA.relativize(file).toString().replace('\\', '/');
                sources.add(Map.entry(name, stripComments(Files.readString(file, StandardCharsets.UTF_8))));
            }
        }
        return sources;
    }

    private static String javaSource(String relativePath) throws IOException {
        Path file = MAIN_JAVA.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such source file: " + file.toAbsolutePath());
        return stripComments(Files.readString(file, StandardCharsets.UTF_8));
    }

    private static List<String> occurrences(String source, String needle) {
        List<String> hits = new ArrayList<>();
        int at = source.indexOf(needle);
        while (at >= 0) {
            hits.add(needle);
            at = source.indexOf(needle, at + 1);
        }
        return hits;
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
                while (i < source.length() && source.charAt(i) != '\n') i++;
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

    private static int skipLiteral(String source, int from) {
        char quote = source.charAt(from);
        int i = from + 1;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote) return i + 1;
            i++;
        }
        throw new AssertionError("Unterminated literal at offset " + from);
    }

    // ------------------------------------------------------------------
    // No natural spawn path
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The Arbiter registers in MobCategory.MISC, the category no spawner table reads")
    void registeredInNoSpawnCategory() throws IOException {
        String source = javaSource("com/ember/duality/registry/ModEntities.java");
        String registration = section(source, "ENTITY_TYPES.register(\"arbiter\"", ".build(\"arbiter\")");
        assertTrue(registration.contains("MobCategory.MISC"),
                "the arbiter registration must use MobCategory.MISC — every other category is "
                        + "eligible for natural spawning somewhere");
    }

    @Test
    @DisplayName("No spawn egg exists for the Arbiter (only the 4 v4.0.0 regular/spire mobs have eggs)")
    void noSpawnEggAnywhere() throws IOException {
        for (Map.Entry<String, String> file : allProductionSource()) {
            String source = file.getValue();
            assertFalse(source.toLowerCase(java.util.Locale.ROOT).contains("arbiter_spawn_egg")
                    || source.contains("ARBITER_SPAWN_EGG"),
                    file.getKey() + " must never register a spawn egg for the Arbiter");
            if (!file.getKey().equals("com/ember/duality/registry/ModItems.java")) {
                assertTrue(occurrences(source, "SpawnEgg").isEmpty(),
                        file.getKey() + " unexpectedly registers a spawn egg");
            }
        }
    }

    @Test
    @DisplayName("The proxy entity is constructed from exactly one place: the manifest route")
    void singleConstructionSite() throws IOException {
        List<String> sites = new ArrayList<>();
        for (Map.Entry<String, String> file : allProductionSource()) {
            sites.addAll(file.getValue().contains("new ArbiterProxyEntity(")
                    ? List.of(file.getKey()) : List.of());
        }
        assertEquals(List.of("com/ember/duality/boss/ArbiterBossHandler.java"), sites,
                "the only code that may bring an Arbiter into the world is the handler's manifest "
                        + "route; anything else is a second spawn path");
    }

    // ------------------------------------------------------------------
    // The gate's consuming call
    // ------------------------------------------------------------------

    @Test
    @DisplayName("markDefeated() is called from exactly one place: the Arbiter's death")
    void markDefeatedCalledFromExactlyOnePlace() throws IOException {
        int total = 0;
        for (Map.Entry<String, String> file : allProductionSource()) {
            if (file.getKey().equals("com/ember/duality/boss/ArbiterGateData.java")) continue;
            int calls = occurrences(file.getValue(), ".markDefeated()").size();
            if (file.getKey().equals("com/ember/duality/boss/ArbiterBossHandler.java")) {
                assertEquals(1, calls,
                        "the handler consumes the gate exactly once; a second call is a second way to "
                                + "end the encounter permanently");
                String source = file.getValue();
                String deathSection = section(source, "public static void onArbiterDeath",
                        "public static void onPlayerDeath");
                assertTrue(deathSection.contains(".markDefeated()"),
                        "the gate's consuming call moved out of onArbiterDeath; it belongs to the "
                                + "Arbiter's death and nothing else");
                total += calls;
                continue;
            }
            assertEquals(0, calls,
                    file.getKey() + " consumes the gate; the gate is consumed by exactly one event "
                            + "(the Arbiter's death, in ArbiterBossHandler.onArbiterDeath) — every other "
                            + "caller is a bug that ends the encounter permanently by accident");
        }
        assertEquals(1, total, "exactly one consuming call exists across the whole mod");
    }

    @Test
    @DisplayName("manifest() refuses a consumed gate before it places anything")
    void manifestRefusesADefeatedGate() throws IOException {
        String source = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        int defeatedCheck = source.indexOf("gate.isDefeated()");
        int placement = source.indexOf("placeArena(level");
        assertTrue(defeatedCheck >= 0, "manifest() never checks the gate's defeated flag");
        assertTrue(placement >= 0, "the arena placement call moved; re-anchor this pin");
        assertTrue(defeatedCheck < placement,
                "the defeated check must come before any block is placed — a consumed gate must "
                        + "refuse without leaving so much as a scar");
    }

    @Test
    @DisplayName("Player death resets the attempt without consuming the gate")
    void playerDeathResetsWithoutConsumingGate() throws IOException {
        String source = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        // Anchored to method signatures, not comments: stripComments removes the section banners,
        // so a comment anchor would silently stop matching after a refactor.
        String section = section(source, "public static void onPlayerDeath",
                "public static void onServerTick");
        assertTrue(section.contains(".discard()"), "player death must despawn the Arbiter entity");
        assertTrue(section.contains("BossManager.despawn("), "player death must end the boss context");
        assertTrue(occurrences(section, "markDefeated").isEmpty(),
                "player death consumes the gate — D5 violation: the fight must stay re-attemptable");
    }

    /** The source between two literal anchors, or fail with a message naming the anchors. */
    private static String section(String source, String begin, String end) {
        int from = source.indexOf(begin);
        assertTrue(from >= 0, "anchor not found: " + begin);
        int to = source.indexOf(end, from);
        assertTrue(to > from, "anchor not found after " + begin + ": " + end);
        return source.substring(from, to);
    }

    // ------------------------------------------------------------------
    // The content validator's tier vocabulary
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The validator accepts TRANSCENDENT for bosses and rejects it for elites")
    void validatorSplitOnTranscendent() throws IOException {
        String real = readResource("data/duality/content/bosses/the_arbiter.json");
        JsonObject arbiterJson = JsonParser.parseString(real).getAsJsonObject();

        assertTrue(ContentValidator.validate("duality", "duality:the_arbiter",
                arbiterJson, ContentSource.ContentType.BOSS).isEmpty(),
                "the shipped the_arbiter.json must validate as a BOSS");

        JsonObject minimalBoss = JsonParser.parseString(
                "{\"displayName\":\"X\",\"maxPhaseCount\":3,\"threatTier\":\"TRANSCENDENT\"}").getAsJsonObject();
        assertTrue(ContentValidator.validate("duality", "duality:test_boss",
                minimalBoss, ContentSource.ContentType.BOSS).isEmpty(),
                "a boss may claim the seventh tier");

        JsonObject minimalElite = JsonParser.parseString(
                "{\"displayName\":\"X\",\"targetMobType\":\"minecraft:zombie\","
                        + "\"threatTier\":\"TRANSCENDENT\"}").getAsJsonObject();
        List<ContentException> errors = ContentValidator.validate("duality", "duality:test_elite",
                minimalElite, ContentSource.ContentType.ELITES);
        assertFalse(errors.isEmpty(), "an elite claiming TRANSCENDENT must be rejected: elites spawn, "
                + "and Transcendent is never a spawn tier");
        assertTrue(errors.stream().anyMatch(e -> e.getErrorType()
                        == ContentException.ContentErrorType.INVALID_ENUM),
                "the rejection must name the threatTier as an invalid enum, not something incidental: "
                        + errors);
    }

    private static String readResource(String path) throws IOException {
        try (InputStream in = ArbiterSpawnRouteTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, path + " is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // ------------------------------------------------------------------
    // The Relic's witness lines
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The Relic's Arbiter lines are doc 09 §9.1's exact words")
    void relicWitnessLinesAreDocVerbatim() {
        // Single-line pools, so getRandom is deterministic and any drift is a text change, not a
        // roll. DialogueDB is plain Java and safe to load; VoiceRegistry is not (see the test
        // below), which is why the sound mapping is pinned from source instead.
        assertEquals("This is where it happened.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_APPROACH));
        assertEquals("I remember.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_SIGHT));
        assertEquals("It remembers.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_PHASE_AWAKENING));
        assertEquals("It was not always like this.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_PHASE_RECKONING));
        assertEquals("...Now.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_PHASE_SHATTERING));
        assertEquals("The two become one.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_BREAK));
        assertEquals("It is done.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_DEATH));
        assertEquals("It is free. We are free.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_AFTERMATH));
        assertEquals("It is at peace now. So am I.", DialogueDB.getRandom(DialogueDB.Trigger.ARBITER_REMEMBRANCE));
    }

    @Test
    @DisplayName("Every Arbiter trigger is voiced CRITICAL/BOSS — silence here would be a betrayal")
    void everyArbiterTriggerIsVoiceMapped() throws IOException {
        String source = javaSource("com/ember/duality/relic/voice/VoiceRegistry.java");
        for (DialogueDB.Trigger trigger : List.of(
                DialogueDB.Trigger.ARBITER_APPROACH, DialogueDB.Trigger.ARBITER_SIGHT,
                DialogueDB.Trigger.ARBITER_PHASE_AWAKENING, DialogueDB.Trigger.ARBITER_PHASE_RECKONING,
                DialogueDB.Trigger.ARBITER_PHASE_SHATTERING, DialogueDB.Trigger.ARBITER_BREAK,
                DialogueDB.Trigger.ARBITER_DEATH, DialogueDB.Trigger.ARBITER_AFTERMATH,
                DialogueDB.Trigger.ARBITER_REMEMBRANCE)) {
            String registration = section(source,
                    "register(" + trigger.name() + ",", ");");
            assertTrue(registration.contains("CRITICAL"),
                    trigger + " must register CRITICAL (doc 09 §17.3): " + registration);
            assertTrue(registration.contains("VoiceCategory.BOSS"),
                    trigger + " must register in the BOSS voice category: " + registration);
        }
    }

    // ------------------------------------------------------------------
    // Arena geometry
    // ------------------------------------------------------------------

    @Test
    @DisplayName("The Threshold is a 40-block diameter disc, edge inclusive")
    void arenaGeometryPinned() {
        assertEquals(20, ArbiterRules.ARENA_RADIUS_BLOCKS, "doc 09 §12.2: 40-block diameter = radius 20");
        assertEquals(18, ArbiterRules.PLAYER_EDGE_OFFSET_BLOCKS,
                "the player stands at the arena's edge, two blocks in from the rim (doc 09 §5.1)");
        assertEquals(2, ArbiterRules.ARBITER_SPAWN_OFFSET_BLOCKS,
                "the Arbiter manifests beside the Anchor, not on top of it (doc 09 §4.2)");

        // Edge inclusivity is the difference between a 40-block and a 38-block platform.
        assertTrue(ArbiterRules.inDisc(20, 0, 20), "the rim is platform");
        assertTrue(ArbiterRules.inDisc(14, 14, 20), "14² + 14² = 392 ≤ 400, inside");
        assertFalse(ArbiterRules.inDisc(21, 0, 20), "one past the rim is not platform");
        assertFalse(ArbiterRules.inDisc(15, 14, 20), "15² + 14² = 421 > 400, outside");

        // Hand-countable discs, so the column-count definition cannot silently change shape.
        assertEquals(5, ArbiterRules.discColumnCount(1), "a radius-1 disc is a plus sign: 5 columns");
        assertEquals(13, ArbiterRules.discColumnCount(2), "a radius-2 disc is 13 columns");
    }
}
