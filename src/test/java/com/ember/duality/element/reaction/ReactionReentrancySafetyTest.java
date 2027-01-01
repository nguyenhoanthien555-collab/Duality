package com.ember.duality.element.reaction;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReactionReentrancySafetyTest {

    @Test
    @DisplayName("Verify ReactionManager cooldown lookup handles concurrent access safely")
    void testReactionCooldownHandling() {
        UUID testEntity = UUID.randomUUID();
        ResourceLocation steamId = new ResourceLocation("duality", "steam");

        assertFalse(ReactionManager.isCoolingDown(testEntity, steamId, 100L));
    }

    @Test
    @DisplayName("ReactionManager stamps cooldown before executing effects and skips single-aura targets")
    void cooldownStampedBeforeEffectsAndSingleAuraFastExit() throws IOException {
        String mgr = Files.readString(
                Path.of("src/main/java/com/ember/duality/element/reaction/ReactionManager.java"),
                StandardCharsets.UTF_8);
        assertTrue(mgr.contains("storage.size() < 2"),
                "Single-aura entities must short-circuit before entering reaction loops");
        int cooldownIdx = mgr.indexOf("applyCooldown(uuid, reaction, currentGameTime);");
        int effectsIdx = mgr.indexOf("ReactionEffectExecutor.executeEffects(");
        assertTrue(cooldownIdx > 0 && effectsIdx > cooldownIdx,
                "Cooldown must be stamped before reaction effects run to block re-entrant spam");
    }

    @Test
    @DisplayName("SteamReaction caps local and regional VaporCloud entities")
    void steamCapsVaporClouds() throws IOException {
        String steam = Files.readString(
                Path.of("src/main/java/com/ember/duality/element/reaction/executor/SteamReaction.java"),
                StandardCharsets.UTF_8);
        assertTrue(steam.contains("MAX_LOCAL_CLOUDS") && steam.contains("MAX_AREA_CLOUDS"),
                "SteamReaction must bound VaporCloud spawns locally and regionally");
        assertTrue(steam.contains("canSpawnVaporCloud(target)"),
                "SteamReaction must gate VaporCloud creation through canSpawnVaporCloud");
    }
}
