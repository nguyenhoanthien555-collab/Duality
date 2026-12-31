package com.ember.duality.eclipse;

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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Eclipse Blade v2.0.0 3D sculpted {@code poly_mesh} geometry, textures, item display
 * transforms, zero slash-clip policy, visual state mapping, and burst VFX renderer contract.
 */
class EclipseBladeAssetsAndStateTest {

    private static final Path RES = Path.of("src", "main", "resources", "assets");
    private static final Path ECLIPSE_ASSETS = RES.resolve("duality_eclipse");

    private static final List<String> EXPECTED_TEXTURES = List.of(
            "eclipse_v3_base.png", "eclipse_v3_base_emissive.png",
            "eclipse_v3_solar.png", "eclipse_v3_solar_emissive.png",
            "eclipse_v3_lunar.png", "eclipse_v3_lunar_emissive.png",
            "eclipse_v3_absolute.png", "eclipse_v3_absolute_emissive.png"
    );

    private static final List<String> EXPECTED_GEOS = List.of(
            "eclipse_blade.geo.json",
            "eclipse_blade_solar.geo.json",
            "eclipse_blade_lunar.geo.json",
            "eclipse_blade_absolute.geo.json"
    );

    private static final Set<String> BASE_LUNAR_BONES = Set.of(
            "HILT", "POMMEL_SHARD", "CROSSGUARD", "CORE_ORB",
            "BLADE", "HALO_SOLAR", "HALO_LUNAR", "SHARDS"
    );

    private static final Set<String> SOLAR_ABSOLUTE_BONES = Set.of(
            "HILT", "POMMEL_SHARD", "CROSSGUARD", "CORE_ORB",
            "BLADE", "RICASSO_FINS", "HALO_SOLAR", "HALO_LUNAR",
            "HALO_ARMILLARY", "SHARDS"
    );

    @Test
    @DisplayName("All 4 sculpted v3.0 poly_mesh geo JSONs carry articulated bones, zero cubes, zero nulls, zero rest rotations")
    void geoJsonSatisfiesPolyMeshContract() throws IOException {
        for (String geoFile : EXPECTED_GEOS) {
            Path geoPath = ECLIPSE_ASSETS.resolve(Path.of("geo", "entity", geoFile));
            assertTrue(Files.isRegularFile(geoPath), "Missing " + geoPath);

            String raw = Files.readString(geoPath, StandardCharsets.UTF_8);
            assertFalse(raw.contains(":null"), geoFile + " must not emit explicit JSON null members");

            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            assertEquals("1.12.0", root.get("format_version").getAsString(), geoFile);

            JsonArray bones = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                    .getAsJsonArray("bones");

            Set<String> expectedBones = (geoFile.contains("solar") || geoFile.contains("absolute"))
                    ? SOLAR_ABSOLUTE_BONES
                    : BASE_LUNAR_BONES;
            assertEquals(expectedBones.size(), bones.size(), geoFile + " bone count");

            Set<String> names = new java.util.HashSet<>();
            int totalTris = 0;
            for (JsonElement el : bones) {
                JsonObject bone = el.getAsJsonObject();
                String name = bone.get("name").getAsString();
                names.add(name);
                assertFalse(bone.has("cubes"), geoFile + " bone " + name + " must not use Bedrock cubes");
                assertFalse(bone.has("rotation"), geoFile + " bone " + name + " must have zero rest rotation");

                JsonObject pm = bone.getAsJsonObject("poly_mesh");
                assertNotNull(pm, geoFile + " bone " + name + " is missing poly_mesh");
                int posCount = pm.getAsJsonArray("positions").size() / 3;
                int normCount = pm.getAsJsonArray("normals").size() / 3;
                int uvCount = pm.getAsJsonArray("uvs").size() / 2;
                JsonArray polys = pm.getAsJsonArray("polys");
                assertTrue(polys.size() > 0, geoFile + " bone " + name + " has zero triangles");
                totalTris += polys.size();

                for (JsonElement triEl : polys) {
                    JsonArray tri = triEl.getAsJsonArray();
                    assertEquals(3, tri.size(), "All polys must be triangles");
                    for (int j = 0; j < 3; j++) {
                        JsonArray idx = tri.get(j).getAsJsonArray();
                        assertEquals(3, idx.size());
                        assertTrue(idx.get(0).getAsInt() >= 0 && idx.get(0).getAsInt() < posCount);
                        assertTrue(idx.get(1).getAsInt() >= 0 && idx.get(1).getAsInt() < normCount);
                        assertTrue(idx.get(2).getAsInt() >= 0 && idx.get(2).getAsInt() < uvCount);
                    }
                }
            }
            assertEquals(expectedBones, names, geoFile + " bone set");
            assertTrue(totalTris >= 2000, geoFile + " expected >=2000 tris, got " + totalTris);
        }
    }

    @Test
    @DisplayName("Animation JSON defines all 4 articulated Eclipse Blade v3.0 clips")
    void animationJsonDefinesArticulatedClips() throws IOException {
        Path animPath = ECLIPSE_ASSETS.resolve(Path.of("animations", "entity", "eclipse_blade.animation.json"));
        JsonObject anim = JsonParser.parseString(Files.readString(animPath, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject animations = anim.getAsJsonObject("animations");
        assertEquals(Set.of("idle", "stance_switch", "heavy_cleave", "judgment_slam"),
                animations.keySet(), "Expected all 4 articulated clips");
    }

    @Test
    @DisplayName("All 8 Eclipse Blade v3.0 diffuse + emissive textures are valid 512x512 RGBA PNGs")
    void allTexturesAre512Rgba() throws IOException {
        for (String name : EXPECTED_TEXTURES) {
            Path p = ECLIPSE_ASSETS.resolve(Path.of("textures", "entity", name));
            assertTrue(Files.isRegularFile(p), "Missing texture " + p);
            try (InputStream in = Files.newInputStream(p)) {
                BufferedImage img = ImageIO.read(in);
                assertNotNull(img, "Unreadable PNG: " + name);
                assertEquals(512, img.getWidth(), name + " width");
                assertEquals(512, img.getHeight(), name + " height");
                assertTrue(img.getColorModel().hasAlpha(), name + " must carry an alpha channel");
            }
        }
    }

    @Test
    @DisplayName("Item display transforms match vanilla handheld sword orientation (1P -90/+90 -20/+20, 3P -90/+90 +10/-10) and center GUI at -45 deg")
    void itemDisplayTransformsAreValid() throws IOException {
        for (Path modelPath : List.of(
                ECLIPSE_ASSETS.resolve(Path.of("models", "item", "eclipse_blade.json")),
                RES.resolve(Path.of("duality", "models", "item", "eclipse_blade.json")))) {
            JsonObject model = JsonParser.parseString(Files.readString(modelPath, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("builtin/entity", model.get("parent").getAsString(), modelPath.toString());

            JsonObject display = model.getAsJsonObject("display");
            assertEquals(-90.0, display.getAsJsonObject("firstperson_righthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            assertEquals(-20.0, display.getAsJsonObject("firstperson_righthand").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
            assertEquals(90.0, display.getAsJsonObject("firstperson_lefthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            assertEquals(20.0, display.getAsJsonObject("firstperson_lefthand").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
            assertEquals(-90.0, display.getAsJsonObject("thirdperson_righthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            assertEquals(10.0, display.getAsJsonObject("thirdperson_righthand").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
            assertEquals(90.0, display.getAsJsonObject("thirdperson_lefthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            assertEquals(-10.0, display.getAsJsonObject("thirdperson_lefthand").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
            assertEquals(-45.0, display.getAsJsonObject("gui").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
            assertEquals(-45.0, display.getAsJsonObject("fixed").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
        }
    }

    @Test
    @DisplayName("EclipseVisualState maps ordinals and burst profiles accurately")
    void visualStateMappingIsAccurate() {
        assertEquals(EclipseVisualState.SOLAR, EclipseVisualState.fromOrdinal(0));
        assertEquals(EclipseVisualState.LUNAR, EclipseVisualState.fromOrdinal(1));
        assertEquals(EclipseVisualState.BALANCED, EclipseVisualState.fromOrdinal(2));
        assertEquals(EclipseVisualState.BALANCED, EclipseVisualState.fromOrdinal(99));
        assertEquals(EclipseVisualState.BALANCED, EclipseVisualState.fromOrdinal(-1));

        assertEquals(EclipseVisualState.BALANCED, EclipseVisualState.fromBurstProfile(true, 1.0f));
        assertEquals(EclipseVisualState.SOLAR, EclipseVisualState.fromBurstProfile(false, 0.8f));
        assertEquals(EclipseVisualState.SOLAR, EclipseVisualState.fromBurstProfile(false, 0.6f));
        assertEquals(EclipseVisualState.LUNAR, EclipseVisualState.fromBurstProfile(false, 0.4f));
        assertEquals(EclipseVisualState.LUNAR, EclipseVisualState.fromBurstProfile(false, 0.0f));
        assertEquals(EclipseVisualState.BALANCED, EclipseVisualState.fromBurstProfile(false, 0.5f));
    }

    @Test
    @DisplayName("Renderer uses zero Sampler2 uniforms, caps VFX at 16, and exposes clear()")
    void renderTypesAndVfxRespectContract() throws IOException {
        String rtSrc = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "eclipse", "client", "EclipseBladeRenderTypes.java"), StandardCharsets.UTF_8);
        assertTrue(rtSrc.contains("NO_LIGHTMAP"), "RenderTypes must set NO_LIGHTMAP (zero Sampler2 warnings)");
        assertTrue(rtSrc.contains("SRC_ALPHA, GlStateManager.DestFactor.ONE"), "Additive alpha must use SRC_ALPHA, ONE");
        assertTrue(rtSrc.contains("VFX_DARK_CORE"), "Must define dark obsidian core RenderType");

        String vfxSrc = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "eclipse", "client", "EclipseBurstVfxRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfxSrc.contains("public static final int MAX_ACTIVE = 16;"), "MAX_ACTIVE must be 16");
        assertTrue(vfxSrc.contains("public static void clear()"), "Must expose clear() for RendererManager");
        assertTrue(vfxSrc.contains("AFTER_ENTITIES"), "Must render in AFTER_ENTITIES stage (before translucent water/glass/clouds)");

        String itemSrc = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "item", "EclipseBladeItem.java"), StandardCharsets.UTF_8);
        assertTrue(itemSrc.contains("implements GeoItem"), "EclipseBladeItem must implement GeoItem");
        assertTrue(itemSrc.contains("EclipseBladeItemRenderer"), "initializeClient must wire EclipseBladeItemRenderer");
        assertTrue(itemSrc.contains("DualityDamageTypes.through(e, physSource, physPart)"),
                "Burst must bypass hurtTime via DualityDamageTypes.through so combos deal full damage safely");
        assertTrue(itemSrc.contains("new EclipseBurstVfxPacket("), "Burst must send EclipseBurstVfxPacket");
    }
}
