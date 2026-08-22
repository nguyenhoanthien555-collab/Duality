package com.ember.duality;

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
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether every JSON resource the mod ships can actually be read by the game.
 *
 * <p>This exists because of a failure mode that is invisible to every other check in the build. A JSON
 * file saved with a UTF-8 byte-order mark compiles, passes {@code git diff}, opens correctly in every
 * editor, and is accepted by most JSON tooling — including Gson's default lenient reader. Minecraft
 * does not read it leniently. {@code GsonHelper.fromJson} is called with {@code lenient = false}, and
 * Gson's own {@code isLiteral} treats {@code U+FEFF} as a literal character, so the reader raises
 * {@code MalformedJsonException} on the very first byte.
 *
 * <p>What happens next depends on the loader and is quiet in every case. {@code ModelBakery} logs
 * "Unable to load model" and substitutes the missing-model cube.
 * {@code SimpleJsonResourceReloadListener.scanDirectory} logs "Couldn't parse data file" and drops the
 * entry from the map entirely — so a loot modifier simply never fires, a recipe simply cannot be
 * crafted, and a world event simply never occurs, with no crash and nothing in the log that mentions
 * the feature by name. Twenty-two shipped files were in exactly that state: eighteen loot modifiers,
 * three world-event definitions, and one recipe.
 *
 * <p>The parse assertion is deliberately separate. A BOM is one way to ship an unreadable file; a
 * trailing comma or an unclosed brace is another, and neither is caught by anything else here either.
 */
class ShippedJsonIntegrityTest {

    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /**
     * Root of the shipped resource tree, found by locating a file known to be in it and walking back
     * out. Derived rather than hardcoded so this works against both {@code src/main/resources} and
     * Gradle's {@code build/resources/main}, whichever the test runtime puts on the classpath.
     */
    private static Path resourceRoot() throws URISyntaxException {
        URL anchor = ShippedJsonIntegrityTest.class.getClassLoader()
                .getResource("assets/duality/sounds.json");
        assertNotNull(anchor, "assets/duality/sounds.json is not on the test classpath");
        // .../<root>/assets/duality/sounds.json -> <root>
        return Path.of(anchor.toURI()).getParent().getParent().getParent();
    }

    private static List<Path> shippedJson() throws IOException, URISyntaxException {
        try (Stream<Path> walk = Files.walk(resourceRoot())) {
            return walk.filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString();
                        return name.endsWith(".json") || name.endsWith(".mcmeta");
                    })
                    .toList();
        }
    }

    @Test
    @DisplayName("No shipped JSON begins with a byte-order mark, which Minecraft refuses to parse")
    void noJsonCarriesAByteOrderMark() throws IOException, URISyntaxException {
        Path root = resourceRoot();
        List<String> offenders = new ArrayList<>();
        for (Path file : shippedJson()) {
            byte[] head = Files.readAllBytes(file);
            if (head.length >= 3 && head[0] == BOM[0] && head[1] == BOM[1] && head[2] == BOM[2]) {
                offenders.add(root.relativize(file).toString().replace('\\', '/'));
            }
        }
        assertTrue(offenders.isEmpty(),
                offenders.size() + " shipped JSON files start with a UTF-8 BOM. Minecraft parses "
                        + "non-leniently, so each of these is silently skipped at load and the feature it "
                        + "defines never appears in game: " + offenders);
    }

    @Test
    @DisplayName("Every shipped JSON resource parses")
    void everyJsonParses() throws IOException, URISyntaxException {
        Path root = resourceRoot();
        List<String> offenders = new ArrayList<>();
        for (Path file : shippedJson()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            try {
                JsonParser.parseString(text);
            } catch (RuntimeException e) {
                offenders.add(root.relativize(file).toString().replace('\\', '/')
                        + " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")");
            }
        }
        assertTrue(offenders.isEmpty(), "Shipped JSON that does not parse: " + offenders);
    }

    @Test
    @DisplayName("The scan actually found the resource tree, so a green result means something")
    void theScanCoversTheResourceTree() throws IOException, URISyntaxException {
        // Without this, a broken resourceRoot() would walk an empty directory and both assertions above
        // would pass by finding nothing at all.
        assertTrue(shippedJson().size() > 200,
                "Only " + shippedJson().size() + " JSON resources found; the resource root is wrong "
                        + "and the BOM and parse assertions are vacuously passing");
    }
}
