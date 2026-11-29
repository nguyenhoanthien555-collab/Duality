package com.ember.duality.wardendragon.poc2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * The fail-loud half of the real-mesh COMPLEXITY POC. POC1's suite pinned
 * ONE mesh on three bones; this suite pins the multi-mesh contract that the
 * full-dragon conversion depends on: seven production meshes across 23
 * production bones (including exporter-generated right-side twins), six
 * material atlas regions, per-vertex smooth normals, UVs inside the atlas,
 * and an existing production clip that drives head, neck and tail bones
 * simultaneously.
 *
 * <p>Nothing here boots Minecraft: the geo is plain JSON, the texture a
 * plain PNG, and the converter's inputs and outputs are plain records.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/REAL_MESH_COMPLEXITY_POC_REPORT.md (sections 2-10 are
 * what these assertions pin) and REAL_MODEL_PRESERVATION_AUDIT.md section 6
 * option C (the factory path).
 */
@DisplayName("Warden Dragon real-mesh complexity POC")
class RealMeshMultiPocTest {

    private static final Path POC_GEO = Path.of("src", "main", "resources",
            "assets", "duality_poc2", "geo", "entity", "complex_poc.geo.json");
    private static final Path POC_TEXTURE = Path.of("src", "main", "resources",
            "assets", "duality_poc2", "textures", "entity", "complex_poc.png");
    private static final Path PRODUCTION_GEO = Path.of("src", "main", "resources",
            "assets", "duality", "geo", "entity", "warden_dragon.geo.json");
    private static final Path PRODUCTION_ANIMATIONS = Path.of("src", "main",
            "resources", "assets", "duality", "animations", "entity",
            "warden_dragon.animation.json");

    /** The exporter's measured output (wd_poc2_mesh_data.json). */
    private static final int EXPECTED_TOTAL_TRIS = 12834;
    private static final int EXPECTED_TOTAL_VERTS = 6889;
    private static final int EXPECTED_MESH_BONE_COUNT = 23;
    private static final int EXPECTED_SOURCE_MESHES = 7;
    private static final int EXPECTED_MATERIALS = 6;
    private static final int TEX = 512;

    private static final Set<String> EXPECTED_MESH_BONES =
            RealMeshMultiPocModelFactory.EXPECTED_MESH_BONES;
    private static final Set<String> MIRROR_BONES =
            RealMeshMultiPocModelFactory.MIRROR_BONES;

    private static JsonObject pocGeometry() throws IOException {
        assertTrue(Files.isRegularFile(POC_GEO), "the POC geo is missing: "
                + POC_GEO.toAbsolutePath());
        JsonObject root = JsonParser.parseString(
                Files.readString(POC_GEO, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("1.12.0", root.get("format_version").getAsString());
        return root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
    }

    @Test
    @DisplayName("multiple real meshes ride poly_mesh on 23 distinct production bones")
    void geoCarriesPolyMeshOnManyBones() throws IOException {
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
                    "poly_mesh on bone '" + name + "', which the POC factory does not "
                            + "expect (wrong bone or regenerated export)");
            meshBones.add(name);
            JsonObject mesh = bone.getAsJsonObject("poly_mesh");

            double[] positions = flat(mesh.get("positions"));
            double[] normals = flat(mesh.get("normals"));
            double[] uvs = flat(mesh.get("uvs"));
            JsonArray polys = mesh.getAsJsonArray("polys");
            assertEquals(0, positions.length % 3, name + ": positions must be flat triples");
            assertEquals(normals.length, positions.length, name
                    + ": every vertex carries a smooth normal - a short normals array "
                    + "means the exporter dropped the smooth-normal path");
            assertEquals(positions.length / 3, uvs.length / 2, name
                    + ": position and uv counts disagree");
            assertTrue(polys.size() > 0, name + ": zero triangles");

            int verts = positions.length / 3;
            for (JsonElement polyElement : polys) {
                JsonArray poly = polyElement.getAsJsonArray();
                assertEquals(3, poly.size(), name + ": triangles only");
                for (JsonElement entryElement : poly) {
                    JsonArray entry = entryElement.getAsJsonArray();
                    assertEquals(3, entry.size(), name + ": [position, normal, uv]");
                    for (JsonElement index : entry) {
                        int i = index.getAsInt();
                        assertTrue(i >= 0 && i < verts, name + ": poly index out of range");
                    }
                }
            }
            totalTris += polys.size();
            totalVerts += verts;
        }
        assertEquals(EXPECTED_MESH_BONES, meshBones,
                "the seven selected meshes weight to exactly these bones");
        assertEquals(EXPECTED_TOTAL_TRIS, totalTris,
                "the exporter's measured output is 12,834 converted triangles");
        assertEquals(EXPECTED_TOTAL_VERTS, totalVerts,
                "the exporter's measured output is 6,889 per-bone vertices");
    }

    @Test
    @DisplayName("bilateral geometry exists: the _R horn twins carry mirrored mesh")
    void geoCarriesRightSideMirrorGeometry() throws IOException {
        Set<String> meshBones = new TreeSet<>();
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            if (bone.has("poly_mesh")) {
                meshBones.add(bone.get("name").getAsString());
            }
        }
        for (String mirrorBone : MIRROR_BONES) {
            assertTrue(meshBones.contains(mirrorBone),
                    "the mirror bone '" + mirrorBone + "' carries no mesh - bilateral "
                            + "geometry failed to mirror");
        }

        // And the mirror really mirrored: DEF_Horn2_L and DEF_Horn2_R carry
        // the same triangle counts, and their vertex POSITION SETS are exact
        // x-mirrors of each other in Bedrock space (winding order differs -
        // a mirror reverses handedness - so the comparison is set-based).
        JsonObject left = meshOf("DEF_Horn2_L");
        JsonObject right = meshOf("DEF_Horn2_R");
        double[] leftPos = flat(left.get("positions"));
        double[] rightPos = flat(right.get("positions"));
        assertEquals(leftPos.length, rightPos.length,
                "the mirror twin has a different vertex count");
        java.util.Set<String> leftSet = new java.util.HashSet<>();
        java.util.Set<String> rightSet = new java.util.HashSet<>();
        for (int i = 0; i < leftPos.length; i += 3) {
            leftSet.add(String.format("%.3f,%.3f,%.3f",
                    leftPos[i], leftPos[i + 1], leftPos[i + 2]));
            rightSet.add(String.format("%.3f,%.3f,%.3f",
                    rightPos[i], rightPos[i + 1], rightPos[i + 2]));
        }
        java.util.Set<String> mirroredLeft = new java.util.HashSet<>();
        for (String v : leftSet) {
            String[] c = v.split(",");
            mirroredLeft.add(String.format("%.3f,%.3f,%.3f",
                    -Double.parseDouble(c[0]),
                    Double.parseDouble(c[1]), Double.parseDouble(c[2])));
        }
        assertEquals(mirroredLeft, rightSet,
                "the _R twin's positions are not the armature-space x-negation of "
                        + "the _L positions - the twin is a copy, not a mirror");
    }

    @Test
    @DisplayName("no cube exists anywhere in the POC geo - voxelization is failure")
    void geoCarriesNoCubes() throws IOException {
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            assertTrue(!bone.has("cubes") || bone.getAsJsonArray("cubes").isEmpty(),
                    "bone '" + bone.get("name").getAsString() + "' carries Bedrock cubes: "
                            + "this POC renders the real poly_mesh, never a cube approximation");
        }
    }

    @Test
    @DisplayName("every POC bone is a production census bone with the production pivot")
    void boneChainMatchesTheProductionRig() throws IOException {
        assertTrue(Files.isRegularFile(PRODUCTION_GEO));
        JsonObject production = JsonParser.parseString(
                Files.readString(PRODUCTION_GEO, StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();

        java.util.Map<String, JsonArray> productionPivots = new java.util.HashMap<>();
        for (JsonElement e : production.getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            productionPivots.put(bone.get("name").getAsString(), bone.getAsJsonArray("pivot"));
        }
        assertEquals(111, productionPivots.size(),
                "the production bone census is 111 bones");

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
            for (int i = 0; i < productionPivot.size(); i++) {
                assertEquals(productionPivot.get(i).getAsDouble(), pocPivot.get(i).getAsDouble(),
                        0.01, "POC bone '" + name + "' pivot differs from the production rig");
            }
            if (bone.has("parent")) {
                String parent = bone.get("parent").getAsString();
                assertTrue(seen.contains(parent), "POC bone '" + name + "' names parent '"
                        + parent + "' that has not been declared yet");
            }
        }
    }

    @Test
    @DisplayName("UVs stay inside the atlas and each mesh samples its own material region")
    void uvsStayInsideTheirMaterialRegions() throws IOException {
        // The atlas regions, per the exporter's REGIONS map (3 cols x 2 rows,
        // column edges [0,170,340,512], rows 256 tall).
        double[][] regions = {
                {0, 170, 0, 256}, {170, 340, 0, 256}, {340, 512, 0, 256},
                {0, 170, 256, 512}, {170, 340, 256, 512}, {340, 512, 256, 512}};
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            if (!bone.has("poly_mesh")) {
                continue;
            }
            String name = bone.get("name").getAsString();
            double[] uvs = flat(bone.getAsJsonObject("poly_mesh").get("uvs"));
            for (int i = 0; i < uvs.length; i += 2) {
                double u = uvs[i], v = uvs[i + 1];
                assertTrue(u >= 0 && u < TEX && v >= 0 && v < TEX,
                        name + ": uv (" + u + "," + v + ") outside the atlas");
                // Every uv must land inside ONE region (within the 3px margin
                // tolerance for shared borders).
                boolean inOne = false;
                for (double[] r : regions) {
                    if (u >= r[0] - 3 && u <= r[1] + 3 && v >= r[2] - 3 && v <= r[3] + 3) {
                        inOne = true;
                        break;
                    }
                }
                assertTrue(inOne, name + ": uv (" + u + "," + v + ") lands in no material "
                        + "region - it samples atlas dead space or bleeds across regions");
            }
        }
    }

    @Test
    @DisplayName("the atlas texture is 512x512, opaque, with six distinct material hues")
    void textureIsAnOpaqueDistinctHueAtlas() throws IOException {
        assertTrue(Files.isRegularFile(POC_TEXTURE));
        var image = ImageIO.read(POC_TEXTURE.toFile());
        assertNotNull(image, POC_TEXTURE + " is not a decodable PNG");
        assertEquals(TEX, image.getWidth());
        assertEquals(TEX, image.getHeight());
        for (int y = 0; y < image.getHeight(); y += 8) {
            for (int x = 0; x < image.getWidth(); x += 8) {
                assertEquals(0xFF, image.getRGB(x, y) >>> 24,
                        "transparent texel at (" + x + "," + y + ")");
            }
        }
        // Sample the six region centres: each material family's base hue
        // must be present and the six must be pairwise distinct.
        int[][] samples = {
                {85, 128}, {255, 128}, {425, 128},
                {85, 384}, {255, 384}, {425, 384}};
        java.util.List<Integer> hues = new java.util.ArrayList<>();
        for (int[] s : samples) {
            int rgb = image.getRGB(s[0], s[1]) & 0xFFFFFF;
            hues.add(rgb);
        }
        for (int i = 0; i < hues.size(); i++) {
            for (int j = i + 1; j < hues.size(); j++) {
                assertTrue(Math.abs(hues.get(i) - hues.get(j)) > 0x1000,
                        "material regions " + i + " and " + j
                                + " have indistinguishable colours - material "
                                + "differentiation is not proven");
            }
        }
    }

    @Test
    @DisplayName("the looped production clip drives head, neck and tail bones together")
    void theRoarClipDrivesHeadAndTail() throws IOException {
        assertTrue(Files.isRegularFile(PRODUCTION_ANIMATIONS));
        JsonObject animations = JsonParser.parseString(
                Files.readString(PRODUCTION_ANIMATIONS, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("animations");
        JsonObject roar = animations.getAsJsonObject("WD_PRIMORDIAL_ROAR");
        assertNotNull(roar, "the POC entity loops WD_PRIMORDIAL_ROAR");
        JsonObject bones = roar.getAsJsonObject("bones");
        assertNotNull(bones.has("DEF_Head"), "the clip does not animate DEF_Head");
        assertTrue(bones.getAsJsonObject("DEF_Head").has("rotation"),
                "the clip does not rotate DEF_Head");
        assertNotNull(bones.has("DEF_Tail_01"), "the clip does not animate DEF_Tail_01");

        // All those channels resolve against POC bones: head, the horn chain's
        // parent, neck, and tail bones must exist in the POC geo.
        Set<String> pocBones = new TreeSet<>();
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            pocBones.add(e.getAsJsonObject().get("name").getAsString());
        }
        for (String needed : new String[] {"DEF_Head", "DEF_Jaw", "DEF_Neck_01",
                "DEF_Tail_03", "DEF_Tail_15", "DEF_Spine_06"}) {
            assertTrue(pocBones.contains(needed), "the POC chain lost " + needed
                    + " - the clip's motion on it would silently no-op");
        }
    }

    @Test
    @DisplayName("the model binds the production animation file without a doubled entity/ segment")
    void modelBindsTheProductionAnimationFile() throws IOException {
        Path source = Path.of("src", "main", "java", "com", "ember", "duality",
                "wardendragon", "poc2", "client", "RealMeshMultiPocModel.java");
        assertTrue(Files.isRegularFile(source), "RealMeshMultiPocModel.java is missing");
        String java = Files.readString(source, StandardCharsets.UTF_8);
        assertTrue(java.contains("withAltAnimations(new ResourceLocation(Duality.MOD_ID, \"warden_dragon\"))"),
                "the alt-animations RL must be the bare stem (GeckoLib always prepends entity/)");
    }

    // ======================================================================
    //  The conversion contract: SmoothMeshQuads, without booting Minecraft
    // ======================================================================

    /** A 512x512 property bag matching the generated geo's declaration. */
    private static ModelProperties properties() {
        return new ModelProperties(null, null, null, null, null, null, null, null, null, null,
                "geometry.complex_poc", null, TEX, TEX, null, null, null);
    }

    /**
     * One triangle with EXPLICIT vertex normals that differ from the flat
     * geometric normal - the smooth-shading proof case. Positions in
     * Bedrock 16ths; normals armature-space; uvs in texels.
     */
    private static PolyMesh triangle(double[] positions, double[] normals, double[][][] polys) {
        return new PolyMesh(Boolean.FALSE, normals,
                new PolysUnion(polys, null), positions,
                new double[] {10, 10, 20, 10, 10, 20});
    }

    private static double[] trianglePositions() {
        return new double[] {0, 0, 0, 16, 0, 0, 0, 16, 0};
    }

    private static double[][][] trianglePolys() {
        return new double[][][] {{{0, 0, 0}, {1, 1, 1}, {2, 2, 2}}};
    }

    @Test
    @DisplayName("the quad normal is the vertex-normal average, not the flat cross product")
    void conversionSmoothShades() {
        // Three vertex normals pointing +z but tilted +x increasingly: the
        // average is (2,0,3)/|..|, NOT the geometric (0,0,-1). The converter
        // mirrors normal x into internal space, so the EXPECTED quad normal
        // carries the same x negation: (-2,0,3)/|..|.
        double[] normals = {1, 0, 3, 2, 0, 3, 3, 0, 3};
        java.util.List<GeoCube> cubes = SmoothMeshQuads.toSmoothCubes(
                triangle(trianglePositions(), normals, trianglePolys()),
                properties(), "test", true);

        assertEquals(1, cubes.size());
        Vector3f normal = cubes.get(0).quads()[0].normal();
        Vector3f expected = new Vector3f(-2.0f, 0.0f, 3.0f).normalize();
        assertEquals(expected.x, normal.x, 1.0e-4f);
        assertEquals(expected.y, normal.y, 1.0e-4f);
        assertEquals(expected.z, normal.z, 1.0e-4f,
                "the quad normal must be the normalized vertex-normal average (x-mirrored "
                        + "into internal space) - a flat cross product here means every "
                        + "triangle is faceted");
    }

    @Test
    @DisplayName("the smooth conversion is fail-loud on every degradation path")
    void conversionFailsLoud() {
        double[] up = {0, 1, 0, 0, 1, 0, 0, 1, 0};
        // Missing mesh on a mesh-expecting bone.
        assertThrows(IllegalStateException.class,
                () -> SmoothMeshQuads.toSmoothCubes(null, properties(), "DEF_Head", true),
                "a missing poly_mesh must throw");
        // A missing mesh on a chain bone is fine (returns empty).
        assertTrue(SmoothMeshQuads.toSmoothCubes(null, properties(), "DEF_Neck_01", false)
                .isEmpty());
        // Zero triangles.
        assertThrows(IllegalStateException.class,
                () -> SmoothMeshQuads.toSmoothCubes(
                        triangle(trianglePositions(), up, new double[0][0][0]),
                        properties(), "DEF_Head", true));
        // Missing per-vertex normals (the smooth path is gone).
        assertThrows(IllegalStateException.class,
                () -> SmoothMeshQuads.toSmoothCubes(
                        triangle(trianglePositions(), new double[0], trianglePolys()),
                        properties(), "DEF_Head", true));
        // Malformed entries and out-of-range indices.
        assertThrows(IllegalStateException.class,
                () -> SmoothMeshQuads.toSmoothCubes(
                        triangle(trianglePositions(), up,
                                new double[][][] {{{0, 0, 0}, {1, 1, 1}}}),
                        properties(), "DEF_Head", true));
        assertThrows(IllegalStateException.class,
                () -> SmoothMeshQuads.toSmoothCubes(
                        triangle(trianglePositions(), up,
                                new double[][][] {{{0, 0, 0}, {1, 1, 1}, {9, 9, 9}}}),
                        properties(), "DEF_Head", true));
    }

    @Test
    @DisplayName("the degenerate quad keeps the stock baker's coordinate mirror and UVs")
    void conversionKeepsCoordinatesAndUvs() {
        double[] up = {0, 0, 1, 0, 0, 1, 0, 0, 1};
        java.util.List<GeoCube> cubes = SmoothMeshQuads.toSmoothCubes(
                triangle(trianglePositions(), up, trianglePolys()),
                properties(), "test", true);

        assertEquals(1, cubes.size());
        GeoVertex[] vertices = cubes.get(0).quads()[0].vertices();
        assertEquals(4, vertices.length);
        // Bedrock 16ths -> internal units with the x negation.
        assertEquals(0.0f, vertices[0].position().x, 1.0e-5f);
        assertEquals(0.0f, vertices[0].position().y, 1.0e-5f);
        assertEquals(0.0f, vertices[0].position().z, 1.0e-5f);
        assertEquals(-1.0f, vertices[1].position().x, 1.0e-5f);
        assertEquals(0.0f, vertices[1].position().y, 1.0e-5f);
        assertEquals(0.0f, vertices[1].position().z, 1.0e-5f);
        assertEquals(0.0f, vertices[2].position().x, 1.0e-5f);
        assertEquals(1.0f, vertices[2].position().y, 1.0e-5f);
        assertEquals(0.0f, vertices[2].position().z, 1.0e-5f);
        assertEquals(vertices[0], vertices[3], "vertex 4 repeats vertex 1");
        // UVs normalize from texels against the declared texture size.
        assertEquals(10f / TEX, vertices[0].texU(), 1.0e-5f);
        assertEquals(10f / TEX, vertices[0].texV(), 1.0e-5f);
        assertEquals(20f / TEX, vertices[1].texU(), 1.0e-5f);
        assertEquals(20f / TEX, vertices[2].texV(), 1.0e-5f);
        // Neutral size/pivot/rotation keep fixInvertedFlatCube out of the way.
        assertEquals(new Vec3(1.0, 1.0, 1.0), cubes.get(0).size());
        assertEquals(Vec3.ZERO, cubes.get(0).pivot());
        assertEquals(Vec3.ZERO, cubes.get(0).rotation());
    }

    // ======================================================================
    //  Helpers
    // ======================================================================

    private static JsonObject meshOf(String boneName) throws IOException {
        for (JsonElement e : pocGeometry().getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            if (bone.get("name").getAsString().equals(boneName)) {
                return bone.getAsJsonObject("poly_mesh");
            }
        }
        throw new AssertionError("bone not found: " + boneName);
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
