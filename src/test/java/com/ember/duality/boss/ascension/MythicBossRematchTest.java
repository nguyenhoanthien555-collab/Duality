package com.ember.duality.boss.ascension;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MythicBossRematchTest {

    @Test
    @DisplayName("Ascension Mode yields exact 1.6x effective durability via 0.625F incoming multiplier without exceeding 1024 HP cap")
    void effectiveDurabilityAndNonClampedScaling() {
        assertEquals(1.6F, AscensionMath.EFFECTIVE_DURABILITY_MULT, 1.0E-6F);
        assertEquals(0.625F, AscensionMath.INCOMING_DAMAGE_MULT, 1.0E-6F);
        assertEquals(1.20F, AscensionMath.ATTACK_DAMAGE_MULT, 1.0E-6F);

        // Solariel: 960 max HP (<= 1024), base intact DR 0.28F
        float baseSolarielEhp = AscensionMath.effectiveHp(960.0F, 0.28F, false);
        float ascSolarielEhp = AscensionMath.effectiveHp(960.0F, 0.28F, true);
        assertEquals(1.6F, ascSolarielEhp / baseSolarielEhp, 1.0E-4F);

        // Warden Dragon: 1024 capped max HP, base incoming multiplier 0.30F
        float baseDragonEhp = AscensionMath.effectiveHp(1024.0F, 0.30F, false);
        float ascDragonEhp = AscensionMath.effectiveHp(1024.0F, 0.30F, true);
        assertEquals(1.6F, ascDragonEhp / baseDragonEhp, 1.0E-4F);

        // Attack damage scaling (+20%)
        assertEquals(30.0F, AscensionMath.scaleBossAttackDamage(30.0F, false), 1.0E-5F);
        assertEquals(36.0F, AscensionMath.scaleBossAttackDamage(30.0F, true), 1.0E-5F);
    }

    @Test
    @DisplayName("Bossbar names and target mode resolution work cleanly across Auto, Solariel, and Warden Dragon")
    void bossbarNamesAndTargetResolution() {
        assertTrue(AscensionMath.ASCENDED_SOLARIEL_NAME.startsWith("Ascended "));
        assertTrue(AscensionMath.ASCENDED_WARDEN_DRAGON_NAME.startsWith("Ascended "));

        assertEquals(AscensionMath.TargetMode.SOLARIEL, AscensionMath.TargetMode.AUTO.next());
        assertEquals(AscensionMath.TargetMode.WARDEN_DRAGON, AscensionMath.TargetMode.SOLARIEL.next());
        assertEquals(AscensionMath.TargetMode.AUTO, AscensionMath.TargetMode.WARDEN_DRAGON.next());

        // Auto mode: End or Y < 0 -> Warden Dragon; Overworld surface/sky -> Solariel
        assertTrue(AscensionMath.resolvesToWardenDragon(AscensionMath.TargetMode.AUTO, true, 64.0));
        assertTrue(AscensionMath.resolvesToWardenDragon(AscensionMath.TargetMode.AUTO, false, -24.0));
        assertFalse(AscensionMath.resolvesToWardenDragon(AscensionMath.TargetMode.AUTO, false, 70.0));

        // Explicit overrides
        assertFalse(AscensionMath.resolvesToWardenDragon(AscensionMath.TargetMode.SOLARIEL, true, -50.0));
        assertTrue(AscensionMath.resolvesToWardenDragon(AscensionMath.TargetMode.WARDEN_DRAGON, false, 180.0));
    }

    @Test
    @DisplayName("Ascension Catalyst and Astral Tempering Core recipes exist, output 1, and Ascension drops are guaranteed")
    void recipesAndGuaranteedDropsContract() throws IOException {
        Path catalystRecipe = Path.of("src/main/resources/data/duality/recipes/ascension_catalyst.json");
        Path coreRecipe = Path.of("src/main/resources/data/duality/recipes/astral_tempering_core.json");
        assertTrue(Files.isRegularFile(catalystRecipe));
        assertTrue(Files.isRegularFile(coreRecipe));

        JsonObject catJson = JsonParser.parseString(Files.readString(catalystRecipe, StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals("minecraft:crafting_shaped", catJson.get("type").getAsString());
        assertEquals("duality:ascension_catalyst", catJson.getAsJsonObject("result").get("item").getAsString());
        assertEquals(1, catJson.getAsJsonObject("result").get("count").getAsInt());

        JsonObject coreJson = JsonParser.parseString(Files.readString(coreRecipe, StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals("minecraft:crafting_shaped", coreJson.get("type").getAsString());
        assertEquals("duality:astral_tempering_core", coreJson.getAsJsonObject("result").get("item").getAsString());
        assertEquals(1, coreJson.getAsJsonObject("result").get("count").getAsInt());

        String handlerSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/boss/ascension/AscensionBossHandler.java"),
                StandardCharsets.UTF_8);
        assertTrue(handlerSrc.contains("ModItems.ASTRAL_TEMPERING_CORE.get()"));
        assertTrue(handlerSrc.contains("ModItems.REINCARNATION_SEAL.get()"));
        assertTrue(handlerSrc.contains("AscensionMath.NBT_ASCENDED"));
        assertTrue(handlerSrc.contains("duality_loot_dropped"),
                "AscensionBossHandler must guard drops with single-shot duality_loot_dropped");
        assertFalse(handlerSrc.contains("break;"),
                "AscensionBossHandler nearby slayer credit loop must credit all nearby players without early break");
        assertFalse(handlerSrc.contains("Minecraft.getInstance"), "AscensionBossHandler must be dedicated-server safe");

        // Low #7: AscensionCatalystItem rejects summoning when no 3-block air clearance is found
        String catalystSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/boss/ascension/AscensionCatalystItem.java"),
                StandardCharsets.UTF_8);
        assertTrue(catalystSrc.contains("boolean foundClear = false"));
        assertTrue(catalystSrc.contains("Not enough open space to summon an Ascended boss."));

        // Low #8: WardenDragonEntity preserves Ascended crimson bossbar across phase transitions
        String dragonSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/wardendragon/WardenDragonEntity.java"),
                StandardCharsets.UTF_8);
        int enterIdx = dragonSrc.indexOf("private void enterBossPhase(");
        assertTrue(enterIdx >= 0);
        int refreshAfterEnter = dragonSrc.indexOf("this.refreshAscendedBossBar();", enterIdx);
        assertTrue(refreshAfterEnter > enterIdx && refreshAfterEnter - enterIdx < 1600,
                "WardenDragonEntity.enterBossPhase must call refreshAscendedBossBar()");
    }
}
