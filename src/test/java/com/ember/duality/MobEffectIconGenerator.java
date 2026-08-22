package com.ember.duality;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class MobEffectIconGenerator {

    @Test
    public void generateMobEffectIcons() throws IOException {
        File dir = new File("build/visual-preview/assets/duality/textures/mob_effect");
        if (!dir.exists()) {
            dir.mkdirs();
        }

        Map<String, Color> colors = Map.of(
                "fire", new Color(255, 69, 0),
                "water", new Color(30, 144, 255),
                "lightning", new Color(255, 215, 0),
                "ice", new Color(0, 255, 255),
                "earth", new Color(139, 69, 19),
                "wind", new Color(152, 251, 152),
                "nature", new Color(34, 139, 34),
                "light", new Color(255, 250, 205),
                "darkness", new Color(75, 0, 130)
        );

        for (Map.Entry<String, Color> entry : colors.entrySet()) {
            String name = entry.getKey();
            Color c = entry.getValue();

            BufferedImage image = new BufferedImage(18, 18, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Dark outer border
            g.setColor(new Color(20, 20, 20, 200));
            g.fillOval(1, 1, 16, 16);

            // Elemental colored core
            g.setColor(c);
            g.fillOval(3, 3, 12, 12);

            // Inner subtle highlight
            g.setColor(new Color(255, 255, 255, 180));
            g.fillOval(5, 5, 4, 4);

            g.dispose();

            File file = new File(dir, name + ".png");
            ImageIO.write(image, "png", file);
            assertTrue(file.exists() && file.length() > 0, "Icon file must exist: " + name);
        }
    }
}
