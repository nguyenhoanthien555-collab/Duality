package com.ember.duality.trident;

import com.ember.duality.trident.client.TridentGeoModelFactory;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The weapon's MODEL SAFETY across every display context: the geo's own envelope, the shared
 * base model's display transforms keeping that envelope inside each context's window, the
 * data-generator agreeing with the shipped JSON, and the projectile's visual size staying sane
 * against its hitbox.
 *
 * <p>The unit conventions this suite is written in: Bedrock/GeckoLib geometry is authored in pixel
 * units (16 px = 1 block), and vanilla {@code ItemTransform} display translations are ALSO pixel
 * values — the deserializer divides them by 16 — while rotations are degrees applied X-then-Y-then-Z
 * and scales are unitless multipliers. The windows below are generous safety envelopes, not pixel
 * fits: they exist to catch gross regressions (a scale typo, a translation authored in blocks
 * instead of pixels), while the exact shipped values were tuned visually against the running game
 * (Phase 2.9 fixed the first-person lean here) and are pinned by
 * {@link TridentAssetIntegrityTest#firstPersonPoseIsAStraightForwardPitch}.
 */
@DisplayName("Primordial Trident model safety")
class TridentModelSafetyTest {

    private static final Path ASSETS = Path.of("src", "main", "resources", "assets");
    private static final Path GEO = ASSETS.resolve(TridentGeoModelFactory.NAMESPACE)
            .resolve("geo/entity/primordial_trident.geo.json");
    private static final Path BASE_MODEL =
            ASSETS.resolve("duality").resolve("models/item/primordial_trident.json");
    private static final Path PROVIDER = Path.of("src", "main", "java", "com", "ember", "duality",
            "data", "ModItemModelProvider.java");
    private static final Path ENTITIES = Path.of("src", "main", "java", "com", "ember", "duality",
            "registry", "ModEntities.java");
    private static final Path RENDERER = Path.of("src", "main", "java", "com", "ember", "duality",
            "trident", "client", "TridentStrikeRenderer.java");

    private static final double PIXELS_PER_BLOCK = 16.0;

    /** ItemDisplayContext enum name -> the JSON display key the shipped base model uses. */
    private static final Map<String, String> CONTEXTS = contexts();

    private static Map<String, String> contexts() {
        Map<String, String> contexts = new LinkedHashMap<>();
        contexts.put("THIRD_PERSON_RIGHT_HAND", "thirdperson_righthand");
        contexts.put("THIRD_PERSON_LEFT_HAND", "thirdperson_lefthand");
        contexts.put("FIRST_PERSON_RIGHT_HAND", "firstperson_righthand");
        contexts.put("FIRST_PERSON_LEFT_HAND", "firstperson_lefthand");
        contexts.put("GUI", "gui");
        contexts.put("GROUND", "ground");
        contexts.put("FIXED", "fixed");
        contexts.put("HEAD", "head");
        return contexts;
    }

    // ----------------------------------------------------------------------------------------------------
    // geo envelope and atlas fit
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(geo) the mesh bounds are a hand-weapon envelope and its UVs stay inside the atlas")
    void meshBoundsAreAHandWeaponEnvelopeAndUvsStayInsideTheAtlas() throws IOException {
        double[] bounds = meshBounds();
        double width = (bounds[1] - bounds[0]) / PIXELS_PER_BLOCK;
        double length = (bounds[3] - bounds[2]) / PIXELS_PER_BLOCK;
        double depth = (bounds[5] - bounds[4]) / PIXELS_PER_BLOCK;
        double minY = bounds[2] / PIXELS_PER_BLOCK;

        assertTrue(width > 0.0 && width <= 0.75,
                "the prong fan is " + width + " blocks wide - wider than 0.75 is a fork, not a "
                        + "trident, and bleeds outside the hand poses");
        assertTrue(length >= 1.0 && length <= 2.2,
                "the weapon is " + length + " blocks long - shorter than 1.0 reads as a dagger, "
                        + "longer than 2.2 is a pike taller than the wielder");
        assertTrue(depth > 0.0 && depth <= 0.5,
                "the weapon is " + depth + " blocks deep - a planar mesh would vanish edge-on");
        assertTrue(minY >= -0.0625,
                "the weapon dips " + minY + " blocks below its origin - the grip must sit at the "
                        + "hand, not under it");

        double[] uv = uvBounds();
        // The exporter lays the weapon art out edge-to-edge across the atlas width (u spans the
        // full [0, 512]) and leaves the v margins; the safety contract is that no UV leaves the
        // atlas - an out-of-atlas texel samples the neighbouring row/column or wraps, which is
        // texture bleed on every Aspect of the family at once.
        assertTrue(uv[0] >= 0.0 && uv[1] <= 512.0,
                "u leaves the 512-wide atlas: [" + uv[0] + ", " + uv[1] + "]");
        assertTrue(uv[2] >= 0.0 && uv[3] <= 512.0,
                "v leaves the 512-tall atlas: [" + uv[2] + ", " + uv[3] + "]");
    }

    // ----------------------------------------------------------------------------------------------------
    // display-context fit
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(display) every display context keeps the weapon inside that context's window")
    void everyDisplayContextKeepsTheWeaponInsideItsWindow() throws IOException {
        double[] bounds = meshBounds();
        JsonObject display = baseModelDisplay();
        for (Window window : WINDOWS) {
            assertTrue(display.has(window.context),
                    "the shared base model must author " + window.context);
            double[] extent = transformedExtent(display.getAsJsonObject(window.context), bounds);
            String failure = window.describeFailure(extent);
            assertTrue(failure == null, failure);
        }
    }

    /** The safety envelope per context, in blocks, with the reason each bound exists. */
    private static final List<Window> WINDOWS = windows();

    private static List<Window> windows() {
        List<Window> windows = new ArrayList<>();
        // The GUI slot renders a 16x16-pixel window - half a block to each side of the slot centre.
        // A weapon outside it bleeds into the neighbouring slots or the tooltip frame.
        windows.add(new Window("gui", 0.5, "the inventory/hotbar slot is half a block to each "
                + "side of centre", -0.5, 0.5, 1.0e3,
                "the GUI renders a flat billboard - only the slot's x and y matter"));
        // A ground item sits on its origin: any part below y=0 is inside the floor, and a tall
        // stack of dropped weapons must not tower over the player.
        windows.add(new Window("ground", 0.75, "a dropped weapon may not sprawl across the ground",
                0.0, 1.25, 0.75, "and may neither sink into the floor nor tower over the player"));
        // In the third person the weapon is carried, not screen-filling: it stays within a
        // metreal-ish reach of the hand and never below the ground the wielder stands on.
        for (String hand : List.of("thirdperson_righthand", "thirdperson_lefthand")) {
            windows.add(new Window(hand, 1.0, "a carried weapon may not sprawl sideways",
                    -0.75, 1.8, 1.0, "and may not reach the ground through the hand or screen-fill"));
        }
        // The first person is the wielder's own view: lateral bleed hits the screen edge, and the
        // tip reaching too far back intersects the camera (the near-plane clip every player knows).
        for (String hand : List.of("firstperson_righthand", "firstperson_lefthand")) {
            windows.add(new Window(hand, 0.75, "a held weapon may not bleed to the screen edge",
                    -0.75, 1.0, 1.0, "and may not swing behind the camera into the near plane"));
        }
        // An item frame holds roughly a block's interior; a long weapon may overlap the frame's
        // border by design (vanilla's own trident does), but not dwarf the frame entirely.
        windows.add(new Window("fixed", 0.75, "a framed weapon may not sprawl sideways",
                -1.25, 1.25, 0.75, "and may overlap the frame border without dwarfing the frame"));
        // The head context carries the weapon above the head like a standard - it must clear the
        // head itself (y >= 0.5 above the context origin) without becoming a parade float.
        windows.add(new Window("head", 1.0, "a head-carried weapon may not sprawl sideways",
                0.5, 2.5, 1.0, "and must clear the head without becoming a parade float"));
        return windows;
    }

    // ----------------------------------------------------------------------------------------------------
    // the generator agrees with the shipped model
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(datagen) the model provider emits exactly the shipped base model's transforms")
    void providerAgreesWithTheShippedBaseModel() throws IOException {
        // The shipped JSON under src/main/resources is what the game loads (the generated-resources
        // tree carries no copy of this file), so it is the presentation authority - but the
        // datagen provider once disagreed with it on the GUI translation, and a future data
        // generation run would have silently overwritten the tuned fit. The two must agree on all
        // eight contexts.
        String source = Files.readString(PROVIDER, StandardCharsets.UTF_8);
        JsonObject display = baseModelDisplay();
        for (Map.Entry<String, String> context : CONTEXTS.entrySet()) {
            Matcher chain = Pattern.compile("ItemDisplayContext\\." + context.getKey()
                    + "\\)\\s*\\.rotation\\(([^)]*)\\)\\s*\\.translation\\(([^)]*)\\)\\s*"
                    + "\\.scale\\(([^)]*)\\)").matcher(source);
            assertTrue(chain.find(),
                    "the provider must author " + context.getKey() + " - a missing context falls "
                            + "back to builtin/entity's identity transform");
            double[] rotation = literals(chain.group(1));
            double[] translation = literals(chain.group(2));
            double[] scale = literals(chain.group(3));
            assertEquals(3, rotation.length, context.getKey() + " rotation must be a triple");
            assertEquals(3, translation.length, context.getKey() + " translation must be a triple");
            assertEquals(1, scale.length, context.getKey() + " scale must be uniform");

            JsonObject json = display.getAsJsonObject(context.getValue());
            assertTriple(json, "rotation", rotation, context.getValue());
            assertTriple(json, "translation", translation, context.getValue());
            JsonArray jsonScale = json.getAsJsonArray("scale");
            assertEquals(3, jsonScale.size(), context.getValue() + " scale must be a triple");
            for (int i = 0; i < 3; i++) {
                assertEquals(scale[0], jsonScale.get(i).getAsDouble(), 1.0e-9,
                        context.getValue() + " scale must be uniform and match the provider");
            }
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // projectile visual sanity
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(projectile) the flying weapon's visual stays sane against its hitbox and shadow")
    void projectileVisualStaysSaneAgainstItsHitbox() throws IOException {
        // The strike entity renders the production mesh itself - the renderer applies no scale of
        // its own - so the geo bounds ARE the in-flight visual. The hitbox is the vanilla-trident
        // 0.5x0.5 the registration pins; a thrown spear's visual may overhang its collision box
        // (vanilla's trident does), but not absurdly.
        double[] bounds = meshBounds();
        double visualLength = (bounds[3] - bounds[2]) / PIXELS_PER_BLOCK;
        double visualWidth = (bounds[1] - bounds[0]) / PIXELS_PER_BLOCK;

        Matcher sized = Pattern.compile("TRIDENT_STRIKE[\\s\\S]{0,400}?\\.sized\\("
                + "([0-9.]+)f,\\s*([0-9.]+)f\\)").matcher(
                Files.readString(ENTITIES, StandardCharsets.UTF_8));
        assertTrue(sized.find(), "the TRIDENT_STRIKE registration must size its hitbox");
        double hitbox = Double.parseDouble(sized.group(1));
        assertTrue(visualLength <= 4.0 * hitbox,
                "the flying weapon is " + visualLength + " blocks long against a " + hitbox
                        + " hitbox - the visual overhang is beyond spear-like");
        assertTrue(visualWidth <= hitbox,
                "the flying weapon is " + visualWidth + " blocks wide against a " + hitbox
                        + " hitbox - wider than its own collision");

        String renderer = Files.readString(RENDERER, StandardCharsets.UTF_8);
        assertFalse(renderer.contains("scale("),
                "the renderer must not rescale the mesh - the visual-vs-hitbox contract above is "
                        + "computed from the geo bounds at renderer scale 1");
        Matcher shadow = Pattern.compile("shadowRadius\\s*=\\s*([0-9.]+)f").matcher(renderer);
        assertTrue(shadow.find(), "the renderer must own an explicit shadow radius");
        double shadowRadius = Double.parseDouble(shadow.group(1));
        assertTrue(shadowRadius <= hitbox,
                "the shadow (" + shadowRadius + ") is wider than the hitbox (" + hitbox
                        + ") - the blob would read as a bug under the flying weapon");
    }

    // ----------------------------------------------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------------------------------------------

    /**
     * The mesh's static bounds in GEO PIXEL units, as {@code [minX, maxX, minY, maxY, minZ, maxZ]}.
     * Bedrock poly_mesh positions are model-space (the rig carries pivots only, pinned by the
     * integrity suite), so the raw min/max over every render bone's positions is the whole weapon.
     */
    private static double[] meshBounds() throws IOException {
        double[] bounds = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE};
        for (JsonElement boneElement : geoBones()) {
            JsonObject mesh = boneElement.getAsJsonObject().getAsJsonObject("poly_mesh");
            if (mesh == null) {
                continue;
            }
            JsonArray positions = mesh.getAsJsonArray("positions");
            for (int i = 0; i < positions.size(); i += 3) {
                for (int axis = 0; axis < 3; axis++) {
                    double value = positions.get(i + axis).getAsDouble();
                    int min = axis * 2;
                    int max = axis * 2 + 1;
                    bounds[min] = Math.min(bounds[min], value);
                    bounds[max] = Math.max(bounds[max], value);
                }
            }
        }
        for (double bound : bounds) {
            assertTrue(bound != Double.MAX_VALUE && bound != -Double.MAX_VALUE,
                    "the geo carries no mesh positions");
        }
        return bounds;
    }

    /** The atlas bounds as {@code [minU, maxU, minV, maxV]} in texels. */
    private static double[] uvBounds() throws IOException {
        double[] bounds = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE};
        for (JsonElement boneElement : geoBones()) {
            JsonObject mesh = boneElement.getAsJsonObject().getAsJsonObject("poly_mesh");
            if (mesh == null) {
                continue;
            }
            JsonArray uvs = mesh.getAsJsonArray("uvs");
            for (int i = 0; i < uvs.size(); i += 2) {
                double u = uvs.get(i).getAsDouble();
                double v = uvs.get(i + 1).getAsDouble();
                bounds[0] = Math.min(bounds[0], u);
                bounds[1] = Math.max(bounds[1], u);
                bounds[2] = Math.min(bounds[2], v);
                bounds[3] = Math.max(bounds[3], v);
            }
        }
        return bounds;
    }

    private static JsonArray geoBones() throws IOException {
        try (var reader = Files.newBufferedReader(GEO, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                    .getAsJsonArray("bones");
        }
    }

    private static JsonObject baseModelDisplay() throws IOException {
        try (var reader = Files.newBufferedReader(BASE_MODEL, StandardCharsets.UTF_8)) {
            JsonObject model = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject display = model.getAsJsonObject("display");
            assertNotNull(display, "the shared base model must own the display transforms");
            return display;
        }
    }

    /**
     * The transformed weapon extent in BLOCKS for one display context, as
     * {@code [minX, maxX, minY, maxY, minZ, maxZ]}: vanilla's {@code ItemTransform.apply} pushes
     * the translation (already pixels -> blocks), then the rotation (X, then Y, then Z), then the
     * scale - i.e. {@code R(rotation) * (scale * model) + translation}, applied to the mesh bounds'
     * eight corners. The mesh is converted from geo pixels to blocks first.
     */
    private static double[] transformedExtent(JsonObject context, double[] bounds) {
        JsonArray rotation = context.getAsJsonArray("rotation");
        JsonArray translation = context.getAsJsonArray("translation");
        JsonArray scale = context.getAsJsonArray("scale");
        double[] extent = {Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int corner = 0; corner < 8; corner++) {
            double x = bounds[(corner & 1) == 0 ? 0 : 1] / PIXELS_PER_BLOCK;
            double y = bounds[(corner & 2) == 0 ? 2 : 3] / PIXELS_PER_BLOCK;
            double z = bounds[(corner & 4) == 0 ? 4 : 5] / PIXELS_PER_BLOCK;
            // scale, then rotate (Z, then Y, then X - vanilla rotationXYZ), then translate.
            double[] rotated = rotate(rotation, x, y, z, scale);
            double finalX = rotated[0] + translation.get(0).getAsDouble() / PIXELS_PER_BLOCK;
            double finalY = rotated[1] + translation.get(1).getAsDouble() / PIXELS_PER_BLOCK;
            double finalZ = rotated[2] + translation.get(2).getAsDouble() / PIXELS_PER_BLOCK;
            extent[0] = Math.min(extent[0], finalX);
            extent[1] = Math.max(extent[1], finalX);
            extent[2] = Math.min(extent[2], finalY);
            extent[3] = Math.max(extent[3], finalY);
            extent[4] = Math.min(extent[4], finalZ);
            extent[5] = Math.max(extent[5], finalZ);
        }
        return extent;
    }

    private static double[] rotate(JsonArray rotation, double x, double y, double z,
                                   JsonArray scale) {
        double sx = x * scale.get(0).getAsDouble();
        double sy = y * scale.get(1).getAsDouble();
        double sz = z * scale.get(2).getAsDouble();
        double ax = Math.toRadians(rotation.get(0).getAsDouble());
        double ay = Math.toRadians(rotation.get(1).getAsDouble());
        double az = Math.toRadians(rotation.get(2).getAsDouble());
        // JOML rotationXYZ composes Z first, then Y, then X onto the vector.
        if (az != 0.0) {
            double c = Math.cos(az);
            double s = Math.sin(az);
            double nx = sx * c - sy * s;
            sy = sx * s + sy * c;
            sx = nx;
        }
        if (ay != 0.0) {
            double c = Math.cos(ay);
            double s = Math.sin(ay);
            double nx = sx * c + sz * s;
            sz = -sx * s + sz * c;
            sx = nx;
        }
        if (ax != 0.0) {
            double c = Math.cos(ax);
            double s = Math.sin(ax);
            double ny = sy * c - sz * s;
            sz = sy * s + sz * c;
            sy = ny;
        }
        return new double[]{sx, sy, sz};
    }

    private static void assertTriple(JsonObject context, String channel, double[] expected,
                                     String contextName) {
        JsonArray json = context.getAsJsonArray(channel);
        assertEquals(3, json.size(), contextName + " " + channel + " must be a triple");
        for (int i = 0; i < 3; i++) {
            assertEquals(expected[i], json.get(i).getAsDouble(), 1.0e-9,
                    contextName + " " + channel + " component " + i
                            + " disagrees between the provider and the shipped base model - a "
                            + "data generation run would overwrite the tuned transform");
        }
    }

    private static double[] literals(String argumentList) {
        String[] parts = argumentList.split(",");
        double[] values = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = Double.parseDouble(parts[i].trim().replaceFirst("[fF]$", ""));
        }
        return values;
    }

    /** One display context's safety window in blocks, with the failure prose for each axis. */
    private record Window(String context, double xLimit, String xWhy,
                          double yMin, double yMax, double zLimit, String yzWhy) {

        private String describeFailure(double[] extent) {
            if (Math.abs(extent[0]) > xLimit || Math.abs(extent[1]) > xLimit) {
                return context + " spans x [" + extent[0] + ", " + extent[1] + "] - " + xWhy;
            }
            if (extent[2] < yMin || extent[3] > yMax) {
                return context + " spans y [" + extent[2] + ", " + extent[3] + "] - " + yzWhy;
            }
            if (Math.abs(extent[4]) > zLimit || Math.abs(extent[5]) > zLimit) {
                return context + " spans z [" + extent[4] + ", " + extent[5] + "] - " + yzWhy;
            }
            return null;
        }
    }
}
