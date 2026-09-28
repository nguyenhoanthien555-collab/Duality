package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.client.ProjectileRenderer;
import com.ember.duality.element.reaction.entity.client.BloomCoreRenderer;
import com.ember.duality.element.reaction.entity.client.FrostSporeRenderer;
import com.ember.duality.element.reaction.entity.client.MagmaPuddleRenderer;
import com.ember.duality.element.reaction.entity.client.SporeBatteryRenderer;
import com.ember.duality.element.reaction.entity.client.StormCellRenderer;
import com.ember.duality.element.reaction.entity.client.VaporCloudRenderer;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.wardendragon.client.WardenDragonRenderer;
import com.ember.duality.wardendragon.client.WardenDragonRendererMode;
import com.ember.duality.wardendragon.client.WardenDragonRollbackRenderer;
import com.ember.duality.wardendragon.client.mesh.WardenDragonG1ModelFactory;
import com.ember.duality.wardendragon.client.mesh.WardenDragonG1Skeleton;
import com.ember.duality.wardendragon.client.mesh.WeightedMeshReloadListener;
import com.ember.duality.wardendragon.g1.client.WardenDragonG1PreviewRenderer;
import com.ember.duality.wardendragon.poc.client.RealMeshPocModelFactory;
import com.ember.duality.wardendragon.poc.client.RealMeshPocRenderer;
import com.ember.duality.wardendragon.poc2.client.RealMeshMultiPocModelFactory;
import com.ember.duality.wardendragon.poc2.client.RealMeshMultiPocRenderer;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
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
        event.registerEntityRenderer(ModEntities.SABER_BEAM.get(),
                com.ember.duality.saber.client.SaberBeamProjectileRenderer::new);
        event.registerEntityRenderer(ModEntities.BLOOM_CORE.get(), BloomCoreRenderer::new);
        event.registerEntityRenderer(ModEntities.STORM_CELL.get(), StormCellRenderer::new);
        event.registerEntityRenderer(ModEntities.MAGMA_PUDDLE.get(), MagmaPuddleRenderer::new);
        event.registerEntityRenderer(ModEntities.VAPOR_CLOUD.get(), VaporCloudRenderer::new);
        event.registerEntityRenderer(ModEntities.FROST_SPORE.get(), FrostSporeRenderer::new);
        event.registerEntityRenderer(ModEntities.SPORE_BATTERY.get(), SporeBatteryRenderer::new);
        // The activated production renderer and diagnostics preview share this
        // cube-free 111-bone factory. Register it before either provider.
        BakedModelFactory.register(WardenDragonG1ModelFactory.NAMESPACE,
                new WardenDragonG1ModelFactory(WardenDragonG1Skeleton.contract()));
        WardenDragonRendererMode mode = WardenDragonRendererMode.current();
        if (mode == WardenDragonRendererMode.WEIGHTED) {
            event.registerEntityRenderer(ModEntities.WARDEN_DRAGON.get(),
                    WardenDragonRenderer::new);
        } else {
            event.registerEntityRenderer(ModEntities.WARDEN_DRAGON.get(),
                    WardenDragonRollbackRenderer::new);
        }
        Duality.LOGGER.info("Selected Warden Dragon renderer mode={} namespace={}",
                mode.propertyValue(), mode.namespace());
        // The real-mesh POC (audit section 15): registering its custom
        // BakedModelFactory for the isolated duality_poc namespace BEFORE
        // the first resource load is what lets the POC's poly_mesh geometry
        // bake through GeckoLib's own registry instead of the default cube
        // path - the production duality namespace is untouched.
        BakedModelFactory.register(RealMeshPocModelFactory.NAMESPACE, new RealMeshPocModelFactory());
        event.registerEntityRenderer(ModEntities.REAL_MESH_POC.get(), RealMeshPocRenderer::new);
        // The real-mesh COMPLEXITY POC (multi-mesh, multi-bone, materials,
        // smooth normals, bilateral mirror): same pattern in its own
        // duality_poc2 namespace, registered before first resource load.
        BakedModelFactory.register(RealMeshMultiPocModelFactory.NAMESPACE, new RealMeshMultiPocModelFactory());
        event.registerEntityRenderer(ModEntities.REAL_MESH_MULTI_POC.get(), RealMeshMultiPocRenderer::new);
        event.registerEntityRenderer(ModEntities.WARDEN_DRAGON_G1_PREVIEW.get(),
                WardenDragonG1PreviewRenderer::new);
        // The Primordial Trident strike: one renderer, one model, one animation set for all nine
        // Aspects — the aspect's texture is chosen per entity from synched state. The geo lives in
        // the isolated duality_trident namespace, so registering this custom BakedModelFactory
        // before the first resource load bakes the real Phase 1 poly_mesh through GeckoLib's own
        // registry - the duality namespace keeps the default factory.
        BakedModelFactory.register(com.ember.duality.trident.client.TridentGeoModelFactory.NAMESPACE,
                new com.ember.duality.trident.client.TridentGeoModelFactory());
        event.registerEntityRenderer(ModEntities.TRIDENT_STRIKE.get(),
                com.ember.duality.trident.client.TridentStrikeRenderer::new);
        // The Arbiter's B2 proxy: no body to draw — name tag plus the handler's Light/Dark particle
        // column are its presence until the GeckoLib form exists (D3). Registered before the mod's
        // own log line below so renderer registration stays one block.
        event.registerEntityRenderer(ModEntities.ARBITER.get(),
                com.ember.duality.boss.client.ArbiterProxyRenderer::new);
        Duality.LOGGER.info("Registered renderers for SkillProjectile and the reaction hazard entities (BloomCore, StormCell, MagmaPuddle, VaporCloud, FrostSpore, SporeBattery).");
    }

    @SubscribeEvent
    public static void onRegisterClientReloadListeners(
            RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(WeightedMeshReloadListener.INSTANCE);
        Duality.LOGGER.info("Registered Warden Dragon G1 weighted-mesh reload listener.");
    }
}
