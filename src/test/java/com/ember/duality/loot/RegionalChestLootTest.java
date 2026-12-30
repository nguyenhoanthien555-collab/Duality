package com.ember.duality.loot;

import com.ember.duality.loot.AddRegionalChestLootModifier.Region;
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

class RegionalChestLootTest {

    private static String source() throws IOException {
        return Files.readString(
                Path.of("src/main/java/com/ember/duality/loot/AddRegionalChestLootModifier.java"),
                StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("classifyRegion maps vanilla, Duality, and modded chest paths accurately")
    void classifiesChestRegions() {
        assertEquals(Region.END_DEEP, AddRegionalChestLootModifier.classifyRegion("chests/ancient_city"));
        assertEquals(Region.END_DEEP, AddRegionalChestLootModifier.classifyRegion("chests/end_city_treasure"));
        assertEquals(Region.END_DEEP, AddRegionalChestLootModifier.classifyRegion("chests/warden_depths/deep"));
        assertEquals(Region.END_DEEP, AddRegionalChestLootModifier.classifyRegion("chests/warden_depths/boss"));

        assertEquals(Region.MID_HAZARD, AddRegionalChestLootModifier.classifyRegion("chests/nether_bridge"));
        assertEquals(Region.MID_HAZARD, AddRegionalChestLootModifier.classifyRegion("chests/bastion_treasure"));
        assertEquals(Region.MID_HAZARD, AddRegionalChestLootModifier.classifyRegion("chests/stronghold_crossing"));
        assertEquals(Region.MID_HAZARD, AddRegionalChestLootModifier.classifyRegion("chests/woodland_mansion"));
        assertEquals(Region.MID_HAZARD, AddRegionalChestLootModifier.classifyRegion("chests/warden_depths/common"));
        assertEquals(Region.MID_HAZARD, AddRegionalChestLootModifier.classifyRegion("chests/warden_depths/rare"));

        assertEquals(Region.EARLY_LIGHT, AddRegionalChestLootModifier.classifyRegion("chests/village/village_weaponsmith"));
        assertEquals(Region.EARLY_LIGHT, AddRegionalChestLootModifier.classifyRegion("chests/desert_pyramid"));
        assertEquals(Region.EARLY_LIGHT, AddRegionalChestLootModifier.classifyRegion("chests/jungle_temple"));
        assertEquals(Region.EARLY_LIGHT, AddRegionalChestLootModifier.classifyRegion("chests/igloo_chest"));
        assertEquals(Region.EARLY_LIGHT, AddRegionalChestLootModifier.classifyRegion("chests/spawn_bonus_chest"));

        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/abandoned_mineshaft"));
        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/simple_dungeon"));
        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/ruined_portal"));
        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/shipwreck_treasure"));
        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/underwater_ruin_big"));
        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/pillager_outpost"));
        assertEquals(Region.EARLY_SHADOW, AddRegionalChestLootModifier.classifyRegion("chests/buried_treasure"));

        assertEquals(Region.EARLY_GENERAL, AddRegionalChestLootModifier.classifyRegion("chests/some_modded_tower"));
        assertEquals(Region.EARLY_GENERAL, AddRegionalChestLootModifier.classifyRegion(null));
    }

    @Test
    @DisplayName("Tiered chances scale modestly by danger while remaining bounded")
    void scalesModestlyByRegion() {
        float base = 0.22F;
        assertEquals(0.22F, AddRegionalChestLootModifier.materialChanceFor(Region.EARLY_LIGHT, base), 1e-6f);
        assertEquals(0.22F * 1.15F, AddRegionalChestLootModifier.materialChanceFor(Region.MID_HAZARD, base), 1e-6f);
        assertEquals(0.22F * 1.25F, AddRegionalChestLootModifier.materialChanceFor(Region.END_DEEP, base), 1e-6f);

        assertEquals(0.22F * 0.65F, AddRegionalChestLootModifier.gearChanceFor(Region.EARLY_SHADOW, base), 1e-6f);
        assertEquals(0.22F * 0.72F, AddRegionalChestLootModifier.gearChanceFor(Region.MID_HAZARD, base), 1e-6f);
        assertEquals(0.22F * 0.68F, AddRegionalChestLootModifier.gearChanceFor(Region.END_DEEP, base), 1e-6f);
    }

    @Test
    @DisplayName("Modifier strictly gates on chests/ and excludes boss/mythic/capstone/saber pools")
    void enforcesChestGateAndExcludesCapstoneLoot() throws IOException {
        String src = source();
        assertTrue(src.contains("tableId.getPath().startsWith(\"chests/\")"),
                "Must strictly gate on chests/ path prefix to exclude blocks/chest");
        assertTrue(src.contains("DualityConfig.lootRateMultiplier()"),
                "Must scale with DualityConfig.lootRateMultiplier()");

        for (String forbidden : List.of(
                "ModItems.SECRET_SABER",
                "ModItems.THE_CALL_OF_GOD",
                "ModItems.RELIC_OF_",
                "ModItems.COLOSSUS",
                "ModItems.ECLIPSE_FRAGMENT",
                "ModItems.ECLIPSE_SMITHING_TEMPLATE",
                "ModItems.WARDEN_HEART",
                "ModItems.DARKNESS_CORE",
                "ModItems.NETHER_SOUL",
                "ModItems.DRAGON_ESSENCE",
                "ModItems.DRAGON_SOUL",
                "ModItems.WITHERED_HEART",
                "ModItems.ECHO_CORE",
                "ModItems.SOVEREIGN_SCALE",
                "ModItems.SOVEREIGN_ECHO_HEART",
                "ModItems.SOVEREIGN_RESONANCE_RELIC",
                "ModItems.WARDEN_DRAGON_TROPHY",
                "ModItems.EQUINOX_CROWN",
                "ModItems.TRANSCENDENT_ESSENCE",
                "ModItems.ARBITERS_FRAGMENT",
                "ModItems.MEMORY_OF_THE_FIRST",
                "ModItems.GOLDEN_GOSPEL",
                "ModItems.THE_ISOLATION",
                "ModItems.ABYSSAL_CROWN",
                "ModItems.SAINT_HALO",
                "ModItems.CELESTIAL_CORE",
                "ModItems.ORIGIN_FRAGMENT",
                "ModItems.DUALITY_FRAGMENT"
        )) {
            assertFalse(src.contains(forbidden), "Regional chest modifier must not drop " + forbidden);
        }
    }
}
