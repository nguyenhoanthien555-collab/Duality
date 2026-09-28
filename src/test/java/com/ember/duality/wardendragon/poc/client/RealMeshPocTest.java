package com.ember.duality.wardendragon.poc.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import javax.imageio.ImageIO;

import org.joml.Vector3f;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.loading.json.raw.ModelProperties;
import software.bernie.geckolib.loading.json.raw.PolyMesh;
import software.bernie.geckolib.loading.json.raw.PolysUnion;

/**
 * The fail-loud half of the real-mesh POC. The POC's whole contract is that
 * the horn renders as REAL TRIANGLES on the REAL LEFT HORN BONES - so every
 * way this could silently degrade into the old cube approximation is either
 * an assertion here (file-level) or a thrown exception in
 * {@link RealMeshPocModelFactory}/{@link PolyMeshQuads} (bake-level). A
 * successful fallback to cubes is NOT success, and this suite is what makes
 * that impossible to miss.
 *
 * <p>Two layers:
 * <ul>
 *   <li>ASSET CONTRACT: the generated {@code duality_poc} geo declares the
 *       production bone chain with production pivots, carries poly_mesh on
 *       exactly the three left horn bones, carries NO cubes anywhere, and
 *       its arrays are internally consistent with the exporter's recorded
 *       counts (source 1,942 triangles -&gt; converted 1,743 -&gt; 6,972
 *       rendered vertices)</li>
 *   <li>CONVERSION CONTRACT: {@link PolyMeshQuads} turns a parsed PolyMesh
 *       into one degenerate quad per triangle with the exact coordinate
 *       mirror the stock cube baker applies, and throws on every malformed
 *       input</li>
 * </ul>
 *
 * <p>Nothing here boots Minecraft: the geo is plain JSON, the texture a
 * plain PNG, and the converter's inputs and outputs are plain records (the
 * {@code net.minecraft} types it touches are constructor-only classes with
 * no registry bootstrap).
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/REAL_MODEL_PRESERVATION_AUDIT.md - section 15 (the POC
 * this suite enforces) and section 6 option C (the factory path it protects)
 */
@DisplayName("Warden Dragon real-mesh POC")
class RealMeshPocTest {

    private static final Path POC_GEO = Path.of("src", "main", "resources",
            "assets", "duality_poc", "geo", "entity", "horn_poc.geo.json");
    private static final Path POC_TEXTURE = Path.of("src", "main", "resources",
            "assets", "duality_poc", "textures", "entity", "horn_poc.png");
    private static final Path PRODUCTION_GEO = Path.of("src", "main", "resources",
            "assets", "duality", "geo", "entity", "warden_dragon.geo.json");
    private static final Path PRODUCTION_ANIMATIONS = Path.of("src", "main",
            "resources", "assets", "duality", "animations", "entity",
            "warden_dragon.animation.json");

    /** The exporter's recorded, per-bone triangle counts (wd_poc_mesh_data.json). */
    private static final int EXPECTED_TOTAL_TRIS = 1743;
    private static final int EXPECTED_TOTAL_VERTS = 689;
    private static final int TEX = 256;

    /** The only bones that may carry geometry, per RealMeshPocModelFactory. */
    private static final Set<String> EXPECTED_MESH_BONES =
            RealMeshPocModelFactory.EXPECTED_MESH_BONES;

    private static JsonObject pocGeometry() throws IOException {
        assertTrue(Files.isRegularFile(POC_GEO), "the POC geo is missing: " + POC_GEO.toAbsolutePath());
        JsonObject root = JsonParser.parseString(
                Files.readString(POC_GEO, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("1.12.0", root.get("format_version").getAsString(),
                "the POC geo is emitted by wd_poc_mesh.py, which writes Bedrock 1.12.0");
        return root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
    }

    @Test
    @DisplayName("the geo carries the real poly_mesh on exactly the three left horn bones")
    void geoCarriesPolyMeshOnTheLeftHornBones() throws IOException {
        JsonObject desc = pocGeometry().getAsJsonObject("description");
        assertEquals(TEX, desc.get("texture_width").getAsInt());
        assertEquals(TEX, desc.get("texture_height").getAsInt());

        int totalTris = 0;
        int totalVerts = 0;
        Set<String> meshBones = new TreeSet<>();
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            if (!bone.has("poly_mesh")) {
                continue;
            }
            String name = bone.get("name").getAsString();
            assertTrue(EXPECTED_MESH_BONES.contains(name),
                    "poly_mesh on bone '" + name + "', which the POC factory does not expect "
                            + "(wrong bone or wrong side)");
            meshBones.add(name);
            JsonObject mesh = bone.getAsJsonObject("poly_mesh");

            double[] positions = flat(mesh.get("positions"));
            double[] uvs = flat(mesh.get("uvs"));
            JsonArray polys = mesh.getAsJsonArray("polys");
            assertEquals(0, positions.length % 3, name + ": positions must be flat [x,y,z] triples");
            assertEquals(0, uvs.length % 2, name + ": uvs must be flat [u,v] pairs");
            assertEquals(positions.length / 3, uvs.length / 2,
                    name + ": position and uv counts disagree");
            assertTrue(polys.size() > 0, name + ": zero triangles - the horn exported empty");

            int verts = positions.length / 3;
            for (JsonElement polyElement : polys) {
                JsonArray poly = polyElement.getAsJsonArray();
                assertEquals(3, poly.size(), name + ": a poly with " + poly.size()
                        + " entries - the POC contract is triangles only");
                for (JsonElement entryElement : poly) {
                    JsonArray entry = entryElement.getAsJsonArray();
                    assertEquals(3, entry.size(), name + ": vertex entry must be [position, normal, uv]");
                    for (JsonElement index : entry) {
                        int i = index.getAsInt();
                        assertTrue(i >= 0 && i < verts,
                                name + ": poly index " + i + " outside 0.." + (verts - 1));
                    }
                }
            }
            totalTris += polys.size();
            totalVerts += verts;
        }
        assertEquals(EXPECTED_MESH_BONES, meshBones,
                "the horn assembly weights to exactly the three left horn bones");
        assertEquals(EXPECTED_TOTAL_TRIS, totalTris,
                "the exporter's measured output is 1,743 converted triangles; a different count "
                        + "means the geo was regenerated with different meshes and should be re-reviewed");
        assertEquals(EXPECTED_TOTAL_VERTS, totalVerts,
                "the exporter's measured output is 689 per-bone vertices");
    }

    @Test
    @DisplayName("no cube exists anywhere in the POC geo - a voxelized fallback is not success")
    void geoCarriesNoCubes() throws IOException {
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            assertTrue(!bone.has("cubes") || bone.getAsJsonArray("cubes").isEmpty(),
                    "bone '" + bone.get("name").getAsString() + "' carries Bedrock cubes: the POC "
                            + "renders the real poly_mesh, never a cube approximation");
        }
    }

    @Test
    @DisplayName("every POC bone is a production census bone with the production pivot")
    void boneChainMatchesTheProductionRig() throws IOException {
        assertTrue(Files.isRegularFile(PRODUCTION_GEO),
                "the production geo is missing: " + PRODUCTION_GEO.toAbsolutePath());
        JsonObject production = JsonParser.parseString(
                Files.readString(PRODUCTION_GEO, StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();

        java.util.Map<String, JsonArray> productionPivots = new java.util.HashMap<>();
        for (JsonElement e : production.getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            productionPivots.put(bone.get("name").getAsString(), bone.getAsJsonArray("pivot"));
        }
        assertEquals(111, productionPivots.size(),
                "the production bone census is 111 bones; if this moved, the POC test data is stale");

        Set<String> seen = new TreeSet<>();
        boolean first = true;
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            String name = bone.get("name").getAsString();
            assertTrue(seen.add(name), "the POC geo declares bone '" + name + "' twice");
            if (first) {
                assertEquals("ROOT", name, "the chain is rooted at ROOT");
                first = false;
            }
            JsonArray productionPivot = productionPivots.get(name);
            assertNotNull(productionPivot, "POC bone '" + name
                    + "' is not one of the production rig's 111 bones");
            JsonArray pocPivot = bone.getAsJsonArray("pivot");
            assertEquals(productionPivot.size(), pocPivot.size(),
                    "POC bone '" + name + "' has a malformed pivot");
            for (int i = 0; i < productionPivot.size(); i++) {
                assertEquals(productionPivot.get(i).getAsDouble(), pocPivot.get(i).getAsDouble(), 0.01,
                        "POC bone '" + name + "' pivot component " + i + " differs from the production "
                                + "rig - bone transforms would not match the clips");
            }

            if (bone.has("parent")) {
                String parent = bone.get("parent").getAsString();
                assertTrue(seen.contains(parent), "POC bone '" + name + "' names parent '" + parent
                        + "' that has not been declared yet");
            }
        }
    }

    @Test
    @DisplayName("the looped production clip exists and swings DEF_Head, the horn's parent")
    void theRoarClipDrivesTheHornChain() throws IOException {
        assertTrue(Files.isRegularFile(PRODUCTION_ANIMATIONS));
        JsonObject animations = JsonParser.parseString(
                Files.readString(PRODUCTION_ANIMATIONS, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("animations");
        assertTrue(animations.has("WD_PRIMORDIAL_ROAR"),
                "the POC entity loops WD_PRIMORDIAL_ROAR; the clip is gone from the production file");

        JsonObject head = animations.getAsJsonObject("WD_PRIMORDIAL_ROAR")
                .getAsJsonObject("bones").getAsJsonObject("DEF_Head");
        assertNotNull(head, "the roar clip no longer animates DEF_Head");
        assertTrue(head.has("rotation"),
                "the roar clip no longer rotates DEF_Head, so the horn would not visibly move");

        // And the clip's head channel resolves against the POC geo.
        Set<String> pocBones = new TreeSet<>();
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            pocBones.add(e.getAsJsonObject().get("name").getAsString());
        }
        assertTrue(pocBones.contains("DEF_Head"),
                "the POC chain lost DEF_Head - the clip's head motion would silently no-op");
    }

    @Test
    @DisplayName("the POC texture is a 256x256 fully opaque PNG")
    void textureIsFullyOpaque() throws IOException {
        assertTrue(Files.isRegularFile(POC_TEXTURE));
        var image = ImageIO.read(POC_TEXTURE.toFile());
        assertNotNull(image, POC_TEXTURE + " is not a decodable PNG");
        assertEquals(TEX, image.getWidth());
        assertEquals(TEX, image.getHeight());
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                assertEquals(0xFF, image.getRGB(x, y) >>> 24,
                        "transparent texel at (" + x + "," + y + ") - a face sampling it "
                                + "renders invisible");
            }
        }
    }

    // ======================================================================
    //  The conversion contract: PolyMeshQuads, exercised without Minecraft
    // ======================================================================

    /** A 256x256 property bag, matching the generated geo's declaration. */
    private static ModelProperties properties() {
        return new ModelProperties(null, null, null, null, null, null, null, null, null, null,
                "geometry.horn_poc", null, TEX, TEX, null, null, null);
    }

    /** One right triangle in Bedrock 16ths: (0,0,0), (16,0,0), (0,16,0). */
    private static PolyMesh triangle(double[] positions, double[][][] polys) {
        return new PolyMesh(Boolean.FALSE, new double[] {0, 1, 0, 0, 1, 0, 0, 1, 0},
                new PolysUnion(polys, null), positions,
                new double[] {0, 0, 255, 0, 0, 255});
    }

    @Test
    @DisplayName("one triangle becomes one degenerate quad with the stock baker's x mirror")
    void conversionBuildsTheDegenerateQuad() {
        double[] positions = {0, 0, 0, 16, 0, 0, 0, 16, 0};
        double[][][] polys = {{{0, 0, 0}, {1, 1, 1}, {2, 2, 2}}};
        java.util.List<GeoCube> cubes = PolyMeshQuads.toDegenerateCubes(triangle(positions, polys), properties());

        assertEquals(1, cubes.size(), "one triangle in, one degenerate cube out");
        GeoCube cube = cubes.get(0);
        assertEquals(1, cube.quads().length);
        GeoVertex[] vertices = cube.quads()[0].vertices();
        assertEquals(4, vertices.length, "the stock emitter takes four vertices per quad");

        // Bedrock 16ths -> internal units with the x negation that
        // BakedModelFactory.Builtin.constructCube applies to cube corners.
        assertEquals(0.0f, vertices[0].position().x, 1.0e-5f);
        assertEquals(0.0f, vertices[0].position().y, 1.0e-5f);
        assertEquals(0.0f, vertices[0].position().z, 1.0e-5f);
        assertEquals(-1.0f, vertices[1].position().x, 1.0e-5f);
        assertEquals(0.0f, vertices[1].position().y, 1.0e-5f);
        assertEquals(0.0f, vertices[1].position().z, 1.0e-5f);
        assertEquals(0.0f, vertices[2].position().x, 1.0e-5f);
        assertEquals(1.0f, vertices[2].position().y, 1.0e-5f);
        assertEquals(0.0f, vertices[2].position().z, 1.0e-5f);
        assertEquals(vertices[0], vertices[3], "vertex 4 repeats vertex 1 - the degenerate edge");

        // UVs normalize from texels against the declared texture size.
        assertEquals(0.0f, vertices[0].texU(), 1.0e-5f);
        assertEquals(0.0f, vertices[0].texV(), 1.0e-5f);
        assertEquals(255f / TEX, vertices[1].texU(), 1.0e-5f);
        assertEquals(255f / TEX, vertices[2].texV(), 1.0e-5f);

        // The flat normal points along -z for this winding in the mirrored
        // space (cross((v1-v0),(v2-v0)) with v1 at x=-1).
        Vector3f normal = cube.quads()[0].normal();
        assertEquals(0.0f, normal.x, 1.0e-5f);
        assertEquals(0.0f, normal.y, 1.0e-5f);
        assertEquals(-1.0f, normal.z, 1.0e-5f);

        // size keeps every component non-zero so RenderUtils.fixInvertedFlatCube
        // never flips the normal, and the pivot/rotation are neutral.
        assertEquals(new Vec3(1.0, 1.0, 1.0), cube.size());
        assertEquals(Vec3.ZERO, cube.pivot());
        assertEquals(Vec3.ZERO, cube.rotation());
    }

    @Test
    @DisplayName("the conversion is fail-loud: missing mesh, empty polys, bad entries, bad indices")
    void conversionFailsLoud() {
        assertThrows(IllegalStateException.class,
                () -> PolyMeshQuads.toDegenerateCubes(null, properties()),
                "a missing poly_mesh must throw, not silently render nothing");

        assertThrows(IllegalStateException.class,
                () -> PolyMeshQuads.toDegenerateCubes(
                        triangle(new double[] {0, 0, 0}, new double[0][0][0]), properties()),
                "zero triangles must throw");

        double[] positions = {0, 0, 0, 16, 0, 0, 0, 16, 0};
        assertThrows(IllegalStateException.class,
                () -> PolyMeshQuads.toDegenerateCubes(
                        triangle(positions, new double[][][] {{{0, 0, 0}, {1, 1, 1}}}), properties()),
                "a two-entry poly is not a triangle and must throw");

        assertThrows(IllegalStateException.class,
                () -> PolyMeshQuads.toDegenerateCubes(
                        triangle(positions, new double[][][] {{{0, 0, 0}, {1, 1, 1}, {2, 2}}}), properties()),
                "a malformed vertex entry must throw");

        assertThrows(IllegalStateException.class,
                () -> PolyMeshQuads.toDegenerateCubes(
                        triangle(positions, new double[][][] {{{0, 0, 0}, {1, 1, 1}, {9, 9, 9}}}), properties()),
                "an out-of-range index must throw");
    }

    @Test
    @DisplayName("the model binds the production animation file without a doubled entity/ segment")
    void modelBindsTheProductionAnimationFile() throws IOException {
        // The first live launch crashed on the entity's first rendered frame:
        // withAltAnimations(duality:entity/warden_dragon) formatted to
        // animations/entity/entity/warden_dragon.animation.json - GeckoLib
        // ALWAYS prepends the entity/ subtype, so the alt RL must carry only
        // the file stem. Source-asserted per suite convention; constructing
        // the model would work, but the mistake lives in one literal.
        Path source = Path.of("src", "main", "java", "com", "ember", "duality",
                "wardendragon", "poc", "client", "RealMeshPocModel.java");
        assertTrue(Files.isRegularFile(source), "RealMeshPocModel.java is missing");
        String java = Files.readString(source, StandardCharsets.UTF_8);
        assertTrue(java.contains("withAltAnimations(new ResourceLocation(Duality.MOD_ID, \"warden_dragon\"))"),
                "the alt-animations RL must be the bare stem 'warden_dragon': GeckoLib formats it as "
                        + "animations/ + entity/ + path + .animation.json, so any 'entity/' inside the RL "
                        + "doubles the segment and the animation file is not found at render time");
        assertFalse(java.contains("\"entity/warden_dragon\""),
                "the doubled-path form is back - it crashes the client on the entity's first rendered frame");
    }

    private static double[] flat(JsonElement element) {
        JsonArray array = element.getAsJsonArray();
        double[] out = new double[array.size()];
        for (int i = 0; i < array.size(); i++) {
            out[i] = array.get(i).getAsDouble();
        }
        return out;
    }
}
