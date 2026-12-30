package com.ember.duality.trident;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * v3.2.0 contract suite for the redesigned hand-shaded 512x512 Primordial Trident entity atlases.
 * Verifies coverage across all 9 registered Aspects, full opacity, non-void upper UV band,
 * rich luminance/color contrast, and pairwise distinct elemental palettes.
 */
@DisplayName("Primordial Trident per-Aspect texture family (v3.2.0)")
class TridentAspectTextureFamilyTest {

    private static final Path TEXTURES = Path.of("src", "main", "resources", "assets", "duality",
            "textures", "entity");

    private static final List<String> ASPECTS = List.of(
            "water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind");

    private static final Map<String, int[]> PIXEL_CACHE = new HashMap<>();

    @Test
    @DisplayName("(wiring) the texture family covers exactly the nine registered Aspects")
    void paletteCoversExactlyTheRegisteredAspects() {
        List<String> registered = new ArrayList<>();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            registered.add(aspect.id().getPath());
        }
        assertEquals(registered, ASPECTS);
    }

    @Test
    @DisplayName("(format) master and all 9 Aspects are opaque 512x512 atlases with painted upper UV band")
    void allAtlasesAreOpaqueAndPaintedInUpperHalf() throws IOException {
        List<String> names = new ArrayList<>();
        names.add("primordial_trident.png");
        for (String aspect : ASPECTS) {
            names.add("primordial_trident_" + aspect + ".png");
        }
        for (String name : names) {
            Path path = TEXTURES.resolve(name);
            assertTrue(Files.isRegularFile(path), "missing " + path);
            BufferedImage img;
            try (InputStream in = Files.newInputStream(path)) {
                img = ImageIO.read(in);
            }
            assertNotNull(img, name + " is not readable");
            assertEquals(512, img.getWidth(), name);
            assertEquals(512, img.getHeight(), name);

            int nonOpaque = 0;
            int voidInUpper = 0;
            double lumSum = 0.0;
            double lumSqSum = 0.0;
            int upperCount = 512 * 256;
            for (int y = 0; y < 512; y++) {
                for (int x = 0; x < 512; x++) {
                    int argb = img.getRGB(x, y);
                    if ((argb >>> 24) != 0xFF) nonOpaque++;
                    if (y < 256) {
                        int rgb = argb & 0xFFFFFF;
                        if (rgb == 0) voidInUpper++;
                        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                        double lum = (0.299 * r + 0.587 * g + 0.114 * b);
                        lumSum += lum;
                        lumSqSum += lum * lum;
                    }
                }
            }
            double mean = lumSum / upperCount;
            double std = Math.sqrt(Math.max(0.0, lumSqSum / upperCount - mean * mean));
            assertEquals(0, nonOpaque, name + " must be fully opaque");
            assertEquals(0, voidInUpper, name + " upper UV half (v=0..255) must not contain void black");
            assertTrue(std >= 25.0, name + " lacks metallic shading contrast (stddev=" + std + ")");
        }
    }

    @Test
    @DisplayName("(identity) all 9 elemental atlases have pairwise distinct mean RGB palettes")
    void aspectAtlasesArePairwiseDistinct() throws IOException {
        Map<String, double[]> means = new HashMap<>();
        for (String aspect : ASPECTS) {
            int[] px = pixels("primordial_trident_" + aspect + ".png");
            double rs = 0, gs = 0, bs = 0;
            int n = 512 * 256;
            for (int i = 0; i < n; i++) {
                int c = px[i];
                rs += (c >> 16) & 0xFF;
                gs += (c >> 8) & 0xFF;
                bs += c & 0xFF;
            }
            means.put(aspect, new double[]{rs / n, gs / n, bs / n});
        }
        double closest = Double.MAX_VALUE;
        String pair = "";
        for (int i = 0; i < ASPECTS.size(); i++) {
            for (int j = i + 1; j < ASPECTS.size(); j++) {
                String a = ASPECTS.get(i), b = ASPECTS.get(j);
                double[] ma = means.get(a), mb = means.get(b);
                double dist = Math.sqrt(
                        (ma[0] - mb[0]) * (ma[0] - mb[0])
                        + (ma[1] - mb[1]) * (ma[1] - mb[1])
                        + (ma[2] - mb[2]) * (ma[2] - mb[2]));
                if (dist < closest) {
                    closest = dist;
                    pair = a + "/" + b;
                }
            }
        }
        assertTrue(closest >= 18.0,
                "closest elemental atlas pair (" + pair + ") mean RGB distance too low: " + closest);
    }

    private static int[] pixels(String name) throws IOException {
        int[] cached = PIXEL_CACHE.get(name);
        if (cached != null) return cached;
        Path path = TEXTURES.resolve(name);
        try (InputStream in = Files.newInputStream(path)) {
            BufferedImage image = ImageIO.read(in);
            assertNotNull(image, path + " is not a readable PNG");
            int[] colours = new int[image.getWidth() * image.getHeight()];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    colours[y * image.getWidth() + x] = image.getRGB(x, y) & 0xFFFFFF;
                }
            }
            PIXEL_CACHE.put(name, colours);
            return colours;
        }
    }
}
