package com.ember.duality.trident;

import com.ember.duality.trident.client.TridentGeoModelFactory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The exported Primordial Trident assets, validated against every contract the exporter wrote and
 * the game consumes. The heavy geometry math is already proven by the exporter's own verification
 * pass (a full simulated GeckoLib render of all 245 animation frames against Blender's posed
 * vertices, worst drift 8.7e-06 blocks); what this suite pins is the DELIVERY: the files exist at
 * the exact paths the model/renderer resolve, the JSON satisfies the invariants the bake depends
 * on, the animation names are the ones the entity plays, and the keyframes carry no euler branch
 * flip.
 */
@DisplayName("Primordial Trident exported assets")
class TridentAssetIntegrityTest {

    private static final Path ASSETS = Path.of("src", "main", "resources", "assets");

    private static final Path GEO =
            ASSETS.resolve(TridentGeoModelFactory.NAMESPACE).resolve("geo/entity/primordial_trident.geo.json");
    private static final Path ANIM =
            ASSETS.resolve("duality").resolve("animations/entity/primordial_trident.animation.json");

    /** The 11-bone rig, parent after child. Mirrors pt_base_build.py's armature. */
    private static final Map<String, String> RIG = rig();

    private static Map<String, String> rig() {
        // Map.entry rejects null values, and ROOT's parent is null by definition.
        Map<String, String> rig = new LinkedHashMap<>();
        rig.put("ROOT", null);
        rig.put("SHAFT", "ROOT");
        rig.put("POMMEL", "SHAFT");
        rig.put("CORE", "ROOT");
        rig.put("HEAD", "CORE");
        rig.put("PRONG_L", "CORE");
        rig.put("PRONG_C", "CORE");
        rig.put("PRONG_R", "CORE");
        rig.put("PRONG_L_TIP", "PRONG_L");
        rig.put("PRONG_C_TIP", "PRONG_C");
        rig.put("PRONG_R_TIP", "PRONG_R");
        return rig;
    }

    /** The 11 locked Phase 2 actions, frame counts from the animation report. */
    private static final Map<String, Integer> ACTIONS = new LinkedHashMap<>(Map.ofEntries(
            Map.entry("IDLE", 60), Map.entry("COMMAND", 14), Map.entry("DETACH", 12),
            Map.entry("SPIN", 30), Map.entry("ATTACK_PIERCE", 22), Map.entry("ATTACK_SLASH", 20),
            Map.entry("ATTACK_DIVE", 25), Map.entry("ATTACK_MULTI", 24), Map.entry("IMPACT", 6),
            Map.entry("RETURN", 18), Map.entry("REASSEMBLE", 14)));

    /**
     * The actions the entity/item actually drive; every one must exist in the shipped file. REASSEMBLE
     * and SPIN are deliberately absent — Phase 2.9 dropped REASSEMBLE with the head-only model, and the
     * flight was later made rigid, tip-forward like a vanilla trident (no end-over-end tumble), so SPIN
     * is retained in the file (see {@link #ACTIONS}, {@link #LOOPING}) but is no longer played.
     */
    private static final Set<String> PLAYED_BY_ENTITY = Set.of(
            "COMMAND", "DETACH", "ATTACK_PIERCE", "ATTACK_SLASH", "ATTACK_DIVE",
            "IMPACT", "RETURN");

    private static final Set<String> LOOPING = Set.of("IDLE", "SPIN");

    private static final List<String> ASPECTS = List.of(
            "water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind");

    private static JsonObject parse(Path path) throws IOException {
        try (var reader = Files.newBufferedReader(path, java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // geo
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(geo) the file sits at the namespace the factory is registered for")
    void geoLivesInTheTridentNamespace() {
        assertTrue(Files.isRegularFile(GEO),
                "missing " + GEO.toAbsolutePath() + " - DefaultedEntityGeoModel resolves "
                        + TridentGeoModelFactory.NAMESPACE + ":geo/entity/primordial_trident.geo.json");
        assertEquals("duality_trident", TridentGeoModelFactory.NAMESPACE,
                "the factory namespace must match the geo file's folder or the default cube "
                        + "factory bakes it instead");
    }

    @Test
    @DisplayName("(geo) every geo samples painted atlas texels, never the void")
    void everyGeoSamplesPaintedAtlasTexels() throws IOException {
        // The atlas-void defect (Phase 3.2): the shipped master atlas is painted only in
        // v 0..191 plus the u 0..128 column down to v 255; the v1 mesh UVs sampled v
        // 280..480, so the central blade, all three tips and half the core rendered as
        // pure black on EVERY Aspect (the nine textures are pixel recolours of the same
        // atlas). This pins the fix: every texel any geo's UVs touch is painted on the
        // master, so the weapon reads its real colours in every display context.
        BufferedImage master = readPng(ASSETS.resolve("duality")
                .resolve("textures/entity/primordial_trident.png"));
        List<Path> geos = new ArrayList<>();
        geos.add(GEO);
        for (String aspect : ASPECTS) {
            geos.add(aspectGeo(aspect));
        }
        for (Path geoPath : geos) {
            JsonArray bones = parse(geoPath).getAsJsonArray("minecraft:geometry").get(0)
                    .getAsJsonObject().getAsJsonArray("bones");
            for (JsonElement element : bones) {
                JsonObject mesh = element.getAsJsonObject().getAsJsonObject("poly_mesh");
                if (mesh == null) {
                    continue;
                }
                JsonArray uvs = mesh.getAsJsonArray("uvs");
                for (int i = 0; i < uvs.size(); i += 2) {
                    int u = Math.min(511, Math.max(0, (int) Math.round(uvs.get(i).getAsDouble())));
                    int v = Math.min(511, Math.max(0, (int) Math.round(uvs.get(i + 1).getAsDouble())));
                    int rgb = master.getRGB(u, v) & 0xFFFFFF;
                    assertNotEquals(0, rgb, geoPath.getFileName() + "/" + element
                            .getAsJsonObject().get("name").getAsString()
                            + " samples the unpainted atlas void at (" + u + "," + v + ")");
                }
            }
        }
    }

    private static Path aspectGeo(String aspect) {
        return ASSETS.resolve(TridentGeoModelFactory.NAMESPACE)
                .resolve("geo/entity/primordial_trident_" + aspect + ".geo.json");
    }

    @Test
    @DisplayName("(geo) the nine Aspect silhouette geos ship beside the master, same rig, pairwise distinct")
    void aspectGeosShipBesideTheMasterOnTheSameRig() throws IOException {
        List<String> identifiers = new ArrayList<>();
        for (String aspect : ASPECTS) {
            Path path = aspectGeo(aspect);
            assertTrue(Files.isRegularFile(path), "missing per-Aspect geo " + path.toAbsolutePath()
                    + " - both model classes resolve primordial_trident_" + aspect
                    + " for that Aspect, so a missing file is a missing silhouette");
            JsonObject geo = parse(path);
            assertEquals("1.12.0", geo.get("format_version").getAsString());

            JsonArray geometries = geo.getAsJsonArray("minecraft:geometry");
            assertEquals(1, geometries.size());
            JsonObject description = geometries.get(0).getAsJsonObject().getAsJsonObject("description");
            assertEquals(512, description.get("texture_width").getAsInt());
            assertEquals(512, description.get("texture_height").getAsInt());
            identifiers.add(description.get("identifier").getAsString());

            // Same 11-bone rig and parent chain as the locked Phase 1 armature, no rest rotations.
            JsonArray bones = geometries.get(0).getAsJsonObject().getAsJsonArray("bones");
            assertEquals(11, bones.size());
            Map<String, String> shipped = new LinkedHashMap<>();
            int meshBones = 0;
            int totalTriangles = 0;
            for (JsonElement element : bones) {
                JsonObject bone = element.getAsJsonObject();
                String name = bone.get("name").getAsString();
                assertFalse(bone.has("rotation"), name + " declares a rest rotation");
                assertTrue(bone.has("pivot"), name + " has no pivot");
                assertEquals(3, bone.getAsJsonArray("pivot").size());
                shipped.put(name, bone.has("parent")
                        ? bone.get("parent").getAsString() : null);
                if (bone.has("poly_mesh")) {
                    meshBones++;
                    totalTriangles += bone.getAsJsonObject("poly_mesh").getAsJsonArray("polys").size();
                }
            }
            assertEquals(RIG, shipped, aspect + " must carry the locked Phase 1 rig");
            assertEquals(9, meshBones, aspect + " must mesh the same nine render bones");
            assertTrue(totalTriangles >= 100 && totalTriangles <= 1200,
                    aspect + " is " + totalTriangles + " triangles - outside the weapon budget");
        }
        // Pairwise-distinct identifiers: nine silhouettes, not one file copied nine times.
        assertEquals(ASPECTS.size(), new java.util.HashSet<>(identifiers).size(),
                "per-Aspect geos must carry distinct identifiers");
        for (String id : identifiers) {
            assertTrue(id.startsWith("geometry.primordial_trident_"),
                    "identifier " + id + " does not name its aspect");
        }
    }

    @Test
    @DisplayName("(geo) 11 bones, the locked rig's exact parent chain, no rest rotations")
    void geoRigMatchesTheLockedPhaseOneArmature() throws IOException {
        JsonObject geo = parse(GEO);
        assertEquals("1.12.0", geo.get("format_version").getAsString());

        JsonArray geometries = geo.getAsJsonArray("minecraft:geometry");
        assertEquals(1, geometries.size());
        JsonObject description = geometries.get(0).getAsJsonObject().getAsJsonObject("description");
        assertEquals(512, description.get("texture_width").getAsInt());
        assertEquals(512, description.get("texture_height").getAsInt());

        JsonArray bones = geometries.get(0).getAsJsonObject().getAsJsonArray("bones");
        assertEquals(11, bones.size());
        Map<String, String> shipped = new LinkedHashMap<>();
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            String name = bone.get("name").getAsString();
            assertFalse(bone.has("rotation"),
                    name + " declares a rest rotation - the world-emitted geo carries pivots only, "
                            + "and TridentGeoModelFactory fails the bake on one");
            assertTrue(bone.has("pivot"), name + " has no pivot");
            assertEquals(3, bone.getAsJsonArray("pivot").size());
            shipped.put(name, bone.has("parent")
                    ? bone.get("parent").getAsString() : null);
        }
        assertEquals(RIG, shipped, "the shipped bone chain must be the locked Phase 1 rig");
    }

    @Test
    @DisplayName("(geo) every render bone carries a well-formed poly_mesh; ROOT and PRONG_C are control bones")
    void geoPolyMeshesAreWellFormed() throws IOException {
        // Phase 2.16 swapped the production geo to the verified Phase 2.13 candidate rig (212
        // triangles, a Minecraft-weapon budget). That rig's PRONG_C is a control bone like ROOT — the
        // center spike geometry lives on HEAD/PRONG_C_TIP — so nine of the eleven bones carry mesh
        // and the mesh-budget range is the designer suite's weapon budget, not the retired Phase 1
        // mesh's ~2k triangles.
        JsonObject geo = parse(GEO);
        JsonArray bones = geo.getAsJsonArray("minecraft:geometry").get(0)
                .getAsJsonObject().getAsJsonArray("bones");
        int meshBones = 0;
        int totalTriangles = 0;
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            String name = bone.get("name").getAsString();
            if (!bone.has("poly_mesh")) {
                assertTrue(name.equals("ROOT") || name.equals("PRONG_C"),
                        "only the ROOT and PRONG_C control bones may carry no geometry - " + name
                                + " lost its mesh");
                continue;
            }
            meshBones++;
            JsonObject mesh = bone.getAsJsonObject("poly_mesh");
            assertTrue(mesh.has("normalized_uvs") && !mesh.get("normalized_uvs").getAsBoolean(),
                    name + ": normalized_uvs must be false (UVs are texel coordinates)");

            JsonArray positions = mesh.getAsJsonArray("positions");
            JsonArray normals = mesh.getAsJsonArray("normals");
            JsonArray uvs = mesh.getAsJsonArray("uvs");
            assertEquals(0, positions.size() % 3, name + ": positions must be a FLAT array");
            assertEquals(0, normals.size() % 3, name + ": normals must be a FLAT array");
            assertEquals(0, uvs.size() % 2, name + ": uvs must be a FLAT array");
            int vertexCount = positions.size() / 3;
            int uvCount = uvs.size() / 2;
            int normalCount = normals.size() / 3;
            assertTrue(vertexCount >= 3 && uvCount >= 3 && normalCount >= 3,
                    name + " carries fewer than three vertices");

            JsonArray polys = mesh.getAsJsonArray("polys");
            assertTrue(polys.size() > 0, name + " has zero triangles");
            totalTriangles += polys.size();
            for (JsonElement poly : polys) {
                JsonArray triangle = poly.getAsJsonArray();
                assertEquals(3, triangle.size(), name + ": every poly must be a triangle");
                for (JsonElement entryElement : triangle) {
                    JsonArray entry = entryElement.getAsJsonArray();
                    assertEquals(3, entry.size(), name + ": entries are [position, normal, uv]");
                    int positionIndex = entry.get(0).getAsInt();
                    int normalIndex = entry.get(1).getAsInt();
                    int uvIndex = entry.get(2).getAsInt();
                    assertTrue(positionIndex >= 0 && positionIndex < vertexCount,
                            name + ": position index out of range");
                    assertTrue(normalIndex >= 0 && normalIndex < normalCount,
                            name + ": normal index out of range");
                    assertTrue(uvIndex >= 0 && uvIndex < uvCount,
                            name + ": uv index out of range");
                }
            }
        }
        assertEquals(9, meshBones, "exactly the nine render bones carry geometry");
        assertTrue(totalTriangles >= 100 && totalTriangles <= 1200,
                "the Phase 2.16 production mesh is a 212-triangle weapon-budget rig (the designer "
                        + "suite's budget is < 1200); " + totalTriangles
                        + " means the wrong mesh was exported");
    }

    // ----------------------------------------------------------------------------------------------------
    // animation
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(anim) the file sits where withAltAnimations resolves, with all 11 actions")
    void animHasTheElevenLockedActions() throws IOException {
        JsonObject anim = parse(ANIM);
        assertEquals("1.8.0", anim.get("format_version").getAsString());
        JsonObject animations = anim.getAsJsonObject("animations");
        assertEquals(ACTIONS.keySet(), animations.keySet(),
                "the shipped animation set must be exactly the locked Phase 2 set");
        for (String played : PLAYED_BY_ENTITY) {
            assertTrue(animations.has(played),
                    played + " is played by TridentStrikeEntity but is missing from the file");
        }
    }

    @Test
    @DisplayName("(anim) lengths match the locked frame counts; only IDLE and SPIN loop")
    void animLengthsAndLoopPolicy() throws IOException {
        JsonObject animations = parse(ANIM).getAsJsonObject("animations");
        for (Map.Entry<String, Integer> action : ACTIONS.entrySet()) {
            JsonObject clip = animations.getAsJsonObject(action.getKey());
            assertEquals(LOOPING.contains(action.getKey()), clip.get("loop").getAsBoolean(),
                    action.getKey() + " has the wrong loop flag");
            double expected = (action.getValue() - 1) / 30.0;
            assertEquals(expected, clip.get("animation_length").getAsDouble(), 1.0e-4,
                    action.getKey() + ": animation_length must cover the last keyframe");
        }
    }

    @Test
    @DisplayName("(anim) every action keys all 11 bones, with 3-component channels in range")
    void animChannelsAreWellFormed() throws IOException {
        JsonObject animations = parse(ANIM).getAsJsonObject("animations");
        for (Map.Entry<String, Integer> action : ACTIONS.entrySet()) {
            JsonObject clip = animations.getAsJsonObject(action.getKey());
            JsonObject bones = clip.getAsJsonObject("bones");
            assertEquals(RIG.keySet(), bones.keySet(),
                    action.getKey() + " must key all 11 bones - the Phase 2 contract that makes "
                            + "action swaps unable to inherit a stale channel");
            double length = clip.get("animation_length").getAsDouble();
            for (Map.Entry<String, JsonElement> boneEntry : bones.entrySet()) {
                String bone = boneEntry.getKey();
                JsonObject channels = boneEntry.getValue().getAsJsonObject();
                assertTrue(channels.has("rotation") && channels.has("position"),
                        action.getKey() + "/" + bone + " must declare both channels");
                for (String channel : List.of("rotation", "position")) {
                    JsonObject keyframes = channels.getAsJsonObject(channel);
                    assertFalse(keyframes.size() == 0,
                            action.getKey() + "/" + bone + "/" + channel + " has no keyframes");
                    for (Map.Entry<String, JsonElement> key : keyframes.entrySet()) {
                        double time = Double.parseDouble(key.getKey());
                        assertTrue(time >= 0.0 && time <= length + 1.0e-4,
                                action.getKey() + "/" + bone + "/" + channel
                                        + " keyframe at " + time + " is outside the clip");
                        assertEquals(3, key.getValue().getAsJsonArray().size(),
                                action.getKey() + "/" + bone + "/" + channel + " value is not a "
                                        + "triple");
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("(anim) no bone's rotation jumps more than 90 degrees between adjacent keyframes")
    void animHasNoEulerBranchFlips() throws IOException {
        // The exporter unwraps its euler sequences precisely so GeckoLib's linear between-keyframe
        // interpolation never swings through a wrong arc; this guard keeps a future re-export from
        // regressing it silently.
        JsonObject animations = parse(ANIM).getAsJsonObject("animations");
        List<String> offenders = new ArrayList<>();
        for (Map.Entry<String, JsonElement> action : animations.entrySet()) {
            for (Map.Entry<String, JsonElement> boneEntry :
                    action.getValue().getAsJsonObject().getAsJsonObject("bones").entrySet()) {
                JsonObject rotation =
                        boneEntry.getValue().getAsJsonObject().getAsJsonObject("rotation");
                List<Double> times = new ArrayList<>();
                for (String key : rotation.keySet()) {
                    times.add(Double.parseDouble(key));
                }
                times.sort(Double::compare);
                for (int i = 1; i < times.size(); i++) {
                    JsonArray a = rotation.getAsJsonArray(String.format(java.util.Locale.ROOT,
                            "%.5f", times.get(i - 1)));
                    JsonArray b = rotation.getAsJsonArray(String.format(java.util.Locale.ROOT,
                            "%.5f", times.get(i)));
                    for (int c = 0; c < 3; c++) {
                        if (Math.abs(b.get(c).getAsDouble() - a.get(c).getAsDouble()) > 90.0) {
                            offenders.add(action.getKey() + "/" + boneEntry.getKey()
                                    + " component " + c + " jumps "
                                    + (b.get(c).getAsDouble() - a.get(c).getAsDouble())
                                    + " degrees");
                        }
                    }
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "euler branch flips (adjacent rotation keyframes more than 90 degrees apart): "
                        + offenders);
    }

    @Test
    @DisplayName("(anim) SPIN tumbles ROOT end-over-end about the transverse axis, never a long-axis drill-spin")
    void spinRootTumblesTransverseNotAboutTheShaft() throws IOException {
        // Bug 2: the thrown weapon read as a thin staff. Root cause — SPIN rotated ROOT about Y, the
        // weapon's own long (shaft) axis, so the planar ±X prong fan swept through edge-on twice per
        // revolution and the head kept collapsing to a line. The fix tumbles the weapon end-over-end
        // about the transverse X axis instead: the ±X prong spread is invariant under an X rotation, so
        // the three-prong silhouette stays readable through the whole turn. This pins that intent so a
        // re-export cannot silently regress to a long-axis drill-spin.
        JsonObject rotation = parse(ANIM).getAsJsonObject("animations")
                .getAsJsonObject("SPIN").getAsJsonObject("bones")
                .getAsJsonObject("ROOT").getAsJsonObject("rotation");

        double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (String key : rotation.keySet()) {
            JsonArray v = rotation.getAsJsonArray(key);
            for (int c = 0; c < 3; c++) {
                double value = v.get(c).getAsDouble();
                min[c] = Math.min(min[c], value);
                max[c] = Math.max(max[c], value);
            }
        }

        assertEquals(360.0, max[0] - min[0], 1.0e-3,
                "SPIN/ROOT must sweep a full turn about the transverse X axis (an end-over-end tumble)");
        assertTrue(max[1] - min[1] < 1.0e-3,
                "SPIN/ROOT Y must stay flat — a Y sweep is a drill-spin about the long shaft axis, which "
                        + "turns the prong fan edge-on and makes the throw read as a staff");
        assertTrue(max[2] - min[2] < 1.0e-3, "SPIN/ROOT Z must stay flat");

        // And it still closes the loop: first key ≡ last key on every component, mod 360.
        JsonArray first = rotation.getAsJsonArray(String.format(java.util.Locale.ROOT, "%.5f", 0.0));
        JsonArray last = rotation.getAsJsonArray(
                String.format(java.util.Locale.ROOT, "%.5f", 29.0 / 30.0));
        for (int c = 0; c < 3; c++) {
            assertTrue(Math.abs(first.get(c).getAsDouble() - last.get(c).getAsDouble()) % 360.0 < 1.0e-3,
                    "SPIN/ROOT must loop: component " + c + " starts " + first.get(c).getAsDouble()
                            + " and ends " + last.get(c).getAsDouble());
        }
    }

    // ----------------------------------------------------------------------------------------------------
    // textures, icons, item models
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(tex) the neutral master and all nine Aspect entity textures are 512x512 opaque PNGs")
    void entityTexturesAreValidPngs() throws IOException {
        // Both renderers derive an implemented Aspect's identity texture as
        // textures/entity/primordial_trident_<aspect>.png — "an Aspect's visual identity is its
        // texture" (TridentStrikeModel). The delivery contract is therefore ten files: the neutral
        // master every recolour starts from, plus one per Aspect, all sharing the production geo's
        // 512x512 atlas (pinned above by texture_width/height), all fully opaque — the weapon mesh
        // has no transparency, so a stray alpha channel would punch holes in the weapon itself.
        List<String> names = new ArrayList<>();
        names.add("primordial_trident.png");
        for (String aspect : ASPECTS) {
            names.add("primordial_trident_" + aspect + ".png");
        }
        for (String name : names) {
            Path path = ASSETS.resolve("duality").resolve("textures/entity").resolve(name);
            assertTrue(Files.isRegularFile(path), "missing entity texture " + path.toAbsolutePath());
            BufferedImage image = readPng(path);
            assertEquals(512, image.getWidth(), name);
            assertEquals(512, image.getHeight(), name);
            int notOpaque = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    if ((image.getRGB(x, y) >>> 24) != 0xFF) {
                        notOpaque++;
                    }
                }
            }
            assertEquals(0, notOpaque, name + " must be fully opaque");
        }
    }

    @Test
    @DisplayName("(tex) nine 32x192 animated 6-frame item icons + .mcmeta exist and match the Aspect ids")
    void itemIconsExist() throws IOException {
        for (String aspect : ASPECTS) {
            Path path = ASSETS.resolve("duality").resolve("textures/item")
                    .resolve(aspect + "_trident.png");
            assertTrue(Files.isRegularFile(path), "missing item icon " + path.toAbsolutePath());
            BufferedImage image = readPng(path);
            assertEquals(32, image.getWidth(), path.getFileName().toString());
            assertEquals(192, image.getHeight(), path.getFileName().toString());
            Path mcmeta = ASSETS.resolve("duality").resolve("textures/item")
                    .resolve(aspect + "_trident.png.mcmeta");
            assertTrue(Files.isRegularFile(mcmeta), "missing animation mcmeta " + mcmeta.toAbsolutePath());
        }
    }

    @Test
    @DisplayName("(models) nine item models inherit the shared presentation base, which renders the mesh")
    void itemModelsReferenceTheirTextures() throws IOException {
        // Phase 2.9 introduced a single presentation authority: ONE shared base model owns the display
        // transforms for all nine Aspects (fixing the first-person pose and the GUI slot fit in one
        // place, not nine). Each Aspect model is a one-line child of that base; the base is rooted at
        // builtin/entity, so the GeoItemRenderer the item registers client-side still renders the real
        // weapon mesh — the held weapon, the ground item and the GUI slot all show the 3D weapon, not
        // a flat 16x16 sprite.
        Path base = ASSETS.resolve("duality").resolve("models/item").resolve("primordial_trident.json");
        assertTrue(Files.isRegularFile(base),
                "missing the shared presentation base " + base.toAbsolutePath());
        JsonObject baseJson = parse(base);
        assertEquals("builtin/entity", baseJson.get("parent").getAsString(),
                "the shared base must resolve through builtin/entity so the mesh renderer fires");
        assertTrue(baseJson.has("display"),
                "the shared base must own the display transforms — it is the single presentation authority");
        assertFalse(baseJson.has("textures"),
                "a builtin/entity model with a layer0 is a flat sprite model again");

        for (String aspect : ASPECTS) {
            Path model = ASSETS.resolve("duality").resolve("models/item")
                    .resolve(aspect + "_trident.json");
            assertTrue(Files.isRegularFile(model), "missing item model " + model.toAbsolutePath());
            JsonObject json = parse(model);
            assertEquals("duality:item/primordial_trident", json.get("parent").getAsString(),
                    aspect + "_trident.json must inherit the shared presentation base, not re-author "
                            + "its own transforms");
            assertFalse(json.has("display"),
                    aspect + "_trident.json must not carry its own display block — the transforms are "
                            + "authored exactly once, in the shared base");
            assertFalse(json.has("textures"),
                    aspect + "_trident.json must not be a flat sprite model");
        }
    }

    @Test
    @DisplayName("(models) the first-person pose is a straight forward pitch — no lateral lean, no roll")
    void firstPersonPoseIsAStraightForwardPitch() throws IOException {
        // The reported Bug 1 was a first-person right-hand weapon that leaned toward screen-left. A
        // sideways lean is a roll (display Z) or a yaw (display Y); the intended pose is a PURE forward
        // pitch — display X only, so the shaft reads straight and tips ~45° forward. This pins that both
        // hands carry a forward X pitch with a zero Y and Z, so a later transform edit cannot silently
        // reintroduce the lean the spec called out. Authored exactly once, in the shared presentation
        // base; the left hand is the mirror of a laterally-centred pose, so its transform is identical.
        Path base = ASSETS.resolve("duality").resolve("models/item").resolve("primordial_trident.json");
        JsonObject display = parse(base).getAsJsonObject("display");
        for (String hand : List.of("firstperson_righthand", "firstperson_lefthand")) {
            assertTrue(display.has(hand), "the shared base must author " + hand);
            JsonArray rotation = display.getAsJsonObject(hand).getAsJsonArray("rotation");
            double pitchX = rotation.get(0).getAsDouble();
            double yawY = rotation.get(1).getAsDouble();
            double rollZ = rotation.get(2).getAsDouble();
            assertTrue(pitchX >= 30.0 && pitchX <= 60.0,
                    hand + " X must read as a ~45° forward pitch, was " + pitchX);
            assertEquals(0.0, yawY, 1.0e-9,
                    hand + " Y (yaw) must be 0 — a non-zero yaw swings the shaft sideways");
            assertEquals(0.0, rollZ, 1.0e-9,
                    hand + " Z (roll) must be 0 — the reported screen-left lean was a roll");
        }
    }

    @Test
    @DisplayName("(models) the model JSONs are copied through to the processed resources")
    void itemModelsReachTheProcessedResources() throws IOException {
        // processResources runs before test, so build/resources/main is always current here - the
        // same guarantee ModelResourcePipelineTest relies on
        Path processed = Path.of("build", "resources", "main", "assets", "duality", "models", "item");
        Path processedGeo = Path.of("build", "resources", "main", "assets",
                TridentGeoModelFactory.NAMESPACE, "geo", "entity");
        assertTrue(Files.isRegularFile(processed.resolve("primordial_trident.json")),
                "the shared presentation base did not reach build/resources/main");
        for (String aspect : ASPECTS) {
            assertTrue(Files.isRegularFile(processed.resolve(aspect + "_trident.json")),
                    aspect + "_trident.json did not reach build/resources/main");
        }
        assertTrue(Files.isRegularFile(processedGeo.resolve("primordial_trident.geo.json")),
                "the geo did not reach build/resources/main - a namespace folder Gradle does not "
                        + "know about would be the first suspect");
        assertTrue(Files.isRegularFile(Path.of("build", "resources", "main", "assets", "duality",
                "animations", "entity", "primordial_trident.animation.json")),
                "the animation did not reach build/resources/main");
    }

    private static BufferedImage readPng(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            BufferedImage image = ImageIO.read(in);
            assertNotNull(image, path + " is not a readable PNG");
            return image;
        }
    }
}
