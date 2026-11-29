package com.ember.duality.elite;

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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression guards for the elite pipeline, over source and shipped data.
 *
 * <p>None of this is reachable as behaviour from a unit test: {@code EliteManager.applyStatModifiers}
 * is private and needs a live {@code LivingEntity}, and the reactive abilities hang off a
 * {@code LivingHurtEvent}. So these read the source, in the idiom the rest of this suite uses for the
 * same reason. What they pin are three defects found during the combat and elemental audit, each of
 * which produced no error and no log line:
 *
 * <ul>
 *   <li>elites raised {@code max_health} and were never healed into it, so the authored health
 *       multiplier bought nothing and the mob spawned visibly wounded;
 *   <li>the Void Enderman's blink used an unchecked move, which could place it inside terrain or over
 *       a drop;
 *   <li>an ability id declared by an elite definition but not implemented spent its cooldown and did
 *       nothing, indistinguishable from one that worked.
 * </ul>
 *
 * <p>The last two tests are content agreement rather than code: the shipped elite definitions and the
 * guide entry that documents them are edited independently, and the cooldowns are stated in the guide
 * as seconds.
 */
class EliteBehaviorWiringTest {

    private static final String ELITE_DEFINITIONS = "data/duality/content/elites";
    private static final String GUIDE_ELITES =
            "assets/duality/patchouli_books/duality_guide/en_us/entries/mechanics/elites.json";

    /** Ticks per second — the conversion the guide's prose performs on {@code cooldownTicks}. */
    private static final int TICKS_PER_SECOND = 20;

    private static Path sourceFile(String... pathParts) {
        return Path.of("src", "main", "java", "com", "ember", "duality")
                .resolve(Path.of(String.join("/", pathParts)));
    }

    private static String source(String... pathParts) throws IOException {
        Path file = sourceFile(pathParts);
        assertTrue(Files.isRegularFile(file), file + " is missing");
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /** Same derivation {@code ShippedJsonIntegrityTest} uses, so this works from build/resources/main. */
    private static Path resourceRoot() throws URISyntaxException {
        URL anchor = EliteBehaviorWiringTest.class.getClassLoader()
                .getResource("assets/duality/sounds.json");
        assertNotNull(anchor, "assets/duality/sounds.json is not on the test classpath");
        return Path.of(anchor.toURI()).getParent().getParent().getParent();
    }

    private static JsonObject json(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** Strips comments so an assertion cannot be satisfied by prose that merely mentions the call. */
    private static String stripComments(String java) {
        return java.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }

    // ═══════════════════════════════════════════
    // ELITES ARE HEALED INTO THEIR NEW MAXIMUM
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("applyStatModifiers fills the health bar it just enlarged")
    void elitesAreHealedAfterTheirStatModifiers() throws IOException {
        String code = stripComments(source("elite", "EliteManager.java"));

        assertTrue(code.contains("entity.setHealth(entity.getMaxHealth());"),
                "EliteManager.applyStatModifiers must heal to full after applying its modifiers. A "
                        + "MULTIPLY_BASE max_health modifier raises the ceiling without touching current "
                        + "health, and the elite roll runs after the rarity roll has already healed the "
                        + "mob to its pre-elite maximum — so without this the whole authored health "
                        + "multiplier is spent on an empty bar, exactly as MobRarityApplier avoids.");

        // The clamp that used to stand here only handled current > max, which a positive multiplier
        // cannot produce. Its return would silently reinstate the bug.
        assertFalse(Pattern.compile("if\\s*\\(\\s*entity\\.getHealth\\(\\)\\s*>\\s*entity\\.getMaxHealth\\(\\)")
                        .matcher(code).find(),
                "the downward-only clamp is back; it cannot fill a bar that a multiplier just enlarged");
    }

    @Test
    @DisplayName("The sibling rarity applier heals the same way, so the two cannot drift")
    void rarityApplierAlsoHealsToFull() throws IOException {
        String code = stripComments(source("mob", "rarity", "MobRarityApplier.java"));
        assertTrue(code.contains("setHealth(entity.getMaxHealth())"),
                "MobRarityApplier is the precedent EliteManager follows; if it stops healing, the elite "
                        + "path's assumption that the mob arrives at full health no longer holds");
    }

    // ═══════════════════════════════════════════
    // THE VOID BLINK IS A CHECKED TELEPORT
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The Void Enderman blink uses a checked teleport and only spends its cooldown on success")
    void voidBlinkIsCollisionChecked() throws IOException {
        String code = stripComments(source("worldmemory", "LivingWorldGameplayHandler.java"));
        int branch = code.indexOf("void_enderman");
        assertTrue(branch > 0, "the void_enderman branch is gone");
        // The branch runs to the end of the reactive-ability block; a generous window is enough to
        // contain it without reaching unrelated handlers.
        String blink = code.substring(branch, Math.min(code.length(), branch + 1200));

        assertTrue(blink.contains("randomTeleport("),
                "the blink must use randomTeleport: it walks down to a supporting block and refuses a "
                        + "blocked destination, which is what keeps the mob out of stone and off a ledge");
        assertFalse(blink.contains("teleportTo("),
                "teleportTo does no collision or support check — a blink rolled into a hillside put the "
                        + "mob inside a wall, and one rolled over a ravine dropped it");

        int teleport = blink.indexOf("randomTeleport(");
        int spend = blink.indexOf("useAbility(", teleport);
        assertTrue(spend > teleport,
                "the cooldown must be spent after the teleport is known to have succeeded, so a refused "
                        + "blink retries on the next hit instead of granting three seconds of free immunity");
    }

    // ═══════════════════════════════════════════
    // DECLARED ABILITIES ARE IMPLEMENTED
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Every ability a shipped elite declares has an implementation")
    void everyDeclaredAbilityIsImplemented() throws IOException, URISyntaxException {
        String engine = source("elite", "EliteAbilityEngine.java");
        List<String> unimplemented = new ArrayList<>();
        int checked = 0;

        for (Map.Entry<String, Integer> ability : declaredAbilities().entrySet()) {
            checked++;
            if (!engine.contains("case \"" + ability.getKey() + "\"")) {
                unimplemented.add(ability.getKey());
            }
        }
        assertTrue(checked > 0, "no elite abilities found in the shipped definitions");
        assertTrue(unimplemented.isEmpty(),
                "These abilities are declared by an elite definition but have no case in "
                        + "EliteAbilityEngine, so the elite spends the cooldown and does nothing: "
                        + unimplemented);
    }

    @Test
    @DisplayName("The ability switch reports an id it cannot execute instead of dropping it")
    void unknownAbilityIdsAreReported() throws IOException {
        String engine = source("elite", "EliteAbilityEngine.java");
        assertTrue(engine.contains("default ->"),
                "the ability switch needs a default branch. Elite definitions are datapack-loadable, so "
                        + "a misspelt ability id is content, not a compile error — and without a default "
                        + "it is silently identical to a working ability.");
    }

    // ═══════════════════════════════════════════
    // DROP TABLE
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Elite drop thresholds are strictly ordered, so every band is reachable")
    void dropThresholdsAreStrictlyOrdered() throws IOException {
        String code = source("worldmemory", "LivingWorldGameplayHandler.java");
        int table = code.indexOf("EXPERIENCE_BOTTLE");
        assertTrue(table > 0, "the elite drop table is gone");
        String block = code.substring(table, Math.min(code.length(), table + 900));

        Matcher m = Pattern.compile("roll\\s*<\\s*([0-9.]+)f").matcher(block);
        List<Double> thresholds = new ArrayList<>();
        while (m.find()) {
            thresholds.add(Double.parseDouble(m.group(1)));
        }
        assertTrue(thresholds.size() >= 4,
                "expected at least four drop bands, found " + thresholds);

        // An out-of-order threshold makes a band unreachable: the earlier, wider comparison wins every
        // roll the later one would have caught, and that material silently stops dropping.
        for (int i = 1; i < thresholds.size(); i++) {
            assertTrue(thresholds.get(i) > thresholds.get(i - 1),
                    "drop thresholds must strictly increase, found " + thresholds
                            + " — band " + i + " can never be reached");
        }
        assertTrue(thresholds.get(thresholds.size() - 1) < 1.0,
                "the last threshold must leave a no-drop chance, found " + thresholds);
    }

    @Test
    @DisplayName("Elite drops and the Elite Slayer entry stay gated on a player kill")
    void eliteRewardsRequireAPlayerKill() throws IOException {
        String code = stripComments(source("worldmemory", "LivingWorldGameplayHandler.java"));
        int gate = code.indexOf("attackerPlayer != null && com.ember.duality.elite.EliteManager.isElite(");
        assertTrue(gate > 0,
                "the elite reward block must stay gated on attackerPlayer != null. Ungated, an elite "
                        + "that drowned or lost a mob fight still paid out, so any farm that could kill "
                        + "elites minted artifact cores with no fight involved.");
        int table = code.indexOf("EXPERIENCE_BOTTLE");
        assertTrue(table > gate, "the drop table must sit inside the player-kill gate, not before it");
    }

    // ═══════════════════════════════════════════
    // GUIDE AGREEMENT
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The guide states each ability's cooldown in the seconds its definition actually declares")
    void guideCooldownsMatchTheDefinitions() throws IOException, URISyntaxException {
        String prose = guideText();
        List<String> wrong = new ArrayList<>();

        for (Map.Entry<String, Integer> ability : declaredAbilities().entrySet()) {
            String name = humanName(ability.getKey());
            int index = prose.indexOf(name);
            if (index < 0) {
                wrong.add(name + " is not named anywhere in the Elite Mobs entry");
                continue;
            }
            String stated = seconds(ability.getValue());
            // "Necrotic Strike every 5s" — macro-stripped, so whitespace between words is loose.
            Pattern claim = Pattern.compile(Pattern.quote(name) + "\\s+every\\s+" + Pattern.quote(stated) + "s\\b");
            if (!claim.matcher(prose).find()) {
                wrong.add(name + " runs every " + ability.getValue() + " ticks (" + stated
                        + "s) but the guide does not say so");
            }
        }
        assertTrue(wrong.isEmpty(), "The Elite Mobs entry disagrees with the shipped definitions: " + wrong);
    }

    /** Ability short id -> cooldown in ticks, across every shipped elite definition. */
    private static Map<String, Integer> declaredAbilities() throws IOException, URISyntaxException {
        Path dir = resourceRoot().resolve(ELITE_DEFINITIONS);
        assertTrue(Files.isDirectory(dir), ELITE_DEFINITIONS + " is missing");
        Map<String, Integer> abilities = new LinkedHashMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path file : walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList()) {
                JsonObject elite = json(file);
                if (!elite.has("abilities")) {
                    continue;
                }
                JsonArray declared = elite.getAsJsonArray("abilities");
                for (JsonElement element : declared) {
                    JsonObject ability = element.getAsJsonObject();
                    String id = ability.get("id").getAsString();
                    String shortId = id.contains(":") ? id.substring(id.lastIndexOf(':') + 1) : id;
                    abilities.put(shortId, ability.get("cooldownTicks").getAsInt());
                }
            }
        }
        return abilities;
    }

    /** The Elite Mobs entry with its formatting macros removed. */
    private static String guideText() throws IOException, URISyntaxException {
        Path file = resourceRoot().resolve(GUIDE_ELITES);
        assertTrue(Files.isRegularFile(file), GUIDE_ELITES + " is missing");
        StringBuilder sb = new StringBuilder();
        for (JsonElement page : json(file).getAsJsonArray("pages")) {
            JsonObject obj = page.getAsJsonObject();
            if (obj.has("text")) {
                sb.append(obj.get("text").getAsString()).append('\n');
            }
        }
        assertFalse(sb.isEmpty(), "the Elite Mobs entry has no text");
        return sb.toString().replaceAll("\\$\\([^()]*\\)", " ");
    }

    /** {@code 150} ticks renders as {@code 7.5}; {@code 100} as {@code 5}. */
    private static String seconds(int ticks) {
        double s = ticks / (double) TICKS_PER_SECOND;
        return s == Math.rint(s) ? String.valueOf((int) s) : String.valueOf(s);
    }

    /** {@code necrotic_strike} is written in the guide as "Necrotic Strike". */
    private static String humanName(String id) {
        StringBuilder sb = new StringBuilder();
        for (String word : id.split("_")) {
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
}
