package com.ember.duality;

import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
public class CodexRegistryAndMemoryTest {

    @Test
    public void testCodexRegistryDefaults() {
        CodexRegistry.ensureDefaults();

        // Bestiary entries
        List<CodexRegistry.Definition> bestiary = CodexRegistry.getByCategory(CodexCategory.BESTIARY);
        assertFalse(bestiary.isEmpty(), "Bestiary should have default entries");
        assertTrue(CodexRegistry.isRegistered("minecraft:zombie"));
        assertTrue(CodexRegistry.isRegistered("minecraft:skeleton"));

        // Bosses entries
        List<CodexRegistry.Definition> bosses = CodexRegistry.getByCategory(CodexCategory.BOSSES);
        assertFalse(bosses.isEmpty(), "Bosses should have default entries");
        assertTrue(CodexRegistry.isRegistered("minecraft:warden"));
        assertTrue(CodexRegistry.isRegistered("minecraft:ender_dragon"));

        // Locations entries
        List<CodexRegistry.Definition> locations = CodexRegistry.getByCategory(CodexCategory.LOCATIONS);
        assertFalse(locations.isEmpty(), "Locations should have default entries");
        assertTrue(CodexRegistry.isRegistered("duality:ancient_city"));

        // Relics entries
        List<CodexRegistry.Definition> relics = CodexRegistry.getByCategory(CodexCategory.RELICS);
        assertFalse(relics.isEmpty(), "Relics category should have default registered entries");

        // Weapons entries — the two forgeable legendaries, the category the Codex screen's WEAPONS
        // tab renders and the Mastery section links to.
        List<CodexRegistry.Definition> weapons = CodexRegistry.getByCategory(CodexCategory.WEAPONS);
        assertFalse(weapons.isEmpty(), "Weapons category should have default registered entries");
        assertTrue(CodexRegistry.isRegistered("duality:eclipse_blade"),
                "The Eclipse Blade must have a codex entry; its pickup handler writes one");
        assertTrue(CodexRegistry.isRegistered("duality:aethernox_bow"),
                "The Aethernox Bow must have a codex entry; its pickup handler writes one");
        for (CodexRegistry.Definition weapon : weapons) {
            assertEquals(CodexCategory.WEAPONS, weapon.getCategory(),
                    "the WEAPONS category must own " + weapon.getEntryId());
        }
    }
}
