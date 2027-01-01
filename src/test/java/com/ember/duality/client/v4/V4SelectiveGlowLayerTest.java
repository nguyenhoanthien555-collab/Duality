package com.ember.duality.client.v4;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the v4 selective glow pipeline against the GeckoLib AutoGlowingTexture base-texture
 * alpha-punching regression and ensures all in-scope glowmask textures stay clean RGBA.
 */
class V4SelectiveGlowLayerTest {

    private static final Path ENTITY_TEXTURES = Path.of("src/main/resources/assets/duality/textures/entity");

    private static final List<String> V4_ENTITIES = List.of(
            "dawn_seraph",
            "solar_pylon",
            "umbral_stalker",
            "solar_sentinel",
            "astral_acolyte",
            "elemental_wisp_fire",
            "elemental_wisp_water",
            "elemental_wisp_ice",
            "elemental_wisp_lightning",
            "elemental_wisp_earth",
            "elemental_wisp_nature",
            "elemental_wisp_wind",
            "equinox_staff_scythe"
    );

    @Test
    void allInScopeGlowmasksHaveCleanRgbaAndMatchingBaseDimensions() throws IOException {
        for (String name : V4_ENTITIES) {
            Path basePath = ENTITY_TEXTURES.resolve(name + ".png");
            Path glowPath = ENTITY_TEXTURES.resolve(name + "_glowmask.png");
            assertTrue(Files.exists(basePath), "Missing base texture: " + basePath);
            assertTrue(Files.exists(glowPath), "Missing glowmask texture: " + glowPath);

            BufferedImage base = ImageIO.read(basePath.toFile());
            BufferedImage glow = ImageIO.read(glowPath.toFile());
            assertNotNull(base, "Unreadable base texture: " + basePath);
            assertNotNull(glow, "Unreadable glowmask texture: " + glowPath);
            assertEquals(base.getWidth(), glow.getWidth(), name + " width mismatch");
            assertEquals(base.getHeight(), glow.getHeight(), name + " height mismatch");

            int dirtyTransparent = 0;
            int visibleGlowPixels = 0;
            for (int y = 0; y < glow.getHeight(); y++) {
                for (int x = 0; x < glow.getWidth(); x++) {
                    int argb = glow.getRGB(x, y);
                    int a = (argb >>> 24) & 0xFF;
                    int rgb = argb & 0x00FFFFFF;
                    if (a == 0 && rgb != 0) {
                        dirtyTransparent++;
                    } else if (a > 8 && rgb != 0) {
                        visibleGlowPixels++;
                    }
                }
            }
            assertEquals(0, dirtyTransparent,
                    name + "_glowmask.png has non-zero RGB in alpha==0 pixels");
            assertTrue(visibleGlowPixels > 0,
                    name + "_glowmask.png has no visible glowing pixels");
        }
    }

    @Test
    void selectiveGlowLayerUsesNonDestructiveEmissiveRenderType() throws IOException {
        Path source = Path.of("src/main/java/com/ember/duality/client/v4/V4SelectiveGlowLayer.java");
        String code = Files.readString(source);
        assertTrue(code.contains("entityTranslucentEmissive(toGlowmaskLocation(baseTex), false)"),
                "V4SelectiveGlowLayer must override getRenderType with entityTranslucentEmissive to avoid mutating base textures");
        assertFalse(code.contains("AutoGlowingTexture.getRenderType"),
                "V4SelectiveGlowLayer must not delegate to AutoGlowingTexture");
    }
}
