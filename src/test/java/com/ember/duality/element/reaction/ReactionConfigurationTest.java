package com.ember.duality.element.reaction;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactionConfigurationTest {

    @Test
    void preservesRepresentativeElementPairsIncludingWindFirestorm() throws IOException {
        assertReaction("steam", "duality:fire", "duality:water");
        assertReaction("frozen", "duality:water", "duality:ice");
        assertReaction("electro_charged", "duality:water", "duality:lightning");
        assertReaction("firestorm", "duality:fire", "duality:wind");
    }

    private static void assertReaction(String reaction, String primary, String secondary) throws IOException {
        String path = "data/duality/duality/reactions/" + reaction + ".json";
        try (var stream = ReactionConfigurationTest.class.getClassLoader().getResourceAsStream(path)) {
            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(json.contains("\"primaryElement\": \"" + primary + "\""));
            assertTrue(json.contains("\"secondaryElement\": \"" + secondary + "\""));
        }
    }
}
