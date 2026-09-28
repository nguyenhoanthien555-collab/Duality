package com.ember.duality.data;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether an edited item model actually reaches the game.
 *
 * <p>The reason this suite exists is a hypothesis that turned out to be wrong, and which is worth keeping a test
 * against anyway. The models had been edited, the mod rebuilt and installed by hand, and the weapons still looked
 * unchanged in game -- which points squarely at the resource pipeline: a stale generated resource shadowing the
 * source, a namespace or filename that does not match the registry id, a {@code processResources} that skipped the
 * changed file, another jar on the classpath supplying the same path. Every one of those was checked and none of
 * them was happening: source, {@code build/resources/main} and the packaged jar agreed exactly, and the jar's
 * timestamp postdated every edit. The models had been delivered correctly and were simply posed wrongly, which is
 * a different bug in a different file.
 *
 * <p>So nothing here fixes anything. What it does is make the question cheap to answer the next time, because
 * "the change is not reaching the game" and "the change is reaching the game and is wrong" look identical from a
 * player's seat and are nothing alike to debug.
 *
 * <h2>Why the jar assertion is conditional and the resources assertion is not</h2>
 * Gradle runs {@code processResources} before {@code test} and {@code jar} after it, so during a test run
 * {@code build/resources/main} is always present and current while {@code build/libs} holds whatever the previous
 * build left, or nothing at all. The resources comparison is therefore a hard assertion, and the jar comparison
 * asserts hard when an artifact exists and skips when one does not. To exercise the jar branch deliberately, run
 * {@code build} and then {@code cleanTest test} -- the second pass sees the artifact the first pass produced.
 */
@DisplayName("Item model resource pipeline")
class ModelResourcePipelineTest {

    private static final String ASSET_PATH = "assets/duality/models/item";

    private static final Path SOURCE = Path.of("src", "main", "resources", ASSET_PATH);
    private static final Path PROCESSED = Path.of("build", "resources", "main", ASSET_PATH);
    private static final Path GENERATED = Path.of("src", "generated", "resources", ASSET_PATH);
    private static final Path LIBS = Path.of("build", "libs");

    /**
     * The thirteen models these passes changed.
     *
     * <p>The eleven blade models came first. The two Aegis models were then rewritten, reverted when the rewrite
     * turned out to be wrong about how a flat sprite faces in third person, and rewritten a second time -- this
     * time against {@code item/shield} and {@code item/shield_blocking}, and this time in rotation only.
     *
     * <p>An earlier revision of this list left the Aegis pair out, with a comment explaining that naming them
     * would assert a change that was not made. That has stopped being true, and the note is worth keeping for
     * the shape of it: a file can leave this list by being reverted as well as by never being touched.
     *
     * <p>Seven of the eleven blades left the same way, and for the same reason at one remove. They had no
     * display block to begin with, which meant they were already inheriting item/handheld -- and measuring the
     * sprites says handheld is the pose they want. The pass gave them display blocks anyway, restating
     * handheld's own numbers slot for slot. That is not a fix, it renders identically, and a delivery test that
     * named those files was asserting the successful shipment of nothing. They are reverted and gone from here.
     *
     * <p>What is left is the four models whose declared transforms were genuinely wrong -- Stormchain rolled
     * -25 where handheld rolls +25 and posed its third person at [-80, 260, -85]; Thunderheart inverted its
     * third-person yaw and dropped the 55-degree roll entirely, and both variants swapped scale mid-fight --
     * plus the Aegis pair. The blades are fixed by deletion, which is both the smaller edit and the one that
     * cannot drift from the parent later. So four of these six files ship with no display block at all, and
     * that is the change rather than a missing one.
     *
     * <p>{@code aethernox_bow} is the standing example. It was edited in the same pass, on the theory that its
     * rolls sat a uniform forty-five degrees off vanilla's and that the offset was a leftover. It is not a
     * leftover, it is a correction: {@code AethernoxBowResourceWiringTest} measures the sprite, finds it drawn
     * axis-aligned rather than on vanilla's diagonal, and derives that same forty-five degrees from the
     * measurement. The edit was reverted and the file does not belong here.
     */
    private static final List<String> CHANGED = List.of(
            "stormchain", "stormchain_overload", "thunderheart", "thunderheart_armed",
            "voidforged_aegis", "voidforged_aegis_blocking");

    /**
     * The changed models that carry a pose of their own, as opposed to being fixed by dropping one.
     *
     * <p>Only these can be checked for slot coverage. The other four assert the opposite -- that they declare
     * nothing and inherit item/handheld -- which is what {@code LegendaryWeaponModelTest} measures.
     */
    private static final List<String> DECLARES_POSE = List.of("voidforged_aegis", "voidforged_aegis_blocking");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /**
     * The mod jar {@code build} last produced, or {@code null}.
     *
     * <p>Sources and javadoc archives carry no assets, and {@code reobfJar} rewrites the classes of the main
     * artifact in place rather than producing a second one, so the newest remaining jar is the one installed.
     */
    private static Path modJar() throws IOException {
        if (!Files.isDirectory(LIBS)) {
            return null;
        }
        try (var entries = Files.list(LIBS)) {
            return entries
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.endsWith(".jar")
                                && !name.endsWith("-sources.jar")
                                && !name.endsWith("-javadoc.jar");
                    })
                    .max(Comparator.comparing(path -> {
                        try {
                            return Files.getLastModifiedTime(path);
                        } catch (IOException failed) {
                            throw new java.io.UncheckedIOException(failed);
                        }
                    }))
                    .orElse(null);
        }
    }

    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(1) every changed model exists in source, and is the JSON the pass wrote")
    void sourceModelsExist() throws IOException {
        assertTrue(Files.isDirectory(SOURCE), "No model directory at " + SOURCE.toAbsolutePath());

        for (String name : CHANGED) {
            Path path = SOURCE.resolve(name + ".json");
            assertTrue(Files.isRegularFile(path), "Missing source model: " + path.toAbsolutePath());
            String json = read(path);
            assertTrue(json.contains("\"parent\""),
                    name + ".json declares no parent. Every one of these is a sprite item that gets its geometry "
                            + "from one, so a file without it bakes to nothing visible at all");

            if (DECLARES_POSE.contains(name)) {
                assertTrue(json.contains("\"display\""),
                        name + ".json has no display block, so it carries no pose of its own -- and this one is "
                                + "here precisely because the pose it needs is not any parent's");
                assertTrue(json.contains("firstperson_lefthand") && json.contains("thirdperson_lefthand"),
                        name + ".json does not declare its left-hand slots");
            } else {
                // The assertion this replaced demanded a display block from every changed file, which is how a
                // pass that transcribes inherited numbers into eleven models reads as eleven fixes. These four
                // are fixed by deleting a wrong block, so the shipped file having none is the change.
                assertFalse(json.contains("\"display\""),
                        name + ".json carries a display block again. The transforms that were there were wrong "
                                + "and were removed so the model inherits item/handheld, which measurement says "
                                + "is the pose this art wants; anything written back here has to beat that, not "
                                + "restate it");
            }
        }
    }

    @Test
    @DisplayName("(2) processResources copied every changed model through unaltered")
    void processedMatchesSource() throws IOException {
        assertTrue(Files.isDirectory(PROCESSED),
                "No processed resources at " + PROCESSED.toAbsolutePath() + ". processResources runs before "
                        + "test, so if this is missing the resource copy did not happen at all");

        for (String name : CHANGED) {
            Path source = SOURCE.resolve(name + ".json");
            Path processed = PROCESSED.resolve(name + ".json");

            assertTrue(Files.isRegularFile(processed),
                    name + ".json exists in source but not in build/resources/main. That is a Gradle copy that "
                            + "did not run, and it is one of the ways an edit fails to reach the game");
            assertEquals(read(source), read(processed),
                    name + ".json differs between source and build/resources/main. processResources only expands "
                            + "mods.toml and pack.mcmeta, so a model has no business changing on the way "
                            + "through -- a difference here means something else is writing this path");
        }
    }

    @Test
    @DisplayName("(3) the packaged jar carries exactly the source model JSON")
    void jarMatchesSource() throws IOException {
        Path jar = modJar();
        Assumptions.assumeTrue(jar != null,
                "No jar in build/libs. The jar task runs after test, so a first pass on a clean tree has "
                        + "nothing to compare -- run build, then cleanTest test, to exercise this");

        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (String name : CHANGED) {
                String entryName = ASSET_PATH + "/" + name + ".json";
                ZipEntry entry = zip.getEntry(entryName);
                assertNotNull(entry, jar.getFileName() + " contains no " + entryName
                        + ". A model missing from the artifact cannot possibly render, whatever the source says");

                String packaged;
                try (var stream = zip.getInputStream(entry)) {
                    packaged = new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
                }
                assertEquals(read(SOURCE.resolve(name + ".json")), packaged,
                        name + ".json differs between source and " + jar.getFileName() + ". Either the jar "
                                + "predates the edit or something is supplying this path other than "
                                + "src/main/resources");
            }
        }
    }

    @Test
    @DisplayName("(4) no changed model is shadowed by a second copy of the same path")
    void nothingShadowsTheSourceModels() throws IOException {
        // src/generated/resources is a resource root of its own (build.gradle adds it to sourceSets.main), so a
        // file left there by an old data-generator run would be copied over the hand-written one -- silently,
        // and only in the build output, which is precisely the failure this whole investigation was looking for.
        for (String name : CHANGED) {
            Path stale = GENERATED.resolve(name + ".json");
            assertFalse(Files.exists(stale),
                    "A generated copy of " + name + ".json exists at " + stale.toAbsolutePath()
                            + ". src/generated/resources is a second resource root, so whichever of the two "
                            + "Gradle copies last is the one that ships");
        }

        Path jar = modJar();
        if (jar == null) {
            return;
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            List<String> entries;
            try (var stream = zip.stream()) {
                entries = stream.map(ZipEntry::getName)
                        .filter(entry -> entry.startsWith(ASSET_PATH + "/"))
                        .toList();
            }
            List<String> duplicates = entries.stream()
                    .distinct()
                    .filter(entry -> entries.stream().filter(entry::equals).count() > 1)
                    .toList();
            assertTrue(duplicates.isEmpty(),
                    "The jar contains the same model path more than once: " + duplicates
                            + ". Which copy the game reads is then a matter of iteration order");
        }
    }

    @Test
    @DisplayName("(5) every model the changed ones point at is packaged too")
    void overrideTargetsArePackaged() throws IOException {
        // An override naming a model that is not in the artifact is a silent no-op: the predicate fires, the
        // model fails to resolve, and the item keeps its idle appearance. Voidforged Aegis's blocking override
        // is exactly this shape, and so are Stormchain's and Thunderheart's state swaps.
        List<String> referenced = new ArrayList<>();
        for (String name : CHANGED) {
            String json = read(SOURCE.resolve(name + ".json"));
            int at = json.indexOf("\"model\"");
            while (at >= 0) {
                int open = json.indexOf('"', json.indexOf(':', at) + 1);
                int close = json.indexOf('"', open + 1);
                referenced.add(json.substring(open + 1, close));
                at = json.indexOf("\"model\"", close);
            }
        }
        assertFalse(referenced.isEmpty(), "None of the changed models declares an override target any more");

        for (String reference : referenced) {
            assertTrue(reference.startsWith("duality:item/"),
                    "Override target " + reference + " points outside the mod's namespace");
            String target = reference.substring("duality:item/".length());
            assertTrue(Files.isRegularFile(SOURCE.resolve(target + ".json")),
                    "Override target " + reference + " has no model file in source");
            assertTrue(Files.isRegularFile(PROCESSED.resolve(target + ".json")),
                    "Override target " + reference + " was not copied into build/resources/main");
        }
    }

    @Test
    @DisplayName("(6) nothing outside the mod's own namespace is being overwritten")
    void modelsStayInsideTheModNamespace() throws IOException {
        // A mod that ships assets/minecraft/models/item/diamond_sword.json wins or loses against every other
        // mod that does, depending on load order. Cheap to check, and it also catches a model filed under the
        // wrong namespace directory, which renders as a missing model rather than as a wrong one.
        Path assets = Path.of("src", "main", "resources", "assets");
        assertTrue(Files.isDirectory(assets));

        // The real-mesh POCs, the production G1 path and the Primordial
        // Trident ship assets under their own duality_poc / duality_poc2 /
        // duality_warden_dragon / duality_trident namespaces ON PURPOSE:
        // GeckoLib resolves the bake factory by the model's namespace, so
        // separate namespaces keep custom BakedModelFactories isolated from
        // the legacy duality namespace. They are our own duality-prefixed
        // namespaces, not foreign-namespace override fights; when one is
        // removed, its allowlist entry goes with it.
        Set<String> allowed = Set.of("duality", "duality_poc", "duality_poc2",
                "duality_warden_dragon", "duality_trident");

        try (var namespaces = Files.list(assets)) {
            List<String> foreign = namespaces
                    .filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(namespace -> !allowed.contains(namespace))
                    .toList();
            assertTrue(foreign.isEmpty(),
                    "src/main/resources/assets holds namespaces outside the mod's own: " + foreign);
        }
    }
}
