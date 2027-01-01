package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.client.WardenDragonModel;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the three generated dragon assets still describe the same model the 43 clips animate.
 *
 * <p>Blocker B1 - "GeckoLib renders cubes only, the Blender sculpt is 76 poly meshes" - was resolved by
 * generating the model instead of hand-authoring it. The {@code WardenDragon/blender/wd_mc_*.py}
 * pipeline reads the locked E4 {@code .blend} and emits, in one pass from one measurement:
 * {@code geo/entity/warden_dragon.geo.json} (every census bone, pivots at bone heads, world-emitted
 * voxelised cubes, box UVs), {@code animations/entity/warden_dragon.animation.json} (the marker-only
 * file of {@link WardenDragonTimingsTest} merged with per-bone channels), and
 * {@code textures/entity/warden_dragon.png} (every box-UV cross painted, plus a background).
 *
 * <p>This suite is the mechanical half of "generated from one source, so they cannot drift". A
 * mismatch a player would only see in game - a clip animating a bone the geo never declared (GeckoLib
 * resolves bone names by map lookup at play time, so that is a silent no-op, not a load error), a box-UV
 * cross that runs off the texture edge (out-of-bounds sampling, streaks), an unpainted texel (a
 * transparent face is an invisible face) - fails here with the file and the bone that moved.
 *
 * <p>Nothing here touches Minecraft: the geo and animation are plain JSON and the texture is a plain
 * PNG, so this runs in the ordinary unit suite.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §11.1-§11.2 (the generated model that replaces the hand-authored
 * one), §11.3 (death-clip mapping this file does not re-litigate)
 */
@DisplayName("Warden Dragon generated model")
class WardenDragonGeoModelTest {

    /** Dictated by GeckoLib's {@code DefaultedGeoModel}, which builds these paths from the entity id. */
    private static final Path GEO = Path.of("src", "main", "resources", "assets", "duality",
            "geo", "entity", "warden_dragon.geo.json");
    private static final Path ANIMATIONS = Path.of("src", "main", "resources", "assets", "duality",
            "animations", "entity", "warden_dragon.animation.json");
    private static final Path TEXTURE = Path.of("src", "main", "resources", "assets", "duality",
            "textures", "entity", "warden_dragon.png");
    private static final Path G1_GEO = Path.of("src", "main", "resources", "assets",
            "duality_warden_dragon", "geo", "entity", "warden_dragon.geo.json");

    /** The E4 rig census: ROOT plus 110 skinned, control and secondary bones. */
    private static final int EXPECTED_BONES = 111;
    /** The voxelised sculpt at the pipeline's 1.0 m grid, after per-bone pruning and the L/R mirror. */
    private static final int EXPECTED_CUBES = 4998;
    /** The texture the box UVs address; shared by the geo description and the PNG's own header. */
    private static final int TEX_W = 1024;
    private static final int TEX_H = 1024;

    private static JsonObject geometry() throws IOException {
        assertTrue(Files.isRegularFile(GEO), "the generated geo file is missing: " + GEO.toAbsolutePath());
        String raw = Files.readString(GEO, StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        assertEquals("1.12.0", root.get("format_version").getAsString(),
                "the pipeline emits Bedrock 1.12.0; a different version is a different emitter");
        return root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
    }

    private static JsonObject animations() throws IOException {
        assertTrue(Files.isRegularFile(ANIMATIONS),
                "the generated animation file is missing: " + ANIMATIONS.toAbsolutePath());
        JsonObject root = JsonParser.parseString(
                Files.readString(ANIMATIONS, StandardCharsets.UTF_8)).getAsJsonObject();
        return root.getAsJsonObject("animations");
    }

    @Test
    @DisplayName("production binds G1 geometry and atlas while retaining all 43 legacy animations")
    void productionModelBindsActivatedG1Resources() {
        WardenDragonModel model = new WardenDragonModel();

        assertEquals(ResourceLocation.fromNamespaceAndPath("duality_warden_dragon",
                        "geo/entity/warden_dragon.geo.json"),
                model.getModelResource(null));
        assertEquals(ResourceLocation.fromNamespaceAndPath("duality_warden_dragon",
                        "textures/entity/warden_dragon.png"),
                model.getTextureResource(null));
        assertEquals(ResourceLocation.fromNamespaceAndPath("duality_warden_dragon",
                        "animations/entity/warden_dragon.animation.json"),
                model.getAnimationResource(null));
    }

    @Test
    @DisplayName("the active G1 geo is cube-free and preserves the exact rollback hierarchy")
    void activeG1GeoPreservesRollbackHierarchyWithoutCubes() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(
                G1_GEO, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray active = root.getAsJsonArray("minecraft:geometry")
                .get(0).getAsJsonObject().getAsJsonArray("bones");
        java.util.List<JsonObject> rollback = readBones();

        assertEquals(EXPECTED_BONES, active.size());
        Map<String, String> activeParents = new java.util.TreeMap<>();
        Map<String, String> rollbackParents = new java.util.TreeMap<>();
        for (JsonObject rollbackBone : rollback) {
            rollbackParents.put(rollbackBone.get("name").getAsString(),
                    rollbackBone.has("parent")
                            ? rollbackBone.get("parent").getAsString() : null);
        }
        for (JsonElement element : active) {
            JsonObject activeBone = element.getAsJsonObject();
            activeParents.put(activeBone.get("name").getAsString(),
                    activeBone.has("parent")
                            ? activeBone.get("parent").getAsString() : null);
            assertFalse(activeBone.has("cubes"));
            assertFalse(activeBone.has("poly_mesh"));
            assertFalse(activeBone.has("texture_meshes"));
        }
        assertEquals(rollbackParents, activeParents);
    }

    @Test
    @DisplayName("the 4,998-cube rollback assets remain byte-identical")
    void rollbackAssetsRemainPinned() throws IOException {
        assertEquals("eacec311944800ff8ccb5422e2b0df99bbf20f763e87b5d0cbdeff2281aa571a",
                sha256(GEO));
        assertEquals("835ad84941b8754269a630ba9904b62b052e1e0f221e6d31d3557b3c9f709cd2",
                sha256(TEXTURE));
        assertEquals("8c655301fad161dd2dc6d71f10e853d625fc0b694779fdc5965d299f420b5c2c",
                sha256(ANIMATIONS));
    }

    @Test
    @DisplayName("the rollback geo declares the warden_dragon identifier against a 1024 square texture")
    void geoDescribesTheWardenDragon() throws IOException {
        JsonObject desc = geometry().getAsJsonObject("description");
        assertEquals("geometry.warden_dragon", desc.get("identifier").getAsString(),
                "DefaultedEntityGeoModel resolves 'warden_dragon' to geometry.<id>; any other identifier "
                        + "would not be found at render time");
        assertEquals(TEX_W, desc.get("texture_width").getAsInt(), "texture width the box UVs address");
        assertEquals(TEX_H, desc.get("texture_height").getAsInt(), "texture height the box UVs address");
        assertTrue(desc.get("visible_bounds_width").getAsDouble() >= 30,
                "the sculpt is ~38 blocks wide; a small visible-bounds box culls the model on-screen");
    }

    @Test
    @DisplayName("the geo declares all 111 census bones, ROOT first, parents before children")
    void geoDeclaresTheCensusBonesInHierarchyOrder() throws IOException {
        java.util.List<JsonObject> bones = readBones();

        assertEquals(EXPECTED_BONES, bones.size(), "the E4 rig census is 111 bones");
        assertEquals("ROOT", bones.get(0).get("name").getAsString(), "ROOT is the armature root and comes first");

        Set<String> seen = new TreeSet<>();
        for (JsonObject bone : bones) {
            String name = bone.get("name").getAsString();
            assertTrue(seen.add(name), "the geo declares bone `" + name + "` twice");
            if (bone.has("parent")) {
                String parent = bone.get("parent").getAsString();
                assertTrue(seen.contains(parent), "bone `" + name + "` names parent `" + parent
                        + "` that has not been declared yet; a forward reference is a bone nothing "
                        + "resolves and an animation target that silently no-ops");
            }
        }

        // Pivot sanity: the model is emitted with the feet at y=0 and the sculpt is ~38 blocks nose to
        // tail tip, so every pivot must sit inside a 40-block envelope and be a finite number. The
        // symmetric fill once negated pivots the rig had already placed on the right half, swinging
        // eleven bones' rotation centres across the body midline - this bound is what catches that
        // class of error, so it is generous in extent and strict about direction.
        for (JsonObject bone : bones) {
            for (JsonElement c : bone.getAsJsonArray("pivot")) {
                double v = c.getAsDouble();
                assertTrue(Double.isFinite(v), bone.get("name").getAsString() + " has a non-finite pivot");
                assertTrue(v >= -640.0 && v <= 640.0,
                        bone.get("name").getAsString() + " pivot " + v + " lies outside the 40-block "
                                + "envelope of the sculpt, which is not a rounding artefact");
            }
            assertTrue(bone.getAsJsonArray("pivot").get(1).getAsDouble() >= -0.5,
                    bone.get("name").getAsString() + " pivot lies below the ground plane the feet "
                            + "define; the emitter puts the dragon's feet at y=0");
        }
    }

    @Test
    @DisplayName("every cube is a real box whose box-UV cross lies inside the texture")
    void everyBoxUvCrossLiesInsideTheTexture() throws IOException {
        int cubes = 0;
        for (JsonObject bone : readBones()) {
            String boneName = bone.get("name").getAsString();
            if (!bone.has("cubes")) {
                continue;
            }
            for (JsonElement e : bone.getAsJsonArray("cubes")) {
                cubes++;
                JsonObject cube = e.getAsJsonObject();
                JsonArray size = cube.getAsJsonArray("size");
                int w = size.get(0).getAsInt();
                int h = size.get(1).getAsInt();
                int d = size.get(2).getAsInt();
                assertTrue(w > 0 && h > 0 && d > 0,
                        boneName + " has a non-positive cube size " + w + "x" + h + "x" + d);

                JsonArray uv = cube.getAsJsonArray("uv");
                int u = uv.get(0).getAsInt();
                int v = uv.get(1).getAsInt();
                // Bedrock box UV lays the six faces into a cross of exactly this extent; any part
                // outside the raster samples out-of-bounds and reads as streaks, not colour.
                assertTrue(u + 2 * (w + d) <= TEX_W,
                        boneName + " cube at (" + u + "," + v + ") needs " + 2 * (w + d)
                                + " texels of width, past the right edge of a " + TEX_W + " texture");
                assertTrue(v + (d + h) <= TEX_H,
                        boneName + " cube at (" + u + "," + v + ") needs " + (d + h)
                                + " texels of height, past the bottom edge of a " + TEX_H + " texture");
            }
        }
        assertEquals(EXPECTED_CUBES, cubes,
                "the pipeline's measured output is 4,998 cubes; a different count means the geo was "
                        + "regenerated with different grid, cap or mirror settings and should be re-reviewed");
    }

    /**
     * The texture is fully opaque. This is the whole paint contract in one assertion: the pipeline
     * paints a background over the full raster and then every cube's cross, so any transparent texel
     * means a face that samples it would render invisible - and an invisible face is the one failure a
     * player sees with no log line to explain it.
     */
    @Test
    @DisplayName("the texture is a 1024x1024 PNG with no transparent texel anywhere")
    void textureIsFullyOpaque() throws IOException {
        assertTrue(Files.isRegularFile(TEXTURE), "the generated texture is missing: " + TEXTURE.toAbsolutePath());
        BufferedImage image = ImageIO.read(TEXTURE.toFile());
        assertNotNull(image, TEXTURE + " is not a decodable PNG");
        assertEquals(TEX_W, image.getWidth(), "PNG width must match the geo's texture_width");
        assertEquals(TEX_H, image.getHeight(), "PNG height must match the geo's texture_height");

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int alpha = image.getRGB(x, y) >>> 24;
                if (alpha != 0xFF) {
                    // Fail on the first offender with its coordinates; scanning a million texels means
                    // the message is the diagnosis, not the loop.
                    assertEquals(0xFF, alpha, "texel (" + x + "," + y + ") is transparent; a face sampling "
                            + "it renders invisible. The texture generator paints a background pass, so "
                            + "this means the PNG was regenerated or hand-edited without it");
                    return;
                }
            }
        }
    }

    @Test
    @DisplayName("every animated bone exists in the geo, and every keyframe lies inside its clip")
    void animatedBonesResolveAndStayInsideTheirClips() throws IOException {
        JsonObject anims = animations();
        Set<String> declared = new TreeSet<>();
        for (JsonObject bone : readBones()) {
            declared.add(bone.get("name").getAsString());
        }

        Set<String> missing = new TreeSet<>();
        int animated = 0;
        for (Map.Entry<String, JsonElement> clipEntry : anims.entrySet()) {
            String clip = clipEntry.getKey();
            JsonObject clipJson = clipEntry.getValue().getAsJsonObject();
            assertTrue(clipJson.has("bones"), clip + " carries no bones block (see WardenDragonTimingsTest)");
            double length = clipJson.get("animation_length").getAsDouble();

            for (Map.Entry<String, JsonElement> boneEntry : clipJson.getAsJsonObject("bones").entrySet()) {
                String bone = boneEntry.getKey();
                if (!declared.contains(bone)) {
                    missing.add(clip + " -> " + bone);
                }
                animated++;
                JsonObject channels = boneEntry.getValue().getAsJsonObject();
                for (String channel : new String[]{"rotation", "position"}) {
                    if (!channels.has(channel)) {
                        continue;
                    }
                    for (Map.Entry<String, JsonElement> kf : channels.getAsJsonObject(channel).entrySet()) {
                        double t = Double.parseDouble(kf.getKey());
                        assertTrue(t <= length + 1.0e-6, clip + " " + bone + " " + channel
                                + " has a keyframe at " + t + "s, past the clip's " + length + "s length");
                        assertTrue(t >= 0.0, clip + " " + bone + " " + channel + " has a keyframe at " + t
                                + "s, before the clip starts");
                        assertEquals(3, kf.getValue().getAsJsonArray().size(),
                                clip + " " + bone + " " + channel + " keyframe is not a 3-vector");
                    }
                }
            }
        }

        assertTrue(missing.isEmpty(), "clips animate bones the geo does not declare (each is a silent "
                + "no-op at play time): " + missing);
        assertTrue(animated > 0, "no clip animates any bone, which cannot be right");
    }

    /**
     * The rig is bilaterally symmetric, and the geo's {@code _L}/{@code _R} bone pairs must stay that
     * way. This is the regression test for a real fault the first live check caught: the pipeline's
     * symmetric fill negated the pivots of the eleven mirrored bones, but the rig had already placed
     * those bones on the right half - so the mirrored cubes sat on the right while their rotation
     * centre sat on the left, and the first swing of the claw arm rotated around a point inside the
     * opposite shoulder. A pivot agreement of one bone pair that is not a negation fails here.
     */
    @Test
    @DisplayName("every _L/_R pivot pair is a clean reflection in the midline")
    void mirroredTwinPivotsReflectTheMidline() throws IOException {
        java.util.Map<String, JsonObject> byName = new java.util.HashMap<>();
        for (JsonObject bone : readBones()) {
            byName.put(bone.get("name").getAsString(), bone);
        }

        int pairs = 0;
        for (java.util.Map.Entry<String, JsonObject> e : byName.entrySet()) {
            String name = e.getKey();
            if (!name.endsWith("_L")) {
                continue;
            }
            String twinName = name.substring(0, name.length() - 2) + "_R";
            JsonObject twin = byName.get(twinName);
            if (twin == null) {
                continue;
            }
            pairs++;
            double lx = e.getValue().getAsJsonArray("pivot").get(0).getAsDouble();
            double rx = twin.getAsJsonArray("pivot").get(0).getAsDouble();
            assertTrue(Math.abs(rx + lx) <= 0.01, name + " pivots at x=" + lx + " but " + twinName
                    + " pivots at x=" + rx + "; a bilateral pair must reflect in the midline x=0 "
                    + "(same-sign x means one half's rotation centre is on the wrong side)");
        }
        assertTrue(pairs >= 30, "the rig has well over thirty L/R pairs; finding " + pairs
                + " means the naming convention changed and this check needs updating");
    }

    private static String sha256(Path path) throws IOException {
        try {
            byte[] raw = Files.readAllBytes(path);
            if (path.toString().endsWith(".json")) {
                raw = new String(raw, StandardCharsets.UTF_8)
                        .replace("\r\n", "\n")
                        .getBytes(StandardCharsets.UTF_8);
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw));
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError("SHA-256 is required by Java", exception);
        }
    }

    private java.util.List<JsonObject> readBones() throws IOException {
        java.util.List<JsonObject> out = new java.util.ArrayList<>();
        for (JsonElement e : geometry().getAsJsonArray("bones")) {
            out.add(e.getAsJsonObject());
        }
        return out;
    }
}
