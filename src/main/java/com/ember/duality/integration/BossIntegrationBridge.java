package com.ember.duality.integration;

import com.ember.duality.Duality;
import com.ember.duality.loot.LootEvents;
import com.ember.duality.loot.LootManager;
import com.ember.duality.loot.LootResult;
import com.ember.duality.world.WorldContentProfile;
import com.ember.duality.world.WorldContentRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;

import java.util.List;
import java.util.UUID;

/**
 * Internal bridge that resolves WorldContentProfiles, validates input,
 * fires ExternalBossEvents, and routes to existing Duality pipelines.
 */
public final class BossIntegrationBridge {

    private BossIntegrationBridge() {}

    /**
     * Process a boss kill from any external mod.
     * Resolution: bossId → WorldContentProfile → Loot + Codex + Progression.
     * Gracefully skips if the bossId is unknown (log warning, no crash).
     */
    public static void notifyBossDefeated(BossKillContext ctx) {
        // Resolve profile if not already set
        WorldContentProfile profile = ctx.getProfile();
        if (profile == null) {
            profile = WorldContentRegistry.get(ctx.getBossId());
            if (profile == null) {
                Duality.LOGGER.warn("BossIntegrationBridge: unknown boss '{}' — skipping pipeline", ctx.getBossId());
                return;
            }
        }

        // Fire external boss event
        ExternalBossEvents.BossDefeated event = new ExternalBossEvents.BossDefeated(ctx);
        MinecraftForge.EVENT_BUS.post(event);

        Duality.LOGGER.info("[Duality] External boss defeated: {}", ctx.getBossId());

        // Route to Loot pipeline
        if (!profile.getLootTags().isEmpty()) {
            List<LootResult> results = LootManager.generateFromTags(
                    profile.getLootTags(), null);
            for (LootResult result : results) {
                MinecraftForge.EVENT_BUS.post(new LootEvents.LootGenerated(result, null));
            }
        }

        // Route to Progression
        if (ctx.getKiller() != null) {
            com.ember.duality.progression.ProgressionManager.onBossDefeated(
                    new com.ember.duality.boss.BossEvents.BossDefeated(
                            com.ember.duality.boss.BossContext.builder()
                                    .bossUuid(ctx.getBoss().getUUID())
                                    .profile(com.ember.duality.boss.BossProfile.builder()
                                            .bossId(ctx.getBossId()).displayName(profile.getDisplayName())
                                            .threatTier(com.ember.duality.threat.ThreatTier.EPIC).build())
                                    .addParticipant(ctx.getKiller().getUUID()).build()));
        }

        Duality.LOGGER.debug("BossIntegrationBridge: pipeline complete for {}", ctx.getBossId());
    }

    /** Report a boss spawn from an external mod. */
    public static void notifyBossSpawn(ResourceLocation bossId, LivingEntity entity) {
        WorldContentProfile profile = WorldContentRegistry.get(bossId);
        if (profile == null) {
            Duality.LOGGER.debug("BossIntegrationBridge: unknown boss spawn '{}' — skipped", bossId);
            return;
        }
        BossKillContext ctx = BossKillContext.builder()
                .bossId(bossId).boss(entity).profile(profile).build();
        MinecraftForge.EVENT_BUS.post(new ExternalBossEvents.BossDetected(ctx));
        Duality.LOGGER.debug("[Duality] External boss detected: {}", bossId);
    }
}
