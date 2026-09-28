package com.ember.duality.saber;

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
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Secret Saber's shipped assets, verified against the authored spec — the same
 * integrity approach as the trident suite: every JSON the game loads is parsed, not
 * string-matched, and the two textures are read pixel-wise so the geo/texture UV
 * contract and the GREEN/BLACK variant identities cannot silently drift.
 */
@DisplayName("Secret Saber asset integrity")
class SaberAssetIntegrityTest {

    private static final Path ASSETS = Path.of("src", "main", "resources", "assets", "duality");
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

    private static JsonObject cube(Map<String, JsonObject> bones, String boneName, int index) {
        return bones.get(boneName).getAsJsonArray("cubes").get(index).getAsJsonObject();
    }

    private static void assertCube(JsonObject cube, double[] origin, double[] size) {
        JsonArray originArray = cube.getAsJsonArray("origin");
        JsonArray sizeArray = cube.getAsJsonArray("size");
        for (int i = 0; i < 3; i++) {
            assertEquals(origin[i], originArray.get(i).getAsDouble(), 1e-9, "origin[" + i + "]");
            assertEquals(size[i], sizeArray.get(i).getAsDouble(), 1e-9, "size[" + i + "]");
        }
    }

    // ---- Geometry rig ----

    @Test
    @DisplayName("geo: identifier, 128x128 texture space, bedrock 1.12.0 format")
    void geoHeader() throws Exception {
        JsonObject geo = parse(ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")));
        assertEquals("1.12.0", geo.getAsJsonPrimitive("format_version").getAsString());

        JsonObject description = firstGeometry(geo).getAsJsonObject("description");
        assertEquals("geometry.secret_saber", description.getAsJsonPrimitive("identifier").getAsString());
        assertEquals(128, description.getAsJsonPrimitive("texture_width").getAsInt());
        assertEquals(128, description.getAsJsonPrimitive("texture_height").getAsInt());
    }

    @Test
    @DisplayName("geo: six-bone rig — ROOT, HILT, and the four-bone BLADE whip chain")
    void geoBoneStructure() throws Exception {
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));

        assertEquals(6, bones.size(), "exactly ROOT, HILT, BLADE, BLADE_MID1, BLADE_MID2, BLADE_TIP");
        assertTrue(bones.containsKey("ROOT") && bones.containsKey("HILT") && bones.containsKey("BLADE")
                && bones.containsKey("BLADE_MID1") && bones.containsKey("BLADE_MID2")
                && bones.containsKey("BLADE_TIP"));
        assertFalse(bones.get("ROOT").has("parent"),
                "ROOT is the root — its parent key must be ABSENT, never explicit null: GeckoLib reads it"
                        + " with GsonHelper.getAsString(obj, \"parent\", null), which throws on a"
                        + " present-but-null member and crashed the live client at resource load (2026-09-15)");
        assertEquals("ROOT", bones.get("HILT").getAsJsonPrimitive("parent").getAsString());
        assertEquals("ROOT", bones.get("BLADE").getAsJsonPrimitive("parent").getAsString());
        // The whip chain: each segment is its own bone so the flex keys can travel down the blade.
        assertEquals("BLADE", bones.get("BLADE_MID1").getAsJsonPrimitive("parent").getAsString());
        assertEquals("BLADE_MID1", bones.get("BLADE_MID2").getAsJsonPrimitive("parent").getAsString());
        assertEquals("BLADE_MID2", bones.get("BLADE_TIP").getAsJsonPrimitive("parent").getAsString());

        assertEquals(4, bones.get("HILT").getAsJsonArray("cubes").size());
        assertEquals(1, bones.get("BLADE").getAsJsonArray("cubes").size());
        assertEquals(1, bones.get("BLADE_MID1").getAsJsonArray("cubes").size());
        assertEquals(1, bones.get("BLADE_MID2").getAsJsonArray("cubes").size());
        assertEquals(2, bones.get("BLADE_TIP").getAsJsonArray("cubes").size(),
                "the tip bone carries the upper segment and the cap");

        // The BLADE bone pivots at the emitter's mouth (y=16.8) — where the energy blade starts —
        // and every child pivots exactly at its joint with the segment below, so a flex key on any
        // bone bends the blade FROM that joint, never from its middle.
        assertEquals(16.8, bones.get("BLADE").getAsJsonArray("pivot").get(1).getAsDouble(), 1e-9);
        assertEquals(25.0, bones.get("BLADE_MID1").getAsJsonArray("pivot").get(1).getAsDouble(), 1e-9);
        assertEquals(33.4, bones.get("BLADE_MID2").getAsJsonArray("pivot").get(1).getAsDouble(), 1e-9);
        assertEquals(41.8, bones.get("BLADE_TIP").getAsJsonArray("pivot").get(1).getAsDouble(), 1e-9);
    }

    @Test
    @DisplayName("geo: no bone member is an explicit JSON null — GeckoLib's GsonHelper reads throw on them")
    void geoHasNoExplicitNullMembers() throws Exception {
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));

        // Plain-Gson parsing treats "member": null and an absent member identically, but GeckoLib
        // does not: it reads bone members through GsonHelper's getAsX(obj, key, default) overloads,
        // which return the default only for an ABSENT key and throw JsonSyntaxException on a
        // present-but-null one. The saber's first live boot crashed in that exact gap
        // (ROOT "parent": null, 2026-09-15) — a headless plain-parse test could never see it.
        for (Map.Entry<String, JsonObject> bone : bones.entrySet()) {
            for (Map.Entry<String, JsonElement> member : bone.getValue().entrySet()) {
                assertFalse(member.getValue().isJsonNull(),
                        bone.getKey() + "." + member.getKey() + " is an explicit JSON null");
            }
        }
    }

    @Test
    @DisplayName("geo: the nine cubes match the authored spec — hilt stack and the Zero-length whip blade")
    void geoCubeSpec() throws Exception {
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));

        // HILT stack, bottom to top: pommel, grip, guard, emitter.
        assertCube(cube(bones, "HILT", 0), new double[]{-1.1, 9.0, -1.1}, new double[]{2.2, 0.7, 2.2});   // POMMEL
        assertCube(cube(bones, "HILT", 1), new double[]{-0.9, 9.5, -0.9}, new double[]{1.8, 4.6, 1.8});   // GRIP
        assertCube(cube(bones, "HILT", 2), new double[]{-3.2, 14.1, -0.7}, new double[]{6.4, 0.9, 1.4}); // GUARD
        assertCube(cube(bones, "HILT", 3), new double[]{-1.4, 15.0, -1.4}, new double[]{2.8, 1.8, 2.8}); // EMITTER

        // BLADE chain: four bones, five cubes, tapering to the tip — the MMX DiVE Zero silhouette,
        // one segment per flex joint (thin in z, wide in x, shrinking with height).
        assertCube(cube(bones, "BLADE", 0), new double[]{-1.8, 16.8, -0.2}, new double[]{3.6, 8.2, 0.4});     // SEG_BASE
        assertCube(cube(bones, "BLADE_MID1", 0), new double[]{-1.45, 25.0, -0.18}, new double[]{2.9, 8.4, 0.36}); // SEG_MID1
        assertCube(cube(bones, "BLADE_MID2", 0), new double[]{-1.1, 33.4, -0.16}, new double[]{2.2, 8.4, 0.32});   // SEG_MID2
        assertCube(cube(bones, "BLADE_TIP", 0), new double[]{-0.65, 41.8, -0.14}, new double[]{1.3, 7.4, 0.28});  // SEG_UPPER
        assertCube(cube(bones, "BLADE_TIP", 1), new double[]{-0.1, 49.2, -0.07}, new double[]{0.2, 1.6, 0.14});  // TIP (sharpened point)

        // The taper is strict and the segments stack without gaps, walked in chain order.
        String[] chain = {"BLADE", "BLADE_MID1", "BLADE_MID2", "BLADE_TIP", "BLADE_TIP"};
        int[] cubeIndex = {0, 0, 0, 0, 1};
        double prevWidth = Double.MAX_VALUE;
        double prevTop = Double.NaN;
        for (int i = 0; i < chain.length; i++) {
            JsonObject c = cube(bones, chain[i], cubeIndex[i]);
            double width = c.getAsJsonArray("size").get(0).getAsDouble();
            double bottom = c.getAsJsonArray("origin").get(1).getAsDouble();
            double top = bottom + c.getAsJsonArray("size").get(1).getAsDouble();
            assertTrue(width < prevWidth, "blade width tapers monotonically");
            if (i > 0) {
                assertEquals(prevTop, bottom, 1e-9, "blade segments stack without gaps");
            }
            prevWidth = width;
            prevTop = top;
        }

        // Identity proportions: a Zero-length blade (16.8 to 50.8 bedrock units after the tip was
        // sharpened to a finer point) on a compact hilt — the whole weapon spans 9.0 to 50.8 (about
        // 2.6 blocks before the 0.72 hand scale, ~1.9 blocks in hand).
        double bladeLength = 50.8 - 16.8;
        double hiltHeight = 15.0 + 1.8 - 9.0;
        assertTrue(bladeLength > 4.0 * hiltHeight, "the blade dominates the silhouette like the reference art");
        assertTrue(50.8 - 9.0 > 38, "total length ~2.6 blocks");
    }

    @Test
    @DisplayName("geo: every face of every cube carries an in-bounds per-face UV rect")
    void geoUvRectsInBounds() throws Exception {
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));

        String[] faces = {"north", "south", "east", "west", "up", "down"};
        int cubeCount = 0;
        for (String boneName : new String[]{"HILT", "BLADE", "BLADE_MID1", "BLADE_MID2", "BLADE_TIP"}) {
            for (JsonElement cubeElement : bones.get(boneName).getAsJsonArray("cubes")) {
                cubeCount++;
                JsonObject uv = cubeElement.getAsJsonObject().getAsJsonObject("uv");
                for (String face : faces) {
                    assertNotNull(uv.getAsJsonObject(face), boneName + " cube must define face '" + face + "'");
                    JsonObject rect = uv.getAsJsonObject(face);
                    int u = rect.getAsJsonArray("uv").get(0).getAsInt();
                    int v = rect.getAsJsonArray("uv").get(1).getAsInt();
                    int w = rect.getAsJsonArray("uv_size").get(0).getAsInt();
                    int h = rect.getAsJsonArray("uv_size").get(1).getAsInt();
                    assertTrue(w > 0 && h > 0, face + " island has positive size");
                    assertTrue(u >= 0 && v >= 0, face + " island starts inside the atlas");
                    assertTrue(u + w <= 128 && v + h <= 128,
                            face + " island [" + u + "," + v + " " + w + "x" + h + "] stays inside 128x128");
                }
            }
        }
        assertEquals(9, cubeCount);
    }

    @Test
    @DisplayName("geo: the key UV islands pin the geo-to-texture contract")
    void geoKeyUvIslands() throws Exception {
        Map<String, JsonObject> bones = bonesByName(firstGeometry(parse(
                ASSETS.resolve(Path.of("geo", "entity", "secret_saber.geo.json")))));

        JsonObject bladeCube = bones.get("BLADE").getAsJsonArray("cubes").get(0).getAsJsonObject();
        assertEquals("[2,4]", bladeCube.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv").toString());
        assertEquals("[20,26]", bladeCube.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv_size").toString());

        // The chain reuses the old segment islands in order (stretched, never repainted): MID1
        // takes mid1's island, MID2 takes mid2's — the gradient still darkens down the blade.
        assertEquals("[2,30]", bones.get("BLADE_MID1").getAsJsonArray("cubes").get(0).getAsJsonObject()
                .getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv").toString());
        assertEquals("[2,56]", bones.get("BLADE_MID2").getAsJsonArray("cubes").get(0).getAsJsonObject()
                .getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv").toString());

        JsonObject gripCube = bones.get("HILT").getAsJsonArray("cubes").get(1).getAsJsonObject();
        assertEquals("[2,102]", gripCube.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv").toString());
        assertEquals("[12,20]", gripCube.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv_size").toString());

        JsonObject guardCube = bones.get("HILT").getAsJsonArray("cubes").get(2).getAsJsonObject();
        assertEquals("[102,2]", guardCube.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv").toString());

        JsonObject emitterCube = bones.get("HILT").getAsJsonArray("cubes").get(3).getAsJsonObject();
        assertEquals("[102,46]", emitterCube.getAsJsonObject("uv").getAsJsonObject("north").getAsJsonArray("uv").toString());
    }

    // ---- Animation ----

    @Test
    @DisplayName("animation: IDLE plus the four slash clips, IDLE loop-smooth on every channel")
    void animationIdleClip() throws Exception {
        JsonObject anim = parse(ASSETS.resolve(Path.of("animations", "entity", "secret_saber.animation.json")));
        assertEquals("1.8.0", anim.getAsJsonPrimitive("format_version").getAsString());

        JsonObject animations = anim.getAsJsonObject("animations");
        // IDLE plus one clip per swing direction: the held mesh plays the cuts itself, on the same
        // arc the trail ribbon samples — the full clip-level contract lives in
        // SaberAnimationContractTest; this pins that the set ships at all.
        assertEquals(5, animations.size(),
                "IDLE plus SLASH_{HORIZONTAL,VERTICAL,DIAGONAL,REVERSE_DIAGONAL} — the mesh plays every cut");
        JsonObject idle = animations.getAsJsonObject("IDLE");
        assertEquals(true, idle.getAsJsonPrimitive("loop").getAsBoolean());
        assertEquals(1.6, idle.getAsJsonPrimitive("animation_length").getAsDouble(), 1e-9);

        JsonObject bones = idle.getAsJsonObject("bones");
        for (String boneName : new String[]{"ROOT", "HILT", "BLADE"}) {
            JsonObject bone = bones.getAsJsonObject(boneName);
            assertNotNull(bone, "animation bone " + boneName + " must exist in the rig");
            for (Map.Entry<String, JsonElement> channel : bone.entrySet()) {
                JsonObject keys = channel.getValue().getAsJsonObject();
                JsonArray first = keys.entrySet().iterator().next().getValue().getAsJsonArray();
                JsonArray last = keys.getAsJsonArray(keys.keySet().stream()
                        .sorted((a, b) -> Double.compare(Double.parseDouble(a), Double.parseDouble(b)))
                        .reduce((firstKey, secondKey) -> secondKey).orElseThrow());
                assertEquals(first.toString(), last.toString(),
                        boneName + " " + channel.getKey() + " must end where it began to loop cleanly");
            }
        }

        // The idle is subtle: a bob measured in hundredths of a block, never a jump.
        JsonArray bob = bones.getAsJsonObject("ROOT").getAsJsonObject("position").getAsJsonArray("0.40000");
        assertTrue(Math.abs(bob.get(1).getAsDouble()) <= 0.05, "idle bob stays subtle");
    }

    // ---- Item model ----

    @Test
    @DisplayName("item model: builtin/entity with all eight display contexts")
    void itemModelDisplayContexts() throws Exception {
        JsonObject model = parse(ASSETS.resolve(Path.of("models", "item", "secret_saber.json")));
        assertEquals("builtin/entity", model.getAsJsonPrimitive("parent").getAsString());

        JsonObject display = model.getAsJsonObject("display");
        String[] contexts = {"thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand",
                "firstperson_lefthand", "gui", "ground", "fixed", "head"};
        for (String context : contexts) {
            JsonObject transform = display.getAsJsonObject(context);
            assertNotNull(transform, "display context " + context + " missing");
            // Every transform channel must be exactly three components. Minecraft's
            // ItemTransform deserializer throws "Expected 3 translation values, found: N"
            // and drops the whole model to missing-texture at bake time. Plain-Gson tests
            // are blind to over-long arrays, so a stray 4th value passes headless and only
            // crashes the live client (a 4-value translation did exactly that, 2026-09-16).
            for (String channel : new String[]{"rotation", "translation", "scale"}) {
                assertNotNull(transform.getAsJsonArray(channel), context + " missing " + channel);
                assertEquals(3, transform.getAsJsonArray(channel).size(),
                        context + " " + channel + " must have exactly 3 values (Minecraft ItemTransform requirement)");
            }
        }

        // The hand displays carry the vanilla sword rotations (pinned, with their
        // grip-preserving translations, by SaberAnimationContractTest's hold contract);
        // the scales are the trident's vocabulary — tuned so a ~2-block weapon reads
        // correctly in hand without clipping through the camera.
        assertEquals(0.85, display.getAsJsonObject("thirdperson_righthand").getAsJsonArray("scale").get(0).getAsDouble(), 1e-9);
        assertEquals(0.68, display.getAsJsonObject("firstperson_righthand").getAsJsonArray("scale").get(0).getAsDouble(), 1e-9);
        assertEquals(-6, display.getAsJsonObject("gui").getAsJsonArray("translation").get(1).getAsInt());
    }

    // ---- Sounds and language ----

    @Test
    @DisplayName("sounds: slash and impact are layered vanilla events, no shipped audio files")
    void soundsAreVanillaLayers() throws Exception {
        JsonObject sounds = parse(ASSETS.resolve("sounds.json"));

        for (String event : new String[]{"saber_slash", "saber_impact"}) {
            JsonObject entry = sounds.getAsJsonObject(event);
            assertNotNull(entry, "sound event " + event + " missing");
            assertNotNull(entry.getAsJsonPrimitive("subtitle"));

            JsonArray layers = entry.getAsJsonArray("sounds");
            assertTrue(layers.size() >= 2, event + " layers at least two sounds");
            for (JsonElement layerElement : layers) {
                JsonObject layer = layerElement.getAsJsonObject();
                assertTrue(layer.getAsJsonPrimitive("name").getAsString().startsWith("minecraft:"),
                        event + " references vanilla audio only");
                double volume = layer.getAsJsonPrimitive("volume").getAsDouble();
                assertTrue(volume > 0.0 && volume <= 1.0, "layer volume inside (0, 1]");
            }
        }
    }

    @Test
    @DisplayName("lang: item name, secret lore tooltip and both subtitles exist")
    void langKeys() throws Exception {
        JsonObject lang = parse(ASSETS.resolve(Path.of("lang", "en_us.json")));
        // One item id, two tier-derived display names (SecretSaberItem#getName): the base blade is the
        // Z Saber, the black upgrade the ZX Saber.
        assertEquals("Z Saber", lang.getAsJsonPrimitive("item.duality.secret_saber").getAsString());
        assertEquals("ZX Saber", lang.getAsJsonPrimitive("item.duality.secret_saber.black").getAsString());
        assertTrue(lang.getAsJsonPrimitive("tooltip.duality.secret_saber.lore").getAsString().length() > 10);
        // The one mechanic hint on the tooltip — the combo beam finisher.
        assertTrue(lang.getAsJsonPrimitive("tooltip.duality.secret_saber.combo").getAsString().length() > 10);
        assertNotNull(lang.getAsJsonPrimitive("subtitles.duality.saber_slash"));
        assertNotNull(lang.getAsJsonPrimitive("subtitles.duality.saber_impact"));
    }

    // ---- Secret acquisition ----

    @Test
    @DisplayName("loot modifier: 1% drop from ancient city chests, registered globally")
    void lootModifierWiring() throws Exception {
        JsonObject modifier = parse(DATA.resolve(Path.of("duality", "loot_modifiers", "secret_saber_ancient_city.json")));
        assertEquals("duality:add_item", modifier.getAsJsonPrimitive("type").getAsString());
        assertEquals("duality:secret_saber", modifier.getAsJsonPrimitive("item").getAsString());

        double chance = modifier.getAsJsonPrimitive("chance").getAsDouble();
        assertTrue(chance > 0.0 && chance <= 0.05, "the saber stays a secret — a rare find, not a handout");

        JsonObject condition = modifier.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("forge:loot_table_id", condition.getAsJsonPrimitive("condition").getAsString());
        assertEquals("minecraft:chests/ancient_city", condition.getAsJsonPrimitive("loot_table_id").getAsString());

        JsonObject global = parse(DATA.resolve(Path.of("forge", "loot_modifiers", "global_loot_modifiers.json")));
        assertTrue(global.getAsJsonArray("entries").contains(JsonParser.parseString("\"duality:secret_saber_ancient_city\"")),
                "the modifier must be listed in the global loot modifier registry");
    }

    @Test
    @DisplayName("recipe: the black upgrade is the saber's own crafting type")
    void upgradeRecipeType() throws Exception {
        JsonObject recipe = parse(DATA.resolve(Path.of("duality", "recipes", "secret_saber_black.json")));
        assertEquals("duality:saber_upgrade", recipe.getAsJsonPrimitive("type").getAsString());
    }

    // ---- Textures ----

    @Test
    @DisplayName("textures: both variants are readable 128x128 PNGs")
    void textureDimensions() throws Exception {
        for (String name : new String[]{"secret_saber.png", "secret_saber_black.png"}) {
            BufferedImage image = ImageIO.read(ASSETS.resolve(Path.of("textures", "entity", name)).toFile());
            assertNotNull(image, name + " must be a readable PNG");
            assertEquals(128, image.getWidth(), name + " width");
            assertEquals(128, image.getHeight(), name + " height");
        }
    }

    @Test
    @DisplayName("GREEN texture: the blade island reads as saturated green, never cyan")
    void greenTextureBlade() throws Exception {
        BufferedImage image = ImageIO.read(ASSETS.resolve(Path.of("textures", "entity", "secret_saber.png")).toFile());

        // Centre of the blade base segment's north island ([2,4] 20x26): u=12, v=17.
        int rgb = image.getRGB(12, 17);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        assertTrue(g >= 120, "blade body must be strongly green, got g=" + g);
        assertTrue(g > r, "green dominates red");
        assertTrue(g > b, "green dominates blue");
        assertTrue(g - b > 40, "not cyan/turquoise: green must lead blue by a wide margin (g=" + g + ", b=" + b + ")");
    }

    @Test
    @DisplayName("BLACK texture: the blade island reads near-black and neutral, never purple")
    void blackTextureBlade() throws Exception {
        BufferedImage image = ImageIO.read(ASSETS.resolve(Path.of("textures", "entity", "secret_saber_black.png")).toFile());

        int rgb = image.getRGB(12, 17);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        assertTrue(r < 90 && g < 90 && b < 90, "blade body is near-black (r=" + r + ", g=" + g + ", b=" + b + ")");
        assertTrue(b - r < 40, "no purple drift: blue must not lead red strongly (r=" + r + ", b=" + b + ")");
    }

    @Test
    @DisplayName("the two variants are distinct blades on an identical hilt")
    void variantsShareHiltButDifferOnBlade() throws Exception {
        BufferedImage green = ImageIO.read(ASSETS.resolve(Path.of("textures", "entity", "secret_saber.png")).toFile());
        BufferedImage black = ImageIO.read(ASSETS.resolve(Path.of("textures", "entity", "secret_saber_black.png")).toFile());

        // Same pixel of the grip's north island ([2,102] 12x20): u=8, v=112 — the hilt is shared.
        int greenHilt = green.getRGB(8, 112);
        int blackHilt = black.getRGB(8, 112);
        int hiltDelta = Math.abs(((greenHilt >> 16) & 0xFF) - ((blackHilt >> 16) & 0xFF))
                + Math.abs(((greenHilt >> 8) & 0xFF) - ((blackHilt >> 8) & 0xFF))
                + Math.abs((greenHilt & 0xFF) - (blackHilt & 0xFF));
        assertTrue(hiltDelta <= 24, "hilt finish is the same object in both variants (delta=" + hiltDelta + ")");

        // The blade island differs — the variants are different weapons to the eye.
        int greenBlade = green.getRGB(12, 17);
        int blackBlade = black.getRGB(12, 17);
        int bladeDelta = Math.abs(((greenBlade >> 16) & 0xFF) - ((blackBlade >> 16) & 0xFF))
                + Math.abs(((greenBlade >> 8) & 0xFF) - ((blackBlade >> 8) & 0xFF))
                + Math.abs((greenBlade & 0xFF) - (blackBlade & 0xFF));
        assertTrue(bladeDelta > 150, "blade energy must differ visibly between variants (delta=" + bladeDelta + ")");
    }
}
