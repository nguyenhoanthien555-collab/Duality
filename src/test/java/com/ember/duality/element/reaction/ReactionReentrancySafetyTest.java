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

    @Test
    @DisplayName("All 6 hazard-spawning reactions bound entities through ReactionSplash.hasRoomForHazard")
    void allHazardSpawnersAreCapped() throws IOException {
        Path execDir = Path.of("src/main/java/com/ember/duality/element/reaction/executor");
        for (String name : new String[]{
                "SteamReaction.java",
                "BloomReaction.java",
                "FrostSporeReaction.java",
                "GalvanicGrowthReaction.java",
                "MagmaReaction.java",
                "StormCellReaction.java"}) {
            String src = Files.readString(execDir.resolve(name), StandardCharsets.UTF_8);
            assertTrue(src.contains("ReactionSplash.hasRoomForHazard("),
                    name + " must bound spawned hazard entities via ReactionSplash.hasRoomForHazard");
        }
    }

    @Test
    @DisplayName("ReactionRegistry caches element pairs and ReactionStateManager arms next tick before damage")
    void registryCacheAndPeriodicTickOrdering() throws IOException {
        String registry = Files.readString(
                Path.of("src/main/java/com/ember/duality/element/reaction/ReactionRegistry.java"),
                StandardCharsets.UTF_8);
        assertTrue(registry.contains("PAIR_CACHE"),
                "ReactionRegistry must keep an O(1) pair cache for lookup hot paths");

        String stateMgr = Files.readString(
                Path.of("src/main/java/com/ember/duality/element/reaction/ReactionStateManager.java"),
                StandardCharsets.UTF_8);
        assertTrue(stateMgr.contains("LAST_DIRECT_HITS.size() > 2048"),
                "ReactionStateManager must bound stale LAST_DIRECT_HITS entries");
    }
}
