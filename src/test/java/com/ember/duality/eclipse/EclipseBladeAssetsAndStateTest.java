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
            "eclipse_hilt_solar.png", "eclipse_hilt_lunar.png", "eclipse_hilt_balanced.png",
            "eclipse_blade_solar.png", "eclipse_blade_lunar.png", "eclipse_blade_balanced.png",
            "eclipse_aura_solar.png", "eclipse_aura_lunar.png", "eclipse_aura_balanced.png",
            "eclipse_crown_solar.png", "eclipse_crown_lunar.png", "eclipse_crown.png"
    );

    @Test
    @DisplayName("Sculpted poly_mesh geo JSON has 4 static bones, zero cubes, zero nulls, zero rest rotations")
    void geoJsonSatisfiesPolyMeshContract() throws IOException {
        Path geoPath = ECLIPSE_ASSETS.resolve(Path.of("geo", "entity", "eclipse_blade.geo.json"));
        assertTrue(Files.isRegularFile(geoPath), "Missing " + geoPath);

        String raw = Files.readString(geoPath, StandardCharsets.UTF_8);
        assertFalse(raw.contains(":null"), "Geo JSON must not emit explicit JSON null members");

        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        assertEquals("1.12.0", root.get("format_version").getAsString());

        JsonArray bones = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                .getAsJsonArray("bones");
        assertEquals(4, bones.size(), "Expected HILT, BLADE_CORE, BLADE_AURA, CROWN_RING");

        Set<String> names = new java.util.HashSet<>();
        int totalTris = 0;
        for (JsonElement el : bones) {
            JsonObject bone = el.getAsJsonObject();
            String name = bone.get("name").getAsString();
            names.add(name);
            assertFalse(bone.has("cubes"), "Bone " + name + " must not use Bedrock cubes");
            assertFalse(bone.has("rotation"), "Bone " + name + " must have zero rest rotation");

            JsonObject pm = bone.getAsJsonObject("poly_mesh");
            assertNotNull(pm, "Bone " + name + " is missing poly_mesh");
            int posCount = pm.getAsJsonArray("positions").size() / 3;
            int normCount = pm.getAsJsonArray("normals").size() / 3;
            int uvCount = pm.getAsJsonArray("uvs").size() / 2;
            JsonArray polys = pm.getAsJsonArray("polys");
            assertTrue(polys.size() > 0, "Bone " + name + " has zero triangles");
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
        assertEquals(Set.of("HILT", "BLADE_CORE", "BLADE_AURA", "CROWN_RING"), names);
        assertTrue(totalTris >= 1500, "Expected rich sculpted mesh (>=1500 tris), got " + totalTris);
    }

    @Test
    @DisplayName("Animation JSON is empty (zero sword-mesh slash clips)")
    void animationJsonHasZeroSlashClips() throws IOException {
        Path animPath = ECLIPSE_ASSETS.resolve(Path.of("animations", "entity", "eclipse_blade.animation.json"));
        JsonObject anim = JsonParser.parseString(Files.readString(animPath, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(0, anim.getAsJsonObject("animations").size(),
                "Eclipse Blade must ship zero sword-mesh slash clips");
    }

    @Test
    @DisplayName("All 12 dual-layer Solar/Lunar/Balanced/Crown textures are valid 256x256 RGBA PNGs")
    void allTexturesAre256Rgba() throws IOException {
        for (String name : EXPECTED_TEXTURES) {
            Path p = ECLIPSE_ASSETS.resolve(Path.of("textures", "entity", name));
            assertTrue(Files.isRegularFile(p), "Missing texture " + p);
            try (InputStream in = Files.newInputStream(p)) {
                BufferedImage img = ImageIO.read(in);
                assertNotNull(img, "Unreadable PNG: " + name);
                assertEquals(256, img.getWidth(), name + " width");
                assertEquals(256, img.getHeight(), name + " height");
                assertTrue(img.getColorModel().hasAlpha(), name + " must carry an alpha channel");
            }
        }
    }

    @Test
    @DisplayName("Item display transforms orient cutting edge forward (1P +72/-72 tilted for duality, 3P +90/-90) and center GUI at -45 deg")
    void itemDisplayTransformsAreValid() throws IOException {
        for (Path modelPath : List.of(
                ECLIPSE_ASSETS.resolve(Path.of("models", "item", "eclipse_blade.json")),
                RES.resolve(Path.of("duality", "models", "item", "eclipse_blade.json")))) {
            JsonObject model = JsonParser.parseString(Files.readString(modelPath, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("builtin/entity", model.get("parent").getAsString(), modelPath.toString());

            JsonObject display = model.getAsJsonObject("display");
            assertEquals(72.0, display.getAsJsonObject("firstperson_righthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            // Blades pre-negate rotY/rotZ so ItemTransform.apply(true) keeps cutting edge pointing forward (-Z).
            assertEquals(-72.0, display.getAsJsonObject("firstperson_lefthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            assertEquals(90.0, display.getAsJsonObject("thirdperson_righthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
            assertEquals(-90.0, display.getAsJsonObject("thirdperson_lefthand").getAsJsonArray("rotation").get(1).getAsDouble(), 1e-6);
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
        assertTrue(vfxSrc.contains("AFTER_PARTICLES"), "Must render in AFTER_PARTICLES stage");

        String itemSrc = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "item", "EclipseBladeItem.java"), StandardCharsets.UTF_8);
        assertTrue(itemSrc.contains("implements GeoItem"), "EclipseBladeItem must implement GeoItem");
        assertTrue(itemSrc.contains("EclipseBladeItemRenderer"), "initializeClient must wire EclipseBladeItemRenderer");
        assertTrue(itemSrc.contains("DualityDamageTypes.through(e, physSource, physPart)"),
                "Burst must bypass hurtTime via DualityDamageTypes.through so combos deal full damage safely");
        assertTrue(itemSrc.contains("new EclipseBurstVfxPacket("), "Burst must send EclipseBurstVfxPacket");
    }
}
