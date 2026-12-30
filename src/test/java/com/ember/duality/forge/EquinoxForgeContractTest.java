package com.ember.duality.forge;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquinoxForgeContractTest {

    @Test
    @DisplayName("Equinox Forge classes remain dedicated-server safe and preserve NBT on assembly")
    void forgeServerSafetyAndNbt() throws IOException {
        String block = Files.readString(Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeBlock.java"), StandardCharsets.UTF_8);
        String be = Files.readString(Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeBlockEntity.java"), StandardCharsets.UTF_8);
        String recipe = Files.readString(Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeRecipe.java"), StandardCharsets.UTF_8);

        assertFalse(block.contains("Minecraft.getInstance"), "EquinoxForgeBlock must never touch Minecraft.getInstance");
        assertFalse(be.contains("Minecraft.getInstance"), "EquinoxForgeBlockEntity must never touch Minecraft.getInstance");
        assertFalse(recipe.contains("Minecraft.getInstance"), "EquinoxForgeRecipe must never touch Minecraft.getInstance");
        assertTrue(recipe.contains("public boolean isSpecial() {\n        return false;"), "EquinoxForgeRecipe must be JEI-visible (isSpecial() == false)");
        assertTrue(recipe.contains("centerStack.getTag().copy()"), "Must preserve NBT tags across forge upgrades");
        assertTrue(be.contains("RITUAL_DURATION_TICKS = 70"), "Forge ritual duration must be 3.5 seconds (70t)");
    }

    @Test
    @DisplayName("EquinoxForgeVfxRenderer is thread-safe and bounded")
    void forgeVfxRendererThreadSafety() throws IOException {
        String vfx = Files.readString(Path.of("src/main/java/com/ember/duality/forge/client/EquinoxForgeVfxRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfx.contains("CopyOnWriteArrayList"), "VFX list must be thread-safe");
        assertTrue(vfx.contains("MAX_ACTIVE"), "VFX renderer must cap active effects");
        assertTrue(vfx.contains("public static void clear()"), "VFX renderer must expose clear()");
    }
}
