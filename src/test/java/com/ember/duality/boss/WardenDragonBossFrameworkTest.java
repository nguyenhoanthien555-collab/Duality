package com.ember.duality.boss;

import com.ember.duality.threat.ThreatRegistry;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.wardendragon.WardenDragonBossPhase;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Warden Dragon Boss Framework Integration, ThreatTier & Advancements")
class WardenDragonBossFrameworkTest {

    @Test
    @DisplayName("ThreatRegistry classifies WardenDragonEntity as GODLIKE")
    void threatRegistryMapsWardenDragonToGodlike() {
        assertEquals(ThreatTier.GODLIKE, ThreatRegistry.getPredefined(WardenDragonEntity.class),
                "WardenDragonEntity must be predefined as ThreatTier.GODLIKE");
    }

    @Test
    @DisplayName("WardenDragonBossHandler phase IDs match data/duality/content/bosses/warden_dragon.json")
    void phaseIdsMatchBossProfileJson() throws IOException {
        Path bossJson = Path.of("src", "main", "resources", "data", "duality", "content", "bosses", "warden_dragon.json");
        JsonObject root = JsonParser.parseString(Files.readString(bossJson, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject phases = root.getAsJsonObject("phases");

        for (WardenDragonBossPhase phase : WardenDragonBossPhase.values()) {
            String key = WardenDragonBossHandler.phaseIdFor(phase).getPath();
            assertTrue(phases.has(key), "warden_dragon.json must declare phase '" + key + "'");
        }
        assertEquals("GODLIKE", root.get("threatTier").getAsString());
    }

    @Test
    @DisplayName("WardenDragonBossHandler wires BossManager, Codex discoveries, and first-kill tracking")
    void bossHandlerSourcePinsFrameworkIntegration() throws IOException {
        String source = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "boss", "WardenDragonBossHandler.java"),
                StandardCharsets.UTF_8);

        assertTrue(source.contains("BossManager.spawn(ctx)"));
        assertTrue(source.contains("BossRegistry.register(profile, ModEntities.WARDEN_DRAGON.get())"));
        assertTrue(source.contains("\"warden_dragon_bestiary\""));
        assertTrue(source.contains("\"warden_dragon_chronicle_first_kill\""));
        assertTrue(source.contains("consumeFirstKillRewardEligibility(Player player)"));
        assertTrue(source.contains("hasClaimedFirstKillReward(Player player)"));
        assertTrue(source.contains("PlayerEvent.Clone"));
    }

    @Test
    @DisplayName("All three Warden Depths / Warden Dragon advancements exist with valid structure and rewards")
    void advancementsExistAndMatchSchema() throws IOException {
        Path advDir = Path.of("src", "main", "resources", "data", "duality", "advancements");

        JsonObject enter = JsonParser.parseString(
                Files.readString(advDir.resolve("enter_warden_depths.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("duality:root", enter.get("parent").getAsString());
        assertEquals("advancements.duality.enter_warden_depths.title",
                enter.getAsJsonObject("display").getAsJsonObject("title").get("translate").getAsString());
        assertTrue(enter.toString().contains("duality:warden_depths"));

        JsonObject cathedral = JsonParser.parseString(
                Files.readString(advDir.resolve("slay_cathedral_warden.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("duality:enter_warden_depths", cathedral.get("parent").getAsString());
        assertEquals("advancements.duality.slay_cathedral_warden.title",
                cathedral.getAsJsonObject("display").getAsJsonObject("title").get("translate").getAsString());
        assertTrue(cathedral.toString().contains("minecraft:warden"));
        assertTrue(cathedral.toString().contains("duality:warden_depths"));

        JsonObject dragon = JsonParser.parseString(
                Files.readString(advDir.resolve("slay_warden_dragon.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("duality:slay_cathedral_warden", dragon.get("parent").getAsString());
        assertEquals("challenge", dragon.getAsJsonObject("display").get("frame").getAsString());
        assertEquals("advancements.duality.slay_warden_dragon.title",
                dragon.getAsJsonObject("display").getAsJsonObject("title").get("translate").getAsString());
        assertEquals(1000, dragon.getAsJsonObject("rewards").get("experience").getAsInt());
        assertTrue(dragon.toString().contains("duality:warden_dragon"));
    }
}
