package com.ember.duality.element.projectile.loader;

import com.ember.duality.element.projectile.MovementType;
import com.ember.duality.element.projectile.ProjectileDefinition;
import com.ember.duality.element.projectile.ProjectileRegistry;
import com.ember.duality.element.projectile.client.ProjectileRenderType;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What {@link ProjectileLoader} does with a definition an author got wrong.
 *
 * <p>{@link ProjectileValidator} checks only that an {@code id} is present, so {@code movementType} and
 * {@code renderType} are the two fields where a typo used to be completely silent: both parses swallowed
 * their exception, and a projectile authored to home or arc loaded as {@code NORMAL} and flew straight
 * while every other parse failure in the same method was logged. Falling back is still the right
 * behaviour — one bad field should not cost a whole definition — so what these pin is that the fallback
 * is reached deliberately and that the shipped content never reaches it.
 */
class ProjectileLoaderRobustnessTest {

    private static final String DIR = "data/duality/duality/projectiles";
    private static final ResourceLocation SYNTHETIC = new ResourceLocation("duality", "synthetic_projectile");

    @AfterAll
    static void clearRegistry() {
        ProjectileRegistry.clear();
    }

    /** Loads one synthetic definition through the real loader; {@code fields} is appended JSON. */
    private static ProjectileDefinition load(String fields) {
        String json = "{\"id\":\"duality:synthetic_projectile\"" + fields + "}";
        ProjectileLoader.INSTANCE.apply(
                Map.of(SYNTHETIC, JsonParser.parseString(json)), null, null);
        ProjectileDefinition definition = ProjectileRegistry.lookup(SYNTHETIC);
        assertNotNull(definition, "the definition did not load at all: " + json);
        return definition;
    }

    /** The file names, without {@code .json}, of every projectile the mod ships. */
    private static List<String> names() {
        URL url = ProjectileLoaderRobustnessTest.class.getClassLoader().getResource(DIR);
        assertNotNull(url, "missing projectile resource directory: " + DIR);
        assertEquals("file", url.getProtocol(), "projectile resources are not an unpacked directory");
        String[] entries;
        try {
            entries = new File(url.toURI()).list();
        } catch (Exception e) {
            throw new AssertionError("could not list " + DIR, e);
        }
        assertNotNull(entries, "could not list " + DIR);

        List<String> names = new ArrayList<>();
        for (String entry : entries) {
            if (entry.endsWith(".json")) {
                names.add(entry.substring(0, entry.length() - ".json".length()));
            }
        }
        assertTrue(!names.isEmpty(), "no projectile JSON found under " + DIR);
        names.sort(String::compareTo);
        return names;
    }

    private static JsonObject shipped(String name) {
        String path = DIR + "/" + name + ".json";
        try (InputStream stream = ProjectileLoaderRobustnessTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "missing shipped projectile: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    /** Every shipped definition, through the real loader, in one pass. */
    private static void loadAllShipped() {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        for (String name : names()) {
            files.put(new ResourceLocation("duality", name), shipped(name));
        }
        ProjectileLoader.INSTANCE.apply(files, null, null);
    }

    // ═══════════════════════════════════════════
    // SHIPPED CONTENT
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Every shipped projectile round-trips the movement and render types it declares")
    void shippedProjectilesKeepTheirAuthoredEnums() {
        loadAllShipped();
        List<String> wrong = new ArrayList<>();
        int checked = 0;

        for (String name : names()) {
            JsonObject raw = shipped(name);
            ProjectileDefinition definition =
                    ProjectileRegistry.lookup(new ResourceLocation(raw.get("id").getAsString()));
            if (definition == null) {
                wrong.add(name + " did not register");
                continue;
            }
            checked++;
            if (raw.has("movementType")) {
                String authored = raw.get("movementType").getAsString();
                if (!definition.getMovementType().name().equals(authored.toUpperCase(Locale.ROOT))) {
                    wrong.add(name + " declares movementType '" + authored + "' but loaded as "
                            + definition.getMovementType());
                }
            }
            if (raw.has("renderType")) {
                String authored = raw.get("renderType").getAsString();
                if (!definition.getRenderType().name().equals(authored.toUpperCase(Locale.ROOT))) {
                    wrong.add(name + " declares renderType '" + authored + "' but loaded as "
                            + definition.getRenderType());
                }
            }
        }
        assertTrue(checked > 0, "no shipped projectile loaded");
        assertTrue(wrong.isEmpty(),
                "These shipped projectiles do not fly or draw the way their JSON says: " + wrong);
    }

    @Test
    @DisplayName("Every shipped projectile registers under the id it declares")
    void shippedProjectilesAllRegister() {
        loadAllShipped();
        assertEquals(names().size(), ProjectileRegistry.getAll().size(),
                "a definition that fails validation is dropped, and every skill that names it then "
                        + "spawns nothing");
    }

    // ═══════════════════════════════════════════
    // FALLBACKS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Omitted enums use the documented defaults")
    void omittedEnumsUseTheDocumentedDefaults() {
        ProjectileDefinition definition = load("");
        assertSame(MovementType.NORMAL, definition.getMovementType());
        assertSame(ProjectileRenderType.SPRITE, definition.getRenderType());
    }

    @Test
    @DisplayName("Authored enums are matched regardless of case")
    void authoredEnumsAreCaseInsensitive() {
        ProjectileDefinition definition =
                load(",\"movementType\":\"homing\",\"renderType\":\"billboard\"");
        assertSame(MovementType.HOMING, definition.getMovementType());
        assertSame(ProjectileRenderType.BILLBOARD, definition.getRenderType());
    }

    @Test
    @DisplayName("An unrecognised movementType falls back without discarding the definition")
    void unknownMovementTypeFallsBack() {
        ProjectileDefinition definition = load(",\"movementType\":\"arcing\",\"speed\":2.5,\"pierce\":3");

        assertSame(MovementType.NORMAL, definition.getMovementType(),
                "NORMAL is the documented fallback; the point of the fix is that it is now logged");
        // The rest of the definition must survive, which is why the mistake looked like nothing at all:
        // the projectile spawned, flew and hit, just not the way it was written.
        assertEquals(2.5, definition.getSpeed(), 1.0e-9);
        assertEquals(3, definition.getPierce());
    }

    @Test
    @DisplayName("An unrecognised renderType falls back without discarding the definition")
    void unknownRenderTypeFallsBack() {
        ProjectileDefinition definition =
                load(",\"renderType\":\"model\",\"movementType\":\"LINEAR\",\"lifetime\":40");

        assertSame(ProjectileRenderType.SPRITE, definition.getRenderType());
        // A bad renderType must not take the good movementType down with it: they parse independently.
        assertSame(MovementType.LINEAR, definition.getMovementType());
        assertEquals(40, definition.getLifetime());
    }

    @Test
    @DisplayName("A definition with no id is rejected outright rather than registered half-built")
    void definitionWithoutIdIsRejected() {
        ProjectileRegistry.clear();
        ProjectileLoader.INSTANCE.apply(
                Map.of(SYNTHETIC, JsonParser.parseString("{\"speed\":1.0}")), null, null);
        assertTrue(ProjectileRegistry.getAll().isEmpty(),
                "ProjectileValidator must reject an id-less definition — the id is what skills look it "
                        + "up by, so there is nothing to register it under");
    }
}
