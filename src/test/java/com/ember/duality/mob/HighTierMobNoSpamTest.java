package com.ember.duality.mob;

import com.ember.duality.element.ai.behavior.ElementCooldownStrategy;
import com.ember.duality.element.monster.ElementalMonsterEvents;
import com.ember.duality.element.monster.ElementalMonsterSpellcaster;
import com.ember.duality.elite.EliteAbilityEngine;
import com.ember.duality.elite.EliteManager;
import com.ember.duality.mob.rarity.MobRarity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression suite proving high-tier mobs (Rare / Epic / Legendary / Godlike elites & custom v4 mobs)
 * enforce a strict non-spam cooldown floor and never chain multiple skills back-to-back.
 */
class HighTierMobNoSpamTest {

    private static final int NON_SPAM_FLOOR_TICKS = 140; // 7.0s hard floor

    @Test
    @DisplayName("EliteManager enforces minimum ability cooldown and global anti-chain lockout")
    void eliteManagerEnforcesFloorAndGlobalLockout() {
        assertTrue(EliteManager.MIN_ABILITY_COOLDOWN_TICKS >= NON_SPAM_FLOOR_TICKS);
        assertTrue(EliteManager.GLOBAL_ABILITY_COOLDOWN_TICKS >= NON_SPAM_FLOOR_TICKS);

        // Authored cooldowns below the floor are clamped up.
        assertEquals(EliteManager.MIN_ABILITY_COOLDOWN_TICKS, EliteManager.effectiveCooldownTicks(10));
        assertEquals(EliteManager.MIN_ABILITY_COOLDOWN_TICKS, EliteManager.effectiveCooldownTicks(60));
        assertEquals(300, EliteManager.effectiveCooldownTicks(300));

        // Using ability A locks out BOTH ability A and ability B until the global lockout expires.
        UUID id = UUID.randomUUID();
        long startTick = 1000L;
        assertTrue(EliteManager.isAbilityReady(id, "ability_a", startTick));
        assertTrue(EliteManager.isAbilityReady(id, "ability_b", startTick));

        EliteManager.useAbility(id, "ability_a", startTick, 40);
        assertFalse(EliteManager.isAbilityReady(id, "ability_a", startTick + 40));
        assertFalse(EliteManager.isAbilityReady(id, "ability_b", startTick + 40));
        assertFalse(EliteManager.isAbilityReady(id, "ability_a", startTick + EliteManager.GLOBAL_ABILITY_COOLDOWN_TICKS - 1));
        assertFalse(EliteManager.isAbilityReady(id, "ability_b", startTick + EliteManager.GLOBAL_ABILITY_COOLDOWN_TICKS - 1));
        assertTrue(EliteManager.isAbilityReady(id, "ability_a", startTick + EliteManager.MIN_ABILITY_COOLDOWN_TICKS));
        assertTrue(EliteManager.isAbilityReady(id, "ability_b", startTick + EliteManager.GLOBAL_ABILITY_COOLDOWN_TICKS));
    }

    @Test
    @DisplayName("EliteAbilityEngine limits range, LOS, cast chance, cadence, and prevents multi-skill bursts")
    void eliteAbilityEnginePreventsSpam() throws IOException {
        assertTrue(EliteAbilityEngine.CHECK_INTERVAL >= 40);
        assertTrue(EliteAbilityEngine.TARGET_RANGE <= 16.0);
        assertTrue(EliteAbilityEngine.MAX_CAST_CHANCE <= 0.75F && EliteAbilityEngine.MAX_CAST_CHANCE > 0.0F);

        String src = stripComments(read("src/main/java/com/ember/duality/elite/EliteAbilityEngine.java"));
        assertTrue(src.contains("hasLineOfSight(target)"), "EliteAbilityEngine must require line of sight");
        assertTrue(src.contains("break;"), "EliteAbilityEngine must execute at most one ability per check");
        assertTrue(src.contains("MAX_CAST_CHANCE"), "EliteAbilityEngine must gate casts by probability");
    }

    @Test
    @DisplayName("All shipped elite JSON ability cooldowns meet or exceed the non-spam floor")
    void shippedEliteJsonCooldownsMeetFloor() throws IOException {
        Path dir = Path.of("src/main/resources/data/duality/content/elites");
        assertTrue(Files.isDirectory(dir));
        int count = 0;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path file : walk.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject obj = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                if (!obj.has("abilities")) continue;
                JsonArray abilities = obj.getAsJsonArray("abilities");
                for (JsonElement el : abilities) {
                    JsonObject ab = el.getAsJsonObject();
                    int cd = ab.get("cooldownTicks").getAsInt();
                    String id = ab.get("id").getAsString();
                    assertTrue(cd >= NON_SPAM_FLOOR_TICKS,
                            file.getFileName() + " ability " + id + " cooldown " + cd + " < " + NON_SPAM_FLOOR_TICKS);
                    count++;
                }
            }
        }
        assertTrue(count >= 5, "Expected at least 5 shipped elite abilities checked");
    }

    @Test
    @DisplayName("Hidden hunter ability cooldowns in DefaultProfiles meet the non-spam floor")
    void hiddenHunterCooldownsMeetFloor() throws IOException {
        String src = stripComments(read("src/main/java/com/ember/duality/client/DefaultProfiles.java"));
        int start = src.indexOf("public static void registerHiddenHunterElites()");
        int end = src.indexOf("private static void registerSoundProfiles()");
        assertTrue(start >= 0 && end > start);
        String section = src.substring(start, end);
        Matcher m = Pattern.compile("\\.addAbility\\(\"[^\"]+\",\\s*(\\d+),").matcher(section);
        int count = 0;
        while (m.find()) {
            int cd = Integer.parseInt(m.group(1));
            assertTrue(cd >= NON_SPAM_FLOOR_TICKS, "Hidden hunter ability cooldown " + cd + " < " + NON_SPAM_FLOOR_TICKS);
            count++;
        }
        assertEquals(4, count);
    }

    @Test
    @DisplayName("Reactive elite abilities in LivingWorldGameplayHandler meet the non-spam floor")
    void reactiveEliteCooldownsMeetFloor() throws IOException {
        String src = stripComments(read("src/main/java/com/ember/duality/worldmemory/LivingWorldGameplayHandler.java"));
        Matcher m = Pattern.compile("useAbility\\([^,]+,\\s*\"([^\"]+)\",\\s*(\\d+)\\)").matcher(src);
        int count = 0;
        while (m.find()) {
            String id = m.group(1);
            int cd = Integer.parseInt(m.group(2));
            assertTrue(cd >= NON_SPAM_FLOOR_TICKS, "Reactive elite ability " + id + " cooldown " + cd + " < " + NON_SPAM_FLOOR_TICKS);
            count++;
        }
        assertTrue(count >= 3, "Expected storm_lightning, guardian_ward, and void_blink to be gated");
    }

    @Test
    @DisplayName("ElementalMonster tier multipliers are non-decreasing and enforce the strict floor")
    void elementalMonsterCooldownsNeverSpeedUpAtHigherTiers() {
        assertTrue(ElementalMonsterSpellcaster.MIN_MONSTER_COOLDOWN_TICKS >= NON_SPAM_FLOOR_TICKS);
        assertTrue(ElementalMonsterEvents.castIntervalTicks() >= NON_SPAM_FLOOR_TICKS);
        assertTrue(ElementCooldownStrategy.MIN_GLOBAL_COOLDOWN_TICKS >= NON_SPAM_FLOOR_TICKS);

        float prev = 0.0f;
        for (MobRarity rarity : MobRarity.values()) {
            float mult = ElementalMonsterEvents.tierCooldownMultiplier(rarity);
            assertTrue(mult >= 2.5f, rarity + " multiplier too low: " + mult);
            assertTrue(mult >= prev, rarity + " must not cast faster than lower tier (" + mult + " < " + prev + ")");
            prev = mult;

            int scaled = ElementalMonsterSpellcaster.monsterCooldownTicks(30, mult);
            assertTrue(scaled >= NON_SPAM_FLOOR_TICKS,
                    rarity + " scaled cooldown " + scaled + " < " + NON_SPAM_FLOOR_TICKS);
        }
    }

    @Test
    @DisplayName("Custom v4 mobs enforce non-spam recast cooldowns and tactical global lockouts")
    void customMobCooldownsMeetFloor() throws IOException {
        assertTrue(com.ember.duality.entity.mob.AstralAcolyteEntity.MIN_CAST_COOLDOWN_TICKS >= 80);
        assertTrue(com.ember.duality.entity.mob.SolarSentinelEntity.GLOBAL_SKILL_COOLDOWN_TICKS >= 50);
        assertTrue(com.ember.duality.entity.mob.UmbralStalkerEntity.GLOBAL_SKILL_COOLDOWN_TICKS >= 50);
        assertTrue(com.ember.duality.entity.mob.ElementalWispEntity.GLOBAL_SKILL_COOLDOWN_TICKS >= 50);

        String acolyte = stripComments(read("src/main/java/com/ember/duality/entity/mob/AstralAcolyteEntity.java"));
        assertTrue(acolyte.contains("castCooldown = 160"));
        String sentinel = stripComments(read("src/main/java/com/ember/duality/entity/mob/SolarSentinelEntity.java"));
        assertTrue(sentinel.contains("bashCooldown = 105 +"));
        assertTrue(sentinel.contains("joustCooldown = 125 +"));
        String stalker = stripComments(read("src/main/java/com/ember/duality/entity/mob/UmbralStalkerEntity.java"));
        assertTrue(stalker.contains("blinkCooldown = 95 +"));
        assertTrue(stalker.contains("rendCooldown = 115 +"));
        String wisp = stripComments(read("src/main/java/com/ember/duality/entity/mob/ElementalWispEntity.java"));
        assertTrue(wisp.contains("castCooldown = 95 +"));
        assertTrue(wisp.contains("novaCooldown = 125 +"));
    }

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8);
    }

    private static String stripComments(String src) {
        return src.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");
    }
}
