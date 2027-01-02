package com.ember.duality.boss;

import com.ember.duality.wardendragon.GlacialSculkCrystalEntity;
import com.ember.duality.wardendragon.SculkSonicResonatorEntity;
import com.ember.duality.wardendragon.VfxRayClip;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the Boss Overhaul (Rage/Fury inverse scaling, Ray-Clip Anti-Bleed,
 * Warden Dragon Summons, Zero Boss Encounter Banners, 3-Pillar Loot Economy, and 1P-Clean Armor VFX).
 */
class BossOverhaulAndLootEconomyTest {

    private static final Set<String> FORBIDDEN_CHEST_ITEMS = Set.of(
            // Boss exclusive drops
            "duality:sovereign_echo_heart",
            "duality:sovereign_scale",
            "duality:sovereign_resonance_relic",
            "duality:wardens_sundered_idol",
            "duality:warden_heart",
            "duality:gilded_armillary_core",
            "duality:solariel_feather",
            "duality:aurelian_chalice",
            "duality:seraphic_signet",
            // Legendary materials (boss + crafting + Legendary/Godlike mobs only)
            "duality:abyssal_forge_core",
            "duality:void_shard",
            "duality:solar_essence",
            "duality:celestial_ingot",
            "duality:abyssal_ingot",
            "duality:prismatic_gem",
            "duality:duality_fragment"
    );

    private static final List<String> ALL_DUNGEON_CHESTS = List.of(
            "data/duality/loot_tables/chests/celestial_spire/common.json",
            "data/duality/loot_tables/chests/celestial_spire/rare.json",
            "data/duality/loot_tables/chests/celestial_spire/boss.json",
            "data/duality/loot_tables/chests/warden_depths/common.json",
            "data/duality/loot_tables/chests/warden_depths/deep.json",
            "data/duality/loot_tables/chests/warden_depths/rare.json",
            "data/duality/loot_tables/chests/warden_depths/boss.json"
    );

    @Test
    @DisplayName("BossRageFormula monotonically increases both incoming and outgoing multipliers as HP drops")
    void rageFormulaMonotonicityAndBounds() {
        assertEquals(650.0D, BossRageFormula.BOSS_MAX_HEALTH, 1.0e-6);

        float maxHp = (float) BossRageFormula.BOSS_MAX_HEALTH;
        float prevWardenIn = 0.0F;
        float prevSeraphIn = 0.0F;
        float prevOut = 0.0F;
        float[] fractions = {1.0F, 0.75F, 0.50F, 0.25F, 0.10F, 0.0F};
        for (float f : fractions) {
            float hp = maxHp * f;
            float wIn = BossRageFormula.wardenIncomingMultiplier(hp, maxHp, false, false, false);
            float sIn = BossRageFormula.dawnSeraphIncomingMultiplier(hp, maxHp, false, false);
            float out = BossRageFormula.outgoingDamageMultiplier(hp, maxHp);

            assertTrue(wIn > prevWardenIn, "Warden incoming multiplier must increase as HP drops at f=" + f);
            assertTrue(sIn > prevSeraphIn, "Seraph incoming multiplier must increase as HP drops at f=" + f);
            assertTrue(out > prevOut, "Boss outgoing rage multiplier must increase as HP drops at f=" + f);

            prevWardenIn = wIn;
            prevSeraphIn = sIn;
            prevOut = out;
        }

        // Exact endpoints
        assertEquals(0.42F, BossRageFormula.wardenIncomingMultiplier(maxHp, maxHp, false, false, false), 1.0e-4F);
        assertEquals(1.00F, BossRageFormula.wardenIncomingMultiplier(0.0F, maxHp, false, false, false), 1.0e-4F);
        assertEquals(0.36F, BossRageFormula.dawnSeraphIncomingMultiplier(maxHp, maxHp, false, false), 1.0e-4F);
        assertEquals(0.80F, BossRageFormula.dawnSeraphIncomingMultiplier(0.0F, maxHp, false, false), 1.0e-4F);
        assertEquals(1.00F, BossRageFormula.outgoingDamageMultiplier(maxHp, maxHp), 1.0e-4F);
        assertEquals(1.38F, BossRageFormula.outgoingDamageMultiplier(0.0F, maxHp), 1.0e-4F);

        // Phase gate & vulnerability caps
        assertEquals(0.20F, BossRageFormula.wardenIncomingMultiplier(maxHp * 0.15F, maxHp, true, true, true), 1.0e-4F);
        assertEquals(0.20F, BossRageFormula.dawnSeraphIncomingMultiplier(maxHp * 0.30F, maxHp, true, true), 1.0e-4F);
        assertTrue(BossRageFormula.wardenIncomingMultiplier(0.0F, maxHp, false, false, true) <= 1.25F + 1.0e-4F);
        assertTrue(BossRageFormula.wardenIncomingMultiplier(0.0F, maxHp, false, true, false) <= 1.35F + 1.0e-4F);
    }

    @Test
    @DisplayName("VfxRayClip pullbackPoint stops short of solid hit walls and never inverts direction")
    void vfxRayClipPullbackNeverInverts() {
        Vec3 start = new Vec3(0.0, 64.0, 0.0);
        Vec3 wallHit = new Vec3(10.0, 64.0, 0.0);
        Vec3 pulled = VfxRayClip.pullbackPoint(start, wallHit, 0.20);
        assertEquals(9.8, pulled.x, 1.0e-6);
        assertEquals(64.0, pulled.y, 1.0e-6);

        // Very short hit closer than pullback never inverts behind start and never overshoots hitPos
        Vec3 tinyHit = new Vec3(0.05, 64.0, 0.0);
        Vec3 clamped = VfxRayClip.pullbackPoint(start, tinyHit, 0.20);
        assertTrue(clamped.x >= 0.0 && clamped.x <= 0.05 + 1.0e-6,
                "Pullback on tiny segment must stay within [start, hitPos], got " + clamped.x);
    }

    @Test
    @DisplayName("SculkSonicResonatorEntity and GlacialSculkCrystalEntity lifecycle contracts match design")
    void wardenSummonLifecycleContracts() throws IOException {
        String resonator = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/SculkSonicResonatorEntity.java"));
        assertTrue(resonator.contains("VfxRayClip.clipRay("),
                "Resonator sonic boom must ray-clip against solid terrain");
        assertTrue(resonator.contains("VFX_INSTANT_SONIC_COLOR"),
                "Resonator fires instant sonic boom with zero laser warning line");
        assertTrue(resonator.contains("SHATTER_BACKLASH_POISE"),
                "Destroying resonator must deal sonic poise backlash to Warden Dragon");
        assertTrue(resonator.contains("lockedSpot"),
                "Resonator must lock static target position (non-homing)");

        String crystal = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/GlacialSculkCrystalEntity.java"));
        assertTrue(crystal.contains("LOCK_TICKS = 40"), "Crystal lock must last 2.0s (40 ticks)");
        assertTrue(crystal.contains("MELT_TICKS = 30"), "Crystal must gradually melt over 1.5s (30 ticks)");
        assertTrue(crystal.contains("PICKAXE_DAMAGE_MULT = 2.5F"), "Pickaxes must break crystal 2.5x faster");
        assertTrue(crystal.contains("canBeCollidedWith()"), "Locked crystal must behave solid like a block");
    }

    @Test
    @DisplayName("All 7 dungeon chest loot tables and global chest modifier contain ZERO boss drops and ZERO legendary materials")
    void dungeonChestsNeverDropBossOrLegendaryMaterials() throws IOException {
        for (String path : ALL_DUNGEON_CHESTS) {
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
                assertNotNull(in, "Missing dungeon chest table: " + path);
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                Set<String> items = collectItemNames(root);
                for (String forbidden : FORBIDDEN_CHEST_ITEMS) {
                    assertFalse(items.contains(forbidden),
                            path + " must NOT contain boss drop or legendary material: " + forbidden);
                }
            }
        }

        String chestMod = Files.readString(Path.of("src/main/java/com/ember/duality/loot/AddRegionalChestLootModifier.java"));
        for (String mat : List.of("SOLAR_ESSENCE", "VOID_SHARD", "CELESTIAL_INGOT", "ABYSSAL_FORGE_CORE", "PRISMATIC_GEM")) {
            assertFalse(chestMod.contains("ModItems." + mat),
                    "Regional chest modifier must not roll legendary material " + mat);
        }
    }

    @Test
    @DisplayName("Boss encounter chat/HUD banners are completely removed and armor VFX strictly guards 1P camera")
    void zeroEncounterBannersAndCleanFirstPersonArmorVfx() throws IOException {
        String livingWorld = Files.readString(Path.of("src/main/java/com/ember/duality/worldmemory/LivingWorldGameplayHandler.java"));
        String seraph = Files.readString(Path.of("src/main/java/com/ember/duality/dawnseraph/DawnSeraphEntity.java"));
        String spireCtrl = Files.readString(Path.of("src/main/java/com/ember/duality/worldgen/spire/CelestialSpireBossController.java"));
        assertFalse(livingWorld.contains("[BOSS ENCOUNTER]"));
        assertFalse(livingWorld.contains("BOSS AWAKENED"));
        assertFalse(seraph.contains("[BOSS ENCOUNTER]"));
        assertFalse(spireCtrl.contains("Solariel awakens"));

        String armorVfx = Files.readString(Path.of("src/main/java/com/ember/duality/armor/client/DualityArmorVfxRenderer.java"));
        assertTrue(armorVfx.contains("getCameraType().isFirstPerson()"),
                "3P armor VFX renderer must strictly skip local player in first-person camera");
    }

    private static Set<String> collectItemNames(JsonObject root) {
        Set<String> items = new HashSet<>();
        if (!root.has("pools")) return items;
        for (JsonElement pEl : root.getAsJsonArray("pools")) {
            JsonObject pool = pEl.getAsJsonObject();
            if (!pool.has("entries")) continue;
            for (JsonElement eEl : pool.getAsJsonArray("entries")) {
                JsonObject entry = eEl.getAsJsonObject();
                if (entry.has("name")) {
                    items.add(entry.get("name").getAsString());
                }
            }
        }
        return items;
    }
}
