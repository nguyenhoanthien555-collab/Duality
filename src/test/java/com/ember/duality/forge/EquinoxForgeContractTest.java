package com.ember.duality.forge;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquinoxForgeContractTest {

    @Test
    @DisplayName("Equinox Forge classes remain dedicated-server safe, preserve NBT, and support stage/branch gating")
    void forgeServerSafetyAndNbt() throws IOException {
        String block = Files.readString(Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeBlock.java"), StandardCharsets.UTF_8);
        String be = Files.readString(Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeBlockEntity.java"), StandardCharsets.UTF_8);
        String recipe = Files.readString(Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeRecipe.java"), StandardCharsets.UTF_8);

        assertFalse(block.contains("Minecraft.getInstance"), "EquinoxForgeBlock must never touch Minecraft.getInstance");
        assertFalse(be.contains("Minecraft.getInstance"), "EquinoxForgeBlockEntity must never touch Minecraft.getInstance");
        assertFalse(recipe.contains("Minecraft.getInstance"), "EquinoxForgeRecipe must never touch Minecraft.getInstance");
        assertTrue(recipe.contains("public boolean isSpecial() {\n        return false;"), "EquinoxForgeRecipe must be JEI-visible (isSpecial() == false)");
        assertTrue(recipe.contains("centerStack.getTag().copy()"), "Must preserve NBT tags across forge upgrades");
        assertTrue(recipe.contains("requiredStage"), "Must support required_stage gating for Stage III upgrades");
        assertTrue(recipe.contains("requiredBranch"), "Must support required_branch gating for Solar/Lunar upgrades");
        assertTrue(be.contains("RITUAL_DURATION_TICKS = 70"), "Forge ritual duration must be 3.5 seconds (70t)");
        assertTrue(be.contains("implements BlockEntity") || be.contains("GeoBlockEntity"), "Forge BE must be animated GeoBlockEntity");
        assertTrue(block.contains("ENTITYBLOCK_ANIMATED"), "Forge Block must render sculpted GeoBlockEntity");
    }

    @Test
    @DisplayName("All 16 apex endgame recipes are exclusive to Equinox Forge")
    void exclusiveEndgameForgeRecipes() throws IOException {
        Path recDir = Path.of("src/main/resources/data/duality/recipes");
        long forgeCount;
        try (Stream<Path> s = Files.list(recDir)) {
            forgeCount = s.filter(p -> p.toString().endsWith(".json")).filter(p -> {
                try {
                    var obj = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
                    return obj.has("type") && "duality:equinox_forge".equals(obj.get("type").getAsString());
                } catch (Exception e) {
                    return false;
                }
            }).count();
        }
        assertEquals(16L, forgeCount, "Expected exactly 16 exclusive duality:equinox_forge recipes");
    }

    @Test
    @DisplayName("EquinoxForgeVfxRenderer and BlockEntityRenderer are thread-safe and textured")
    void forgeVfxRendererThreadSafety() throws IOException {
        String vfx = Files.readString(Path.of("src/main/java/com/ember/duality/forge/client/EquinoxForgeVfxRenderer.java"), StandardCharsets.UTF_8);
        String ber = Files.readString(Path.of("src/main/java/com/ember/duality/forge/client/EquinoxForgeBlockEntityRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfx.contains("CopyOnWriteArrayList"), "VFX list must be thread-safe");
        assertTrue(vfx.contains("MAX_ACTIVE"), "VFX renderer must cap active effects");
        assertTrue(vfx.contains("public static void clear()"), "VFX renderer must expose clear()");
        assertTrue(vfx.contains("getPositionTexColorShader"), "VFX renderer must use textured blur:true shaders");
        assertTrue(ber.contains("GeoBlockRenderer"), "BER must extend GeoBlockRenderer");
        assertTrue(ber.contains("AutoGlowingGeoLayer"), "BER must mount selective glow layer");
    }
}
