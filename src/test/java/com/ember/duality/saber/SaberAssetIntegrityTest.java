package com.ember.duality.saber;

import com.ember.duality.saber.client.SaberGeoModelFactory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Asset integrity verification for the redesigned sculpted poly_mesh Zero Sabers (Z &amp; ZX).
 * Validates geometry structure, zero cubes / zero null JSON members / zero rest rotations,
 * outward mirrored winding, zero animation clips, 256x256 dual-layer textures (incl. zero green
 * pixels anywhere on ZX), mathematical display bounds for all 8 contexts, and legacy cleanup.
 */
@DisplayName("Zero Saber sculpted asset integrity")
class SaberAssetIntegrityTest {

    private static final Path DUALITY_ASSETS = Path.of("src", "main", "resources", "assets", "duality");
    private static final Path SABER_ASSETS = Path.of("src", "main", "resources", "assets", SaberGeoModelFactory.NAMESPACE);
    private static final Path DATA = Path.of("src", "main", "resources", "data");

    private static JsonObject parse(Path path) throws Exception {
        try (Reader reader = Files.newBufferedReader(path)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static JsonObject firstGeometry(JsonObject geo) {
        return geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
    }

    private static Map<String, JsonObject> bonesByName(JsonObject geometry) {
        Map<String, JsonObject> bones = new HashMap<>();
        for (JsonElement element : geometry.getAsJsonArray("bones")) {
            JsonObject bone = element.getAsJsonObject();
            bones.put(bone.getAsJsonPrimitive("name").getAsString(), bone);
        }
        return bones;
    }

    private static double[][] positionsOf(JsonObject bone) {
        JsonArray flat = bone.getAsJsonObject("poly_mesh").getAsJsonArray("positions");
        int n = flat.size() / 3;
        double[][] pts = new double[n][3];
        for (int i = 0; i < n; i++) {
            pts[i][0] = flat.get(3 * i).getAsDouble();
            pts[i][1] = flat.get(3 * i + 1).getAsDouble();
            pts[i][2] = flat.get(3 * i + 2).getAsDouble();
        }
        return pts;
    }

    private static double[] boundsY(double[][] pts) {
        double lo = Double.POSITIVE_INFINITY;
        double hi = Double.NEGATIVE_INFINITY;
        for (double[] p : pts) {
            lo = Math.min(lo, p[1]);
            hi = Math.max(hi, p[1]);
        }
        return new double[]{lo, hi};
    }

    private static double[] boundsAbs(double[][] pts, int axis) {
        double lo = Double.POSITIVE_INFINITY;
        double hi = Double.NEGATIVE_INFINITY;
        for (double[] p : pts) {
            lo = Math.min(lo, p[axis]);
            hi = Math.max(hi, p[axis]);
        }
        return new double[]{lo, hi};
    }

    private static double[] applyItemTransform(double[] bedrockPt, JsonObject tf) {
        double px = -bedrockPt[0] / 16.0;
        double py = bedrockPt[1] / 16.0 + 0.01; // GeoItemRenderer preRender net offset
        double pz = bedrockPt[2] / 16.0;

        JsonArray rot = tf.getAsJsonArray("rotation");
        JsonArray trans = tf.getAsJsonArray("translation");
        JsonArray scale = tf.getAsJsonArray("scale");

        double rx = Math.toRadians(rot.get(0).getAsDouble());
        double ry = Math.toRadians(rot.get(1).getAsDouble());
        double rz = Math.toRadians(rot.get(2).getAsDouble());

        // rotationXYZ = Rx * Ry * Rz
        double cz = Math.cos(rz), sz = Math.sin(rz);
        double x1 = px * cz - py * sz;
        double y1 = px * sz + py * cz;
        double z1 = pz;

        double cy = Math.cos(ry), sy = Math.sin(ry);
        double x2 = x1 * cy + z1 * sy;
        double y2 = y1;
        double z2 = -x1 * sy + z1 * cy;

        double cx = Math.cos(rx), sx = Math.sin(rx);
        double x3 = x2;
        double y3 = y2 * cx - z2 * sx;
        double z3 = y2 * sx + z2 * cx;

        return new double[]{
                x3 * scale.get(0).getAsDouble() + trans.get(0).getAsDouble() / 16.0,
                y3 * scale.get(1).getAsDouble() + trans.get(1).getAsDouble() / 16.0,
                z3 * scale.get(2).getAsDouble() + trans.get(2).getAsDouble() / 16.0
        };
    }

    // ---- Legacy cleanup ----

    @Test
    @DisplayName("legacy saber assets under assets/duality/ are deleted")
    void legacyAssetsRemoved() {
        assertFalse(Files.exists(DUALITY_ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json"))));
        assertFalse(Files.exists(DUALITY_ASSETS.resolve(Path.of("animations", "entity", "secret_saber.animation.json"))));
        assertFalse(Files.exists(DUALITY_ASSETS.resolve(Path.of("textures", "entity", "secret_saber.png"))));
        assertFalse(Files.exists(DUALITY_ASSETS.resolve(Path.of("textures", "entity", "secret_saber_black.png"))));
        assertFalse(Files.exists(DUALITY_ASSETS.resolve(Path.of("textures", "entity", "secret_saber_glowmask.png"))));
        assertFalse(Files.exists(DUALITY_ASSETS.resolve(Path.of("textures", "entity", "secret_saber_black_glowmask.png"))));
    }

    // ---- Sculpted poly_mesh geometry ----

    @Test
    @DisplayName("geo: duality_saber 1.12.0, 256x256 texture space, zero cubes, zero explicit nulls")
    void geoHeaderAndPurity() throws Exception {
        JsonObject geo = parse(SABER_ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")));
        assertEquals("1.12.0", geo.getAsJsonPrimitive("format_version").getAsString());

        JsonObject description = firstGeometry(geo).getAsJsonObject("description");
        assertEquals("geometry.secret_saber", description.getAsJsonPrimitive("identifier").getAsString());
        assertEquals(256, description.getAsJsonPrimitive("texture_width").getAsInt());
        assertEquals(256, description.getAsJsonPrimitive("texture_height").getAsInt());

        Map<String, JsonObject> bones = bonesByName(firstGeometry(geo));
        assertEquals(3, bones.size(), "exactly HILT, BLADE_CORE, BLADE_AURA — no stair-stepped segments");
        assertTrue(bones.containsKey("HILT"));
        assertTrue(bones.containsKey("BLADE_CORE"));
        assertTrue(bones.containsKey("BLADE_AURA"));

        for (Map.Entry<String, JsonObject> entry : bones.entrySet()) {
            JsonObject bone = entry.getValue();
            assertFalse(bone.has("cubes"), entry.getKey() + " must carry poly_mesh only, zero Bedrock cubes");
            assertFalse(bone.has("parent"), entry.getKey() + " must omit parent (never explicit null)");
            assertTrue(bone.has("poly_mesh"), entry.getKey() + " must carry a poly_mesh");
            for (Map.Entry<String, JsonElement> member : bone.entrySet()) {
                assertFalse(member.getValue().isJsonNull(),
                        entry.getKey() + "." + member.getKey() + " must never be explicit JSON null");
            }
            if (bone.has("rotation")) {
                JsonArray rot = bone.getAsJsonArray("rotation");
                for (int i = 0; i < 3; i++) {
                    assertEquals(0.0, rot.get(i).getAsDouble(), 1e-9, entry.getKey() + " rest rotation must be 0");
                }
            }
        }
    }

    @Test
    @DisplayName("geo: sculpted continuous blade, aura wraps core, mirrored normals point outward")
    void geoProportionsAndWinding() throws Exception {
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                SABER_ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));

        double[][] hiltPts = positionsOf(bones.get("HILT"));
        double[][] corePts = positionsOf(bones.get("BLADE_CORE"));
        double[][] auraPts = positionsOf(bones.get("BLADE_AURA"));

        double[] hiltY = boundsY(hiltPts);
        double[] coreY = boundsY(corePts);
        double[] auraY = boundsY(auraPts);
        assertTrue(hiltY[1] - hiltY[0] <= 9.0, "compact sculpted hilt height (~7.5-8.3 units)");
        assertTrue(coreY[1] - coreY[0] >= 21.0, "heroic continuous energy blade length (>= 21 units)");
        assertTrue(auraY[1] > coreY[1], "BLADE_AURA tip extends cleanly past BLADE_CORE");

        double[] coreZ = boundsAbs(corePts, 2);
        double[] auraZ = boundsAbs(auraPts, 2);
        assertTrue(auraZ[1] > coreZ[1] && auraZ[0] < coreZ[0],
                "BLADE_AURA thickness wraps cleanly around BLADE_CORE");

        for (String name : new String[]{"HILT", "BLADE_CORE", "BLADE_AURA"}) {
            JsonObject pm = bones.get(name).getAsJsonObject("poly_mesh");
            assertFalse(pm.getAsJsonPrimitive("normalized_uvs").getAsBoolean());
            JsonArray pos = pm.getAsJsonArray("positions");
            JsonArray norm = pm.getAsJsonArray("normals");
            JsonArray uvs = pm.getAsJsonArray("uvs");
            JsonArray polys = pm.getAsJsonArray("polys");
            assertTrue(polys.size() >= 200, name + " must be smoothly sculpted (got " + polys.size() + " tris)");

            for (JsonElement polyEl : polys) {
                JsonArray tri = polyEl.getAsJsonArray();
                assertEquals(3, tri.size(), name + " polys must be triangles");
                double[][] v = new double[3][3];
                int nIdx = tri.get(0).getAsJsonArray().get(1).getAsInt();
                for (int j = 0; j < 3; j++) {
                    JsonArray ref = tri.get(j).getAsJsonArray();
                    int pIdx = ref.get(0).getAsInt();
                    int uvIdx = ref.get(2).getAsInt();
                    assertTrue(pIdx >= 0 && pIdx * 3 + 2 < pos.size());
                    assertTrue(uvIdx >= 0 && uvIdx * 2 + 1 < uvs.size());
                    double u = uvs.get(uvIdx * 2).getAsDouble();
                    double vv = uvs.get(uvIdx * 2 + 1).getAsDouble();
                    assertTrue(u >= 0 && u <= 256 && vv >= 0 && vv <= 256,
                            name + " UV out of 256x256 bounds: (" + u + ", " + vv + ")");
                    // Mirror X matching SaberMeshQuads.
                    v[j][0] = -pos.get(pIdx * 3).getAsDouble();
                    v[j][1] = pos.get(pIdx * 3 + 1).getAsDouble();
                    v[j][2] = pos.get(pIdx * 3 + 2).getAsDouble();
                }
                double bx = v[1][0] - v[0][0], by = v[1][1] - v[0][1], bz = v[1][2] - v[0][2];
                double cx = v[2][0] - v[0][0], cy = v[2][1] - v[0][1], cz = v[2][2] - v[0][2];
                double gx = by * cz - bz * cy, gy = bz * cx - bx * cz, gz = bx * cy - by * cx;
                double glen = Math.sqrt(gx * gx + gy * gy + gz * gz);
                assertTrue(glen > 1e-8, name + " contains degenerate zero-area triangle");
                gx /= glen; gy /= glen; gz /= glen;
                double sx = norm.get(nIdx * 3).getAsDouble();
                double sy = norm.get(nIdx * 3 + 1).getAsDouble();
                double sz = norm.get(nIdx * 3 + 2).getAsDouble();
                double dot = gx * sx + gy * sy + gz * sz;
                assertTrue(dot > 0.98, name + " mirrored winding inverted (dot=" + dot + ")");
            }
        }
    }

    // ---- Animations ----

    @Test
    @DisplayName("animation: ZERO slash/swing/bob clips on the sword mesh")
    void animationHasZeroClips() throws Exception {
        JsonObject anim = parse(SABER_ASSETS.resolve(Path.of("animations", "entity", "secret_saber.animation.json")));
        assertEquals("1.8.0", anim.getAsJsonPrimitive("format_version").getAsString());
        JsonObject animations = anim.getAsJsonObject("animations");
        assertEquals(0, animations.size(), "zero animation clips — vanilla arm swing only");
    }

    // ---- Item model & all 8 display transforms ----

    @Test
    @DisplayName("item model: 8 valid transforms, gui/fixed 45 deg strictly in [0,1], grounded, heroic 3P scale")
    void itemModelDisplayTransforms() throws Exception {
        JsonObject model = parse(DUALITY_ASSETS.resolve(Path.of("models", "item", "secret_saber.json")));
        assertEquals("builtin/entity", model.getAsJsonPrimitive("parent").getAsString());

        JsonObject display = model.getAsJsonObject("display");
        String[] contexts = {"thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand",
                "firstperson_lefthand", "gui", "ground", "fixed", "head"};
        for (String ctx : contexts) {
            JsonObject tf = display.getAsJsonObject(ctx);
            assertNotNull(tf, "missing display context " + ctx);
            for (String ch : new String[]{"rotation", "translation", "scale"}) {
                assertEquals(3, tf.getAsJsonArray(ch).size(), ctx + "." + ch + " must have 3 elements");
            }
        }

        // Load all vertices across the 3 bones to verify exact transformed bounds.
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                SABER_ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));
        List<double[]> allPts = new ArrayList<>();
        for (String b : new String[]{"HILT", "BLADE_CORE", "BLADE_AURA"}) {
            for (double[] p : positionsOf(bones.get(b))) {
                allPts.add(p);
            }
        }

        // gui & fixed: exact 45 deg diagonal tilt, strictly centered inside [0.0, 1.0].
        for (String slotCtx : new String[]{"gui", "fixed"}) {
            JsonObject tf = display.getAsJsonObject(slotCtx);
            assertEquals(-45.0, tf.getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6,
                    slotCtx + " must tilt 45 deg diagonally");
            double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
            for (double[] p : allPts) {
                double[] t = applyItemTransform(p, tf);
                minX = Math.min(minX, t[0] + 0.5);
                maxX = Math.max(maxX, t[0] + 0.5);
                minY = Math.min(minY, t[1] + 0.5);
                maxY = Math.max(maxY, t[1] + 0.5);
            }
            assertTrue(minX >= 0.0 && maxX <= 1.0, slotCtx + " X overflows [0,1]: [" + minX + ", " + maxX + "]");
            assertTrue(minY >= 0.0 && maxY <= 1.0, slotCtx + " Y overflows [0,1]: [" + minY + ", " + maxY + "]");
            assertEquals(0.5, 0.5 * (minX + maxX), 0.03, slotCtx + " X centered");
            assertEquals(0.5, 0.5 * (minY + maxY), 0.03, slotCtx + " Y centered");
        }

        // ground: rests low near y in [0.0, 0.30] (never floating 0.86 blocks above ground).
        double groundMinY = 1e9;
        for (double[] p : allPts) {
            groundMinY = Math.min(groundMinY, applyItemTransform(p, display.getAsJsonObject("ground"))[1]);
        }
        assertTrue(groundMinY >= 0.0 && groundMinY <= 0.30,
                "ground pommel should rest near y=0.05..0.30, got " + groundMinY);

        // Exact handheld orientation: cutting edge & longer front tsuba wing (+X internal) face
        // forward (-Z) on both right-hand contexts; left-hand mirrors cleanly.
        assertVec3(display.getAsJsonObject("firstperson_righthand").getAsJsonArray("rotation"),
                0.0, 90.0, -12.0, "firstperson_righthand.rotation");
        // Blades pre-negate rotY/rotZ so ItemTransform.apply(true) keeps cutting edge pointing forward (-Z).
        assertVec3(display.getAsJsonObject("firstperson_lefthand").getAsJsonArray("rotation"),
                0.0, -90.0, 12.0, "firstperson_lefthand.rotation");
        assertVec3(display.getAsJsonObject("thirdperson_righthand").getAsJsonArray("rotation"),
                0.0, 90.0, -14.0, "thirdperson_righthand.rotation");
        assertVec3(display.getAsJsonObject("thirdperson_lefthand").getAsJsonArray("rotation"),
                0.0, -90.0, 14.0, "thirdperson_lefthand.rotation");

        // Verify forward orientation mathematically on real exported vertices for 1P_right and 3P_right.
        double[][] corePts = positionsOf(bones.get("BLADE_CORE"));
        double[] midEdge = null, midSpine = null;
        for (double[] p : corePts) {
            if (p[1] >= 17.5 && p[1] <= 19.2) {
                if (midEdge == null || p[0] < midEdge[0]) midEdge = p;
                if (midSpine == null || p[0] > midSpine[0]) midSpine = p;
            }
        }
        assertNotNull(midEdge, "expected mid-blade cutting edge vertex");
        assertNotNull(midSpine, "expected mid-blade spine vertex");
        double[] guardFrontWing = {-2.38, 5.92, 0.0};
        double[] guardBackWing = {1.52, 5.74, 0.0};
        for (String handCtx : new String[]{"firstperson_righthand", "thirdperson_righthand"}) {
            JsonObject tf = display.getAsJsonObject(handCtx);
            double[] front = applyItemTransform(guardFrontWing, tf);
            double[] back = applyItemTransform(guardBackWing, tf);
            double[] edge = applyItemTransform(midEdge, tf);
            double[] spine = applyItemTransform(midSpine, tf);
            assertTrue(front[2] < 0.0, handCtx + " front tsuba wing must point forward (z < 0), got " + front[2]);
            assertTrue(front[2] < back[2], handCtx + " front wing must be forward of back wing");
            assertTrue(edge[2] < spine[2], handCtx + " cutting edge must be more forward (smaller z) than spine");
        }

        // 3rd person: sensible heroic length (~1.2-1.4 blocks).
        double tpMinX = 1e9, tpMaxX = -1e9, tpMinY = 1e9, tpMaxY = -1e9, tpMinZ = 1e9, tpMaxZ = -1e9;
        for (double[] p : allPts) {
            double[] t = applyItemTransform(p, display.getAsJsonObject("thirdperson_righthand"));
            tpMinX = Math.min(tpMinX, t[0]); tpMaxX = Math.max(tpMaxX, t[0]);
            tpMinY = Math.min(tpMinY, t[1]); tpMaxY = Math.max(tpMaxY, t[1]);
            tpMinZ = Math.min(tpMinZ, t[2]); tpMaxZ = Math.max(tpMaxZ, t[2]);
        }
        double dx = tpMaxX - tpMinX, dy = tpMaxY - tpMinY, dz = tpMaxZ - tpMinZ;
        double diag = Math.sqrt(dx * dx + dy * dy + dz * dz);
        assertTrue(diag >= 1.15 && diag <= 1.45, "3P held length should be ~1.2-1.4 blocks, got " + diag);
    }

    // ---- 256x256 Dual-Layer Textures ----

    @Test
    @DisplayName("textures: all six 256x256 PNGs exist, ZX has strictly ZERO green pixels, plasma alphas valid")
    void textureIntegrityAndColorIdentity() throws Exception {
        String[] all = {
                "z_saber_hilt.png", "zx_saber_hilt.png",
                "z_saber_blade.png", "z_saber_aura.png",
                "zx_saber_blade.png", "zx_saber_aura.png"
        };
        Map<String, BufferedImage> imgs = new HashMap<>();
        for (String name : all) {
            BufferedImage img = ImageIO.read(SABER_ASSETS.resolve(Path.of("textures", "entity", name)).toFile());
            assertNotNull(img, name + " must be readable PNG");
            assertEquals(256, img.getWidth(), name + " width");
            assertEquals(256, img.getHeight(), name + " height");
            imgs.put(name, img);
        }

        // STRICT: zero green-dominant pixels anywhere on ZX hilt, ZX blade, or ZX aura!
        for (String zxName : new String[]{"zx_saber_hilt.png", "zx_saber_blade.png", "zx_saber_aura.png"}) {
            BufferedImage img = imgs.get(zxName);
            int greenPixels = 0;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int rgb = img.getRGB(x, y);
                    int r = (rgb >> 16) & 0xFF;
                    int g = (rgb >> 8) & 0xFF;
                    int b = rgb & 0xFF;
                    if (g > r && g > b) {
                        greenPixels++;
                    }
                }
            }
            assertEquals(0, greenPixels, zxName + " must have ZERO green-dominant pixels");
        }

        // Z blade body is saturated emerald (not cyan).
        int zMid = imgs.get("z_saber_blade.png").getRGB(76, 128);
        int zr = (zMid >> 16) & 0xFF, zg = (zMid >> 8) & 0xFF, zb = zMid & 0xFF;
        assertTrue(zg >= 150 && zg > zr && zg - zb > 40,
                "Z blade body must be saturated emerald, got rgb=(" + zr + "," + zg + "," + zb + ")");

        // ZX blade core is abyssal obsidian-black, cutting edge is bright white-violet!
        int zxCore = imgs.get("zx_saber_blade.png").getRGB(90, 128);
        int cr = (zxCore >> 16) & 0xFF, cg = (zxCore >> 8) & 0xFF, cb = zxCore & 0xFF;
        assertTrue(cr < 40 && cg < 30 && cb < 65,
                "ZX blade core must be abyssal near-black, got rgb=(" + cr + "," + cg + "," + cb + ")");
        int zxEdge = imgs.get("zx_saber_blade.png").getRGB(2, 128);
        int er = (zxEdge >> 16) & 0xFF, eg = (zxEdge >> 8) & 0xFF, eb = zxEdge & 0xFF;
        assertTrue(er > 200 && eb > 220 && eb >= eg,
                "ZX cutting edge must be bright white-violet, got rgb=(" + er + "," + eg + "," + eb + ")");

        // Aura textures carry genuine smooth alpha falloff.
        for (String auraName : new String[]{"z_saber_aura.png", "zx_saber_aura.png"}) {
            BufferedImage img = imgs.get(auraName);
            int minA = 255, maxA = 0;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int a = (img.getRGB(x, y) >>> 24) & 0xFF;
                    minA = Math.min(minA, a);
                    maxA = Math.max(maxA, a);
                }
            }
            assertEquals(0, minA, auraName + " must fade to alpha 0 at edges/tip");
            assertTrue(maxA >= 120, auraName + " must carry visible glowing alpha (max=" + maxA + ")");
        }
    }

    // ---- Secret acquisition & recipe data ----

    @Test
    @DisplayName("loot modifiers (Z 2/500 = 0.004, ZX 1/500 = 0.002), index & upgrade recipe JSON stay wired")
    void acquisitionDataWiring() throws Exception {
        JsonObject zMod = parse(DATA.resolve(Path.of("duality", "loot_modifiers", "secret_saber_ancient_city.json")));
        assertEquals("duality:add_item", zMod.getAsJsonPrimitive("type").getAsString());
        assertEquals("duality:secret_saber", zMod.getAsJsonPrimitive("item").getAsString());
        assertEquals(0.004, zMod.getAsJsonPrimitive("chance").getAsDouble(), 1e-7);

        JsonObject zxMod = parse(DATA.resolve(Path.of("duality", "loot_modifiers", "zx_saber_ancient_city.json")));
        assertEquals("duality:add_item", zxMod.getAsJsonPrimitive("type").getAsString());
        assertEquals("duality:secret_saber", zxMod.getAsJsonPrimitive("item").getAsString());
        assertEquals(0.002, zxMod.getAsJsonPrimitive("chance").getAsDouble(), 1e-7);
        assertEquals("black", zxMod.getAsJsonPrimitive("saber_tier").getAsString());

        JsonObject index = parse(DATA.resolve(Path.of("forge", "loot_modifiers", "global_loot_modifiers.json")));
        List<String> entries = new ArrayList<>();
        for (JsonElement el : index.getAsJsonArray("entries")) {
            entries.add(el.getAsString());
        }
        assertTrue(entries.contains("duality:secret_saber_ancient_city"));
        assertTrue(entries.contains("duality:zx_saber_ancient_city"));

        JsonObject recipe = parse(DATA.resolve(Path.of("duality", "recipes", "secret_saber_black.json")));
        assertEquals("duality:saber_upgrade", recipe.getAsJsonPrimitive("type").getAsString());
    }

    private static void assertVec3(JsonArray arr, double x, double y, double z, String label) {
        assertEquals(x, arr.get(0).getAsDouble(), 1e-6, label + ".x");
        assertEquals(y, arr.get(1).getAsDouble(), 1e-6, label + ".y");
        assertEquals(z, arr.get(2).getAsDouble(), 1e-6, label + ".z");
    }
}
