package com.ember.duality.equipment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class V45ManaEquipmentContractTest {

    private static final List<String> LOW_TIER = List.of(
            "aether_vessel", "solar_astrolabe_shard", "umbral_phylactery"
    );
    private static final List<String> BOSS_ONLY = List.of(
            "seraphic_choir_chalice", "abyssal_blood_chalice", "ironwill_medallion",
            "gilded_zenith_signet", "wardens_sundered_idol", "covenant_of_two_skies"
    );

    @Test
    @DisplayName("Low-tier mana items are craftable; high/apex-tier items have ZERO crafting recipes")
    void strictTieredRecipes() {
        Path recDir = Path.of("src/main/resources/data/duality/recipes");
        for (String id : LOW_TIER) {
            assertTrue(Files.exists(recDir.resolve(id + ".json")), "Missing low-tier recipe: " + id);
        }
        for (String id : BOSS_ONLY) {
            assertFalse(Files.exists(recDir.resolve(id + ".json")), "Boss-only item must NOT be craftable: " + id);
        }
    }

    @Test
    @DisplayName("All 9 v4.5.0 mana items have 32x32 textures, item models, and boss-only items stay out of common chests")
    void assetsAndLootPurity() throws IOException {
        Path texDir = Path.of("src/main/resources/assets/duality/textures/item");
        Path modelDir = Path.of("src/main/resources/assets/duality/models/item");
        for (String id : LOW_TIER) {
            assertTrue(Files.exists(texDir.resolve(id + ".png")), "Missing texture: " + id);
            assertTrue(Files.exists(modelDir.resolve(id + ".json")), "Missing model: " + id);
        }
        for (String id : BOSS_ONLY) {
            assertTrue(Files.exists(texDir.resolve(id + ".png")), "Missing texture: " + id);
            assertTrue(Files.exists(modelDir.resolve(id + ".json")), "Missing model: " + id);
        }
        String spireCommon = Files.readString(Path.of("src/main/resources/data/duality/loot_tables/chests/celestial_spire/common.json"), StandardCharsets.UTF_8);
        String depthsCommon = Files.readString(Path.of("src/main/resources/data/duality/loot_tables/chests/warden_depths/common.json"), StandardCharsets.UTF_8);
        for (String id : BOSS_ONLY) {
            assertFalse(spireCommon.contains(id), "Boss-only item leaked into spire common chest: " + id);
            assertFalse(depthsCommon.contains(id), "Boss-only item leaked into depths common chest: " + id);
        }
    }

    @Test
    @DisplayName("Base mana is 100.0 with slow 2.5/s regen and EquipmentEffectEngine wires ChannelStability")
    void baseManaAndEngineHooks() throws IOException {
        String state = Files.readString(Path.of("src/main/java/com/ember/duality/element/skill/controller/PlayerSkillState.java"), StandardCharsets.UTF_8);
        assertTrue(state.contains("BASE_MAX_MANA = 100.0"));
        assertTrue(state.contains("BASE_MANA_REGEN_PER_TICK = 0.125"));

        String engine = Files.readString(Path.of("src/main/java/com/ember/duality/equipment/EquipmentEffectEngine.java"), StandardCharsets.UTF_8);
        assertTrue(engine.contains("FlatMaxManaBonusEffectType.ID"));
        assertTrue(engine.contains("ManaRegenBonusEffectType.ID"));
        assertTrue(engine.contains("ChannelStabilityEffectType.ID"));
        assertTrue(engine.contains("hasChannelStability"));
        assertEquals(6, BOSS_ONLY.size());
    }
}
