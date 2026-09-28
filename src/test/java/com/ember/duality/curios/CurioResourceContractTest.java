package com.ember.duality.curios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Source and resource contracts required by Curios capability restoration. */
class CurioResourceContractTest {
    private static final String BUILD_GRADLE = "build.gradle";
    private static final String MOD_ITEMS =
            "src/main/java/com/ember/duality/registry/ModItems.java";
    private static final String TAG_DIR =
            "src/main/resources/data/curios/tags/items";

    @Test
    @DisplayName("Curios defaults to 5.4.7 and diagnostic A/B controls API and runtime together")
    void buildPinsOneExactCuriosVersion() throws IOException {
        String gradle = code(BUILD_GRADLE);
        assertTrue(gradle.contains("defaultCuriosVersion = '5.4.7+1.20.1'"));
        assertTrue(gradle.contains("dualityCuriosDiagnosticVersion"));
        assertEquals(2, occurrences(gradle,
                "top.theillusivec4.curios:curios-forge:${curiosVersion}"),
                "compile API and runtime must resolve from the same exact version");
    }

    @Test
    @DisplayName("Shipped metadata requires Curios 5.4.7 while the A/B run gets a narrow override")
    void metadataTracksTheSelectedRuntime() throws IOException {
        String gradle = code(BUILD_GRADLE);
        String metadata = read("src/main/resources/META-INF/mods.toml");
        assertTrue(gradle.contains("curiosVersionRange = curiosDiagnosticVersion == null"));
        assertTrue(gradle.contains("? '[5.4.7,)' : '[5.4.2,5.4.3)'"));
        assertTrue(metadata.contains("versionRange=\"${curios_version_range}\""));
    }

    @Test
    @DisplayName("Every id in every Curios tag is registered by Duality")
    void everyTaggedIdIsRegistered() throws IOException {
        Set<String> registered = registeredItemIds();
        for (Path tagFile : tagFiles()) {
            for (String value : tagValues(tagFile)) {
                if (value.startsWith("#")) continue;
                String id = value.contains(":")
                        ? value.substring(value.indexOf(':') + 1) : value;
                assertTrue(registered.contains(id),
                        tagFile + " names unregistered item " + value);
            }
        }
    }

    @Test
    @DisplayName("Curios tags are parseable objects with values arrays")
    void tagsAreStrictlyParseable() throws IOException {
        for (Path tagFile : tagFiles()) {
            var object = JsonParser.parseString(read(tagFile.toString()))
                    .getAsJsonObject();
            assertTrue(object.has("values") && object.get("values").isJsonArray(),
                    tagFile + " must contain a values array");
        }
    }

    @Test
    @DisplayName("Every Duality Curios slot has an item tag")
    void everyDualitySlotHasATag() throws IOException {
        Set<String> tagged = new HashSet<>();
        for (Path tagFile : tagFiles()) {
            tagged.add(tagFile.getFileName().toString().replace(".json", ""));
        }
        for (String slot : slotsRegisteredByImc()) {
            assertTrue(tagged.contains(slot),
                    "registered Curios slot has no item tag: " + slot);
        }
    }

    private static int occurrences(String source, String needle) {
        int count = 0;
        for (int from = 0; (from = source.indexOf(needle, from)) >= 0;
                from += needle.length()) count++;
        return count;
    }

    private static Set<String> registeredItemIds() throws IOException {
        String source = code(MOD_ITEMS);
        Set<String> ids = new HashSet<>();
        Matcher direct = Pattern.compile("\\.register\\(\"([a-z0-9_]+)\"")
                .matcher(source);
        while (direct.find()) ids.add(direct.group(1));

        Matcher bases = Pattern.compile(
                "registerCharmVariants\\(\"([a-z0-9_]+)\"").matcher(source);
        while (bases.find()) {
            String base = bases.group(1);
            for (String prefix : new String[]{"", "improved_", "advanced_",
                    "superior_", "masterwork_"}) ids.add(prefix + base);
        }
        Matcher sigils = Pattern.compile("registerSigil\\(\"([a-z0-9_]+)\"")
                .matcher(source);
        while (sigils.find()) ids.add(sigils.group(1));
        return ids;
    }

    private static Set<String> slotsRegisteredByImc() throws IOException {
        String source = read(
                "src/main/java/com/ember/duality/curios/CuriosSetup.java");
        Set<String> slots = new HashSet<>();
        Matcher literal = Pattern.compile(
                "new SlotTypeMessage\\.Builder\\(\"([a-z0-9_]+)\"")
                .matcher(source);
        while (literal.find()) slots.add(literal.group(1));
        assertTrue(source.contains("new SlotTypeMessage.Builder(ELEMENT_CHARM_SLOT)"));
        Matcher constant = Pattern.compile(
                "ELEMENT_CHARM_SLOT\\s*=\\s*\"([a-z0-9_]+)\"")
                .matcher(source);
        assertTrue(constant.find());
        slots.add(constant.group(1));
        return slots;
    }

    private static List<Path> tagFiles() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(TAG_DIR))) {
            return files.filter(path -> path.toString().endsWith(".json")).toList();
        }
    }

    private static List<String> tagValues(Path tagFile) throws IOException {
        return JsonParser.parseString(read(tagFile.toString())).getAsJsonObject()
                .getAsJsonArray("values").asList().stream()
                .map(element -> element.getAsString()).toList();
    }

    private static String code(String path) throws IOException {
        return read(path).replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8);
    }
}
