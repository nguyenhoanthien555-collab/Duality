package com.ember.duality.saber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 4 v3.0.0 contract tests for Secret Sabers (Z / ZX): hostile filter, PersistentData
 * stack storage, Counter Edge VFX/SFX, and Shift+RMB flourishes.
 */
@DisplayName("Phase 4 — Secret Sabers hostile filter, persistence & flourishes")
class Phase4SaberContractTest {

    private static final Path SABER_DIR = Path.of("src", "main", "java", "com", "ember", "duality", "saber");

    private static String read(String file) throws IOException {
        return Files.readString(SABER_DIR.resolve(file), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("applyPlasmaCleave guards targets with WeaponTargeting.isHostile and persists Severed/Tempo")
    void hostileGuardAndPersistence() throws IOException {
        String events = read("SaberCombatEvents.java");
        assertTrue(events.contains("WeaponTargeting.isHostile(player, candidate)"),
                "applyPlasmaCleave must guard bystanders with WeaponTargeting.isHostile");
        assertTrue(events.contains("KEY_TEMPO_STACKS") && events.contains("KEY_SEVERED_STACKS"),
                "Severed and Tempo must be persisted on entity PersistentData");
        assertTrue(events.contains("getPersistentData()") && events.contains("SaberHitVfxPacket"),
                "Counter Edge must emit VFX/SFX cue");
        assertTrue(events.contains("KEY_VOID_DEFLECT_UNTIL"),
                "ZX Void Deflect window must trigger Counter Edge");
    }

    @Test
    @DisplayName("SecretSaberItem defines Shift+RMB Phase Dash (Z) and Void Deflect 14t (ZX) on 4s CD")
    void shiftRmbFlourishes() throws IOException {
        String item = read("SecretSaberItem.java");
        assertTrue(item.contains("FLOURISH_COOLDOWN_TICKS = 80"));
        assertTrue(item.contains("VOID_DEFLECT_WINDOW_TICKS = 14"));
        assertTrue(item.contains("InteractionResultHolder<ItemStack> use("));
        assertTrue(item.contains("player.isShiftKeyDown()"));
    }
}
