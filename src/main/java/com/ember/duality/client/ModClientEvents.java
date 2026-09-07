package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.client.ProjectileRenderer;
import com.ember.duality.element.reaction.entity.client.BloomCoreRenderer;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.wardendragon.client.WardenDragonRenderer;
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
        // Registration is safe and unconditional; drawing is not. The Warden Dragon's .geo.json does
        // not exist yet (blocker B1), so rendering one that has actually been spawned will fail until
        // the model is authored. Nothing spawns one, and registering the renderer here is what lets
        // that model drop in without touching code.
        event.registerEntityRenderer(ModEntities.WARDEN_DRAGON.get(), WardenDragonRenderer::new);
        Duality.LOGGER.info("Registered ProjectileRenderer for SkillProjectile and BloomCoreRenderer for BloomCore.");
    }
}
