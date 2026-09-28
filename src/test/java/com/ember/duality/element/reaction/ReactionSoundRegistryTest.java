package com.ember.duality.element.reaction;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The SFX pass's contract: every reaction in the matrix resolves through the registry to a layered
 * family event, and every hazard entity bursts with its own layered cue.
 *
 * <p><b>Why families, not per-reaction events.</b> Thirty-six hand-tuned sound events would be
 * unmaintainable and mostly redundant - reactions cluster into nine audible identities (fire, ice,
 * lightning, earth, wind, nature, light, darkness, and the one signature pair). Each family is a
 * single {@code ModSounds} event whose {@code sounds.json} entry stacks 2-3 vanilla cues with
 * volume/pitch spread - the established {@code state_switch} pattern, no new {@code .ogg} anywhere -
 * and {@code ClientElementCache} resolves each reaction id to its family through one map.
 *
 * <p><b>Why the map, not a switch.</b> The interim approach was a 36-arm switch of raw vanilla
 * {@code SoundEvents} in the cache. It worked, but it bypassed the registry, so none of the
 * reactions could layer cues, carry subtitles, or be heard as belonging to the mod. The map makes
 * the resolution a lookup, holds {@code RegistryObject} references (safe to build at class-init,
 * before the sound registry fires) and resolves per call.
 *
 * <p><b>Why source-and-JSON-pinned.</b> The behaviour under test is registry wiring - "every id
 * resolves, every event is defined, every subtitle exists" - which a headless harness cannot
 * exercise (the sound registry is not bootstrapped in unit tests). What can be pinned exactly is
 * the wiring itself: the bijection between the reaction JSONs and the family map, the absence of
 * the old inline switch, the layered-vanilla shape of every new {@code sounds.json} entry, and the
 * lang keys behind every new subtitle. {@code SoundRegistryIntegrityTest} owns the mod-wide
 * registry-vs-sounds.json-vs-lang triangle; this suite owns the reaction slice of it.
 */
class ReactionSoundRegistryTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path CACHE_SRC =
            MAIN.resolve(Path.of("element", "network", "ClientElementCache.java"));
    private static final Path MOD_SOUNDS_SRC = MAIN.resolve(Path.of("registry", "ModSounds.java"));
    private static final Path ENTITY_DIR = MAIN.resolve(Path.of("element", "reaction", "entity"));
    private static final Path REACTIONS_DIR =
            Path.of("src", "main", "resources", "data", "duality", "duality", "reactions");
    private static final Path SOUNDS_JSON =
            Path.of("src", "main", "resources", "assets", "duality", "sounds.json");
    private static final Path LANG_JSON =
            Path.of("src", "main", "resources", "assets", "duality", "lang", "en_us.json");

    /** The nine family events and the six hazard burst cues, by their registry names. */
    private static final List<String> FAMILY_EVENTS = List.of(
            "reaction_fire", "reaction_ice", "reaction_lightning", "reaction_earth", "reaction_wind",
            "reaction_nature", "reaction_light", "reaction_darkness", "reaction_signature");
    private static final List<String> HAZARD_EVENTS = List.of(
            "hazard_bloom_core", "hazard_storm_cell", "hazard_magma_puddle", "hazard_vapor_cloud",
            "hazard_frost_spore", "hazard_spore_battery");

    /** Hazard entity -> its ModSounds field, for the entity-wiring pin. */
    private static final List<String[]> HAZARDS = List.of(
            new String[]{"BloomCore", "HAZARD_BLOOM_CORE", "hazard_bloom_core"},
            new String[]{"StormCell", "HAZARD_STORM_CELL", "hazard_storm_cell"},
            new String[]{"MagmaPuddle", "HAZARD_MAGMA_PUDDLE", "hazard_magma_puddle"},
            new String[]{"VaporCloud", "HAZARD_VAPOR_CLOUD", "hazard_vapor_cloud"},
            new String[]{"FrostSpore", "HAZARD_FROST_SPORE", "hazard_frost_spore"},
            new String[]{"SporeBattery", "HAZARD_SPORE_BATTERY", "hazard_spore_battery"});

    private static final Pattern MAP_ENTRY =
            Pattern.compile("Map\\.entry\\(\"([a-z_]+)\", ModSounds\\.([A-Z_]+)\\)");

    // ------------------------------------------------------------------
    // The family map: a bijection over the shipped reaction JSONs
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every reaction JSON resolves to a family event - no gap, no stray entry")
    void everyReactionResolvesToAFamilyEvent() throws IOException {
        TreeSet<String> shipped = reactionIds();
        Matcher matcher = MAP_ENTRY.matcher(codeOnly(source(CACHE_SRC)));
        TreeSet<String> mapped = new TreeSet<>();
        while (matcher.find()) {
            assertTrue(mapped.add(matcher.group(1)),
                    "reaction \"" + matcher.group(1) + "\" is mapped twice - the second entry is "
                            + "dead weight and a copy-paste hazard");
        }

        TreeSet<String> unmapped = new TreeSet<>(shipped);
        unmapped.removeAll(mapped);
        assertTrue(unmapped.isEmpty(), "Shipped reactions with no sound mapping, so triggering "
                + "them is silent: " + unmapped);

        TreeSet<String> unknown = new TreeSet<>(mapped);
        unknown.removeAll(shipped);
        assertTrue(unknown.isEmpty(), "Mapped reactions that no JSON ships - entries for reactions "
                + "that can never trigger: " + unknown);

        assertEquals(36, shipped.size(), "the matrix is 36 reactions; if this changed, the "
                + "AllReactionsMatrixTest list and the Design Bible table moved too");
    }

    @Test
    @DisplayName("The cache resolves by lookup and no inline SoundEvents branch remains")
    void theCacheIsALookupNotAnInlineSwitch() throws IOException {
        String cache = codeOnly(source(CACHE_SRC));

        assertTrue(cache.contains("ReactionFamilyMap.BY_ID.get("),
                "resolution must go through the family map, so a new reaction is one entry, not "
                        + "one more switch arm");
        assertTrue(cache.contains("private static final class ReactionFamilyMap"),
                "the map must sit in a lazy holder - as a field on the cache itself it would "
                        + "initialize ModSounds at cache class-init, and the headless sync tests "
                        + "load this class with no bootstrapped registries");
        assertTrue(cache.contains("Map<String, RegistryObject<SoundEvent>> BY_ID"),
                "the map must hold RegistryObject references, not resolved events - resolved "
                        + "events would throw at class-init time, before the sound registry fires");
        assertFalse(cache.contains("SoundEvents."),
                "the 36-arm inline switch of raw vanilla SoundEvents lived here; it bypassed the "
                        + "registry, so no reaction could layer cues or carry a subtitle");
    }

    @Test
    @DisplayName("The family calls follow each reaction's verb element, not just its pair")
    void theFamiliesFollowTheVerbElement() throws IOException {
        String cache = codeOnly(source(CACHE_SRC));
        // Representative calls, one per design decision the family logic rests on. The full
        // bijection is pinned above; these pin that the *assignment* itself is deliberate.
        String[][] calls = new String[][]{
                {"steam", "REACTION_FIRE"},          // a quench is fire's story
                {"overcharge", "REACTION_LIGHTNING"}, // the electricity is the verb, not the fire
                {"superconductor", "REACTION_LIGHTNING"}, // conduction is electric even on ice
                {"frost_spore", "REACTION_ICE"},      // the spore rides the cold, not the green
                {"collapse", "REACTION_EARTH"},       // the ground caves in; the dark rides inside
                {"squall", "REACTION_WIND"},          // one of the two reactions whose verb is the gale
                {"prism", "REACTION_LIGHT"},          // refraction is light's verb on an ice carrier
                {"aurora", "REACTION_LIGHT"},         // shimmer, not zap
                {"eclipse", "REACTION_SIGNATURE"},    // the marquee pair stands alone
        };
        for (String[] call : calls) {
            assertTrue(cache.contains("Map.entry(\"" + call[0] + "\", ModSounds." + call[1] + ")"),
                    "\"" + call[0] + "\" must resolve to " + call[1] + " - see the family notes in "
                            + "ClientElementCache before moving it");
        }
    }

    // ------------------------------------------------------------------
    // The events: layered vanilla cues with subtitles, registered in ModSounds
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every family and hazard event is a 2-3 layer stack of vanilla cues")
    void everyNewEventIsLayeredVanillaCues() throws IOException {
        JsonObject sounds = json(SOUNDS_JSON);
        JsonObject lang = json(LANG_JSON);

        for (String event : FAMILY_EVENTS) {
            assertLayeredVanilla(sounds, lang, event);
        }
        for (String event : HAZARD_EVENTS) {
            assertLayeredVanilla(sounds, lang, event);
        }

        // The registry side: every one of the fifteen names is a register() call in ModSounds, so
        // the events exist as objects, not just as JSON. (SoundRegistryIntegrityTest pins the
        // reverse direction - nothing in sounds.json that ModSounds does not register.)
        String registered = source(MOD_SOUNDS_SRC);
        for (String event : FAMILY_EVENTS) {
            assertTrue(registered.contains("register(\"" + event + "\")"),
                    event + " must be registered in ModSounds or it can never play");
        }
        for (String event : HAZARD_EVENTS) {
            assertTrue(registered.contains("register(\"" + event + "\")"),
                    event + " must be registered in ModSounds or it can never play");
        }
    }

    // ------------------------------------------------------------------
    // The hazards: each entity bursts with its own layered cue
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every hazard entity bursts with its own ModSounds cue, primes stay vanilla")
    void everyHazardBurstIsItsOwnEvent() throws IOException {
        JsonObject sounds = json(SOUNDS_JSON);
        for (String[] hazard : HAZARDS) {
            String entity = codeOnly(source(ENTITY_DIR.resolve(hazard[0] + ".java")));

            assertTrue(entity.contains("ModSounds." + hazard[1] + ".get()"),
                    hazard[0] + " must burst with its own layered event - a player who hears a "
                            + "discharge should know whether it was the storm cell or the battery");
            assertNotNull(sounds.getAsJsonObject(hazard[2]),
                    hazard[0] + " references " + hazard[2] + ", which sounds.json does not define "
                            + "- the burst would be silence");
        }

        // The two entities with a distinct prime tell keep it as a raw vanilla cue: the prime is a
        // quiet precursor, not the payoff, and it must not thicken with the burst's layering.
        assertTrue(codeOnly(source(ENTITY_DIR.resolve("BloomCore.java"))).contains(
                        "SoundEvents.BONE_MEAL_USE"),
                "the bloom core's prime whisper stays a single vanilla cue");
        assertTrue(codeOnly(source(ENTITY_DIR.resolve("SporeBattery.java"))).contains(
                        "SoundEvents.AMETHYST_BLOCK_CHIME"),
                "the spore battery's prime chime stays a single vanilla cue");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** The reaction ids on disk - the filenames of the shipped reaction JSONs. */
    private static TreeSet<String> reactionIds() throws IOException {
        TreeSet<String> ids = new TreeSet<>();
        try (Stream<Path> files = Files.list(REACTIONS_DIR)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                assertTrue(name.endsWith(".json"), "unexpected file in the reactions dir: " + name);
                ids.add(name.substring(0, name.length() - ".json".length()));
            }
        }
        return ids;
    }

    private static void assertLayeredVanilla(JsonObject sounds, JsonObject lang, String event) {
        JsonObject entry = sounds.getAsJsonObject(event);
        assertNotNull(entry, event + " is not defined in sounds.json, so playing it is silence");

        assertTrue(entry.has("subtitle"),
                event + " has no subtitle, so it shows nothing with captions on");
        String key = entry.get("subtitle").getAsString();
        assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(),
                event + "'s subtitle key " + key + " has no text in en_us.json");

        JsonArray layers = entry.getAsJsonArray("sounds");
        assertTrue(layers.size() >= 2 && layers.size() <= 3,
                event + " must stack 2-3 cues - one layer is a raw vanilla sound, four is mud");
        for (JsonElement layer : layers) {
            assertTrue(layer.isJsonObject(), event + " layer is not an object with parameters");
            JsonObject l = layer.getAsJsonObject();
            String name = l.get("name").getAsString();
            assertTrue(name.startsWith("minecraft:"),
                    event + " layer " + name + " is not a vanilla reference - the mod ships no "
                            + ".ogg (AD6)");
            assertEquals("event", l.get("type").getAsString(),
                    event + " layer " + name + " must be an event reference - a file path to a "
                            + "vanilla sound never resolves and plays as silence");
            assertTrue(l.has("volume") && l.has("pitch"),
                    event + " layer " + name + " must carry its own volume/pitch spread");
        }
    }

    private static JsonObject json(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing file: " + file);
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                .getAsJsonObject();
    }

    private static String source(Path file) throws IOException {
        assertTrue(Files.exists(file), "Missing source: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /** Comments stripped, for the checks that mean "this file does not do X". */
    private static String codeOnly(String body) {
        return body.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }
}
