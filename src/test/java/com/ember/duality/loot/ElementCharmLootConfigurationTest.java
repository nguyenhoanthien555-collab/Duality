package com.ember.duality.loot;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementCharmLootConfigurationTest {

    @Test
    void keepsCharmInjectionAtTheReducedCentralRate() throws IOException {
        try (var stream = getClass().getClassLoader()
                .getResourceAsStream("data/duality/loot_modifiers/element_charms_structure_chests.json")) {
            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(json.contains("\"chance\": 0.01"));
        }
    }
}
