package com.ember.duality.wardendragon.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.ember.duality.wardendragon.client.mesh.WardenDragonG1ModelFactory;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class WardenDragonRendererModeTest {
    private static final Path CLIENT_EVENTS = Path.of("src/main/java/com/ember/duality/client/ModClientEvents.java");
    private static final Path ROLLBACK_GEO = Path.of("src/main/resources/assets/duality/geo/entity/warden_dragon.geo.json");

    @Test
    void parsesOnlyExplicitStartupModes() {
        assertEquals(WardenDragonRendererMode.WEIGHTED,
                WardenDragonRendererMode.parse(null));
        assertEquals(WardenDragonRendererMode.WEIGHTED,
                WardenDragonRendererMode.parse("weighted"));
        assertEquals(WardenDragonRendererMode.ROLLBACK,
                WardenDragonRendererMode.parse("rollback"));
        assertThrows(IllegalArgumentException.class,
                () -> WardenDragonRendererMode.parse("WEIGHTED"));
        assertThrows(IllegalArgumentException.class,
                () -> WardenDragonRendererMode.parse("fallback"));
    }

    @Test
    void rollbackModelBindsPinnedLegacyAssets() {
        WardenDragonRollbackModel model = new WardenDragonRollbackModel();

        assertEquals(ResourceLocation.fromNamespaceAndPath("duality",
                "geo/entity/warden_dragon.geo.json"),
                model.getModelResource(null));
        assertEquals(ResourceLocation.fromNamespaceAndPath("duality",
                "textures/entity/warden_dragon.png"),
                model.getTextureResource(null));
        assertEquals(ResourceLocation.fromNamespaceAndPath("duality",
                "animations/entity/warden_dragon.animation.json"),
                model.getAnimationResource(null));
    }

    @Test
    void rollbackContractStillContains111BonesAnd4998Cubes()
            throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(ROLLBACK_GEO,
                StandardCharsets.UTF_8)).getAsJsonObject();
        var bones = root.getAsJsonArray("minecraft:geometry").get(0)
                .getAsJsonObject().getAsJsonArray("bones");
        int cubes = 0;
        for (JsonElement element : bones) {
            JsonObject bone = element.getAsJsonObject();
            if (bone.has("cubes")) cubes += bone.getAsJsonArray("cubes").size();
        }
        assertEquals(111, bones.size());
        assertEquals(4_998, cubes);
    }

    @Test
    void clientRegistrationSelectsModeWithoutFallback() throws IOException {
        String source = Files.readString(CLIENT_EVENTS, StandardCharsets.UTF_8);

        assertTrue(source.contains("WardenDragonRendererMode.current()"));
        assertTrue(source.contains("mode == WardenDragonRendererMode.WEIGHTED"));
        assertTrue(source.contains("WardenDragonRenderer::new"));
        assertTrue(source.contains("WardenDragonRollbackRenderer::new"));
        assertTrue(source.contains("WardenDragonG1ModelFactory.NAMESPACE"));
        assertEquals("duality_warden_dragon",
                WardenDragonRendererMode.WEIGHTED.namespace());
        assertEquals(WardenDragonG1ModelFactory.NAMESPACE,
                WardenDragonRendererMode.WEIGHTED.namespace());
        assertEquals("duality", WardenDragonRendererMode.ROLLBACK.namespace());
        org.junit.jupiter.api.Assertions.assertFalse(source.contains("catch ("));
    }
}
