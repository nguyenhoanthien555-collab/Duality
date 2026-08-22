package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.client.ProjectileRenderer;
import com.ember.duality.element.reaction.entity.client.BloomCoreRenderer;
import com.ember.duality.registry.ModEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client event subscriber for registering entity renderers.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModClientEvents {

    private ModClientEvents() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SKILL_PROJECTILE.get(), ProjectileRenderer::new);
        event.registerEntityRenderer(ModEntities.BLOOM_CORE.get(), BloomCoreRenderer::new);
        Duality.LOGGER.info("Registered ProjectileRenderer for SkillProjectile and BloomCoreRenderer for BloomCore.");
    }
}
