package com.ember.duality;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class ColossusTextureGenerator {

    @Test
    public void generateColossusTexture() throws IOException {
        int w = 16;
        int frames = 4;
        int h = w * frames; // 16x64
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        Color borderDark = new Color(0x1F, 0x24, 0x2E, 255);
        Color titanPlate = new Color(0x45, 0x4E, 0x61, 255);
        Color titanHighlight = new Color(0x7D, 0x8A, 0xA5, 255);
        Color goldTrim = new Color(0xC8, 0x96, 0x3E, 255);

        // Core colors for 4 animation frames (pulsating resonance)
        Color[][] corePalettes = {
            { new Color(0x66, 0xFF, 0xCC, 255), new Color(0x00, 0x88, 0x55, 255), new Color(0x00, 0xE5, 0x99, 255) },
            { new Color(0x88, 0xFF, 0xDD, 255), new Color(0x00, 0xAA, 0x66, 255), new Color(0x22, 0xFF, 0xAA, 255) },
            { new Color(0xAA, 0xFF, 0xEE, 255), new Color(0x00, 0xCC, 0x77, 255), new Color(0x44, 0xFF, 0xCC, 255) },
            { new Color(0x88, 0xFF, 0xDD, 255), new Color(0x00, 0xAA, 0x66, 255), new Color(0x22, 0xFF, 0xAA, 255) }
        };

        int[][] map = {
            {0,0,0,0,1,1,1,1,1,1,1,1,0,0,0,0},
            {0,0,1,1,3,4,4,4,4,4,4,3,1,1,0,0},
            {0,1,3,4,2,2,2,2,2,2,2,2,4,3,1,0},
            {0,1,4,2,2,3,3,3,3,3,3,2,2,4,1,0},
            {1,3,2,2,3,4,4,4,4,4,4,3,2,2,3,1},
            {1,4,2,3,4,6,6,6,6,6,6,4,3,2,4,1},
            {1,4,2,3,4,6,7,7,7,7,6,4,3,2,4,1},
            {1,4,2,3,4,6,7,5,5,7,6,4,3,2,4,1},
            {1,4,2,3,4,6,7,5,5,7,6,4,3,2,4,1},
            {1,4,2,3,4,6,7,7,7,7,6,4,3,2,4,1},
            {1,3,2,2,3,4,6,6,6,6,4,3,2,2,3,1},
            {0,1,4,2,2,3,4,4,4,4,3,2,2,4,1,0},
            {0,1,3,4,2,2,3,3,3,3,2,2,4,3,1,0},
            {0,0,1,1,3,4,2,2,2,2,4,3,1,1,0,0},
            {0,0,0,0,1,1,3,4,4,3,1,1,0,0,0,0},
            {0,0,0,0,0,0,1,1,1,1,0,0,0,0,0,0}
        };

        for (int f = 0; f < frames; f++) {
            Color heartGlow = corePalettes[f][0];
            Color heartDeep = corePalettes[f][1];
            Color heartCore = corePalettes[f][2];

            Color[] palette = {
                new Color(0,0,0,0), // 0: transparent
                borderDark,         // 1: dark outline
                titanPlate,         // 2: dark titanium plate
                titanHighlight,     // 3: titan highlight
                goldTrim,           // 4: gold / bronze trim
                heartGlow,          // 5: inner pulsating heart glow
                heartDeep,          // 6: deep emerald containment
                heartCore           // 7: bright core
            };

            int yOffset = f * 16;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int p = map[y][x];
                    img.setRGB(x, yOffset + y, palette[p].getRGB());
                }
            }
        }

        File out = new File("build/visual-preview/assets/duality/textures/item/colossus.png");
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);

        assertTrue(out.exists() && out.length() > 0);
    }
}
