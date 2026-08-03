package com.ember.duality.integration;

import com.ember.duality.world.WorldContentProfile;
import com.ember.duality.world.WorldContentRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * Public API for integration providers.
 * This is the ONLY entry point external mod integrations need to call.
 *
 * Usage:
 *   IntegrationHooks.reportBossKill("cataclysm:leviathan", entity, player);
 */
public final class IntegrationHooks {

    private IntegrationHooks() {}

    /**
     * Report a boss kill from any external mod.
     * Resolves the WorldContentProfile and routes through the full Duality pipeline.
     *
     * @param bossId  Full ResourceLocation string (e.g. "cataclysm:leviathan")
     * @param entity  The boss entity that died
     * @param killer  The player who killed it (may be null)
     */
    public static void reportBossKill(String bossId, LivingEntity entity, ServerPlayer killer) {
        ResourceLocation id = new ResourceLocation(bossId);
        WorldContentProfile profile = WorldContentRegistry.get(id);

        BossKillContext ctx = BossKillContext.builder()
                .bossId(id).boss(entity).killer(killer).profile(profile)
                .addParticipant(killer != null ? killer.getUUID() : UUID.randomUUID())
                .build();

        BossIntegrationBridge.notifyBossDefeated(ctx);
    }

    /**
     * Report a boss spawn from any external mod.
     * Fires BossDetected event for UI/VFX/sound systems.
     */
    public static void reportBossSpawn(String bossId, LivingEntity entity) {
        BossIntegrationBridge.notifyBossSpawn(new ResourceLocation(bossId), entity);
    }
}
