package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.client.ProjectileRenderer;
import com.ember.duality.element.reaction.entity.client.BloomCoreRenderer;
import com.ember.duality.element.reaction.entity.client.FrostSporeRenderer;
import com.ember.duality.element.reaction.entity.client.MagmaPuddleRenderer;
import com.ember.duality.element.reaction.entity.client.SporeBatteryRenderer;
import com.ember.duality.element.reaction.entity.client.StormCellRenderer;
import com.ember.duality.element.reaction.entity.client.VaporCloudRenderer;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.item.StormchainItem;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModItems;
import com.ember.duality.wardendragon.client.WardenDragonRenderer;
import com.ember.duality.wardendragon.client.WardenDragonRendererMode;
import com.ember.duality.wardendragon.client.WardenDragonRollbackRenderer;
import com.ember.duality.wardendragon.client.mesh.WardenDragonG1ModelFactory;
import com.ember.duality.wardendragon.client.mesh.WardenDragonG1Skeleton;
import com.ember.duality.wardendragon.client.mesh.WeightedMeshReloadListener;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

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
        // The Primordial Trident strike: one renderer, one model, one animation set for all nine
        // Aspects — the aspect's texture is chosen per entity from synched state. The geo lives in
        // the isolated duality_trident namespace, so registering this custom BakedModelFactory
        // before the first resource load bakes the real Phase 1 poly_mesh through GeckoLib's own
        // registry - the duality namespace keeps the default factory.
        BakedModelFactory.register(com.ember.duality.trident.client.TridentGeoModelFactory.NAMESPACE,
                new com.ember.duality.trident.client.TridentGeoModelFactory());
        event.registerEntityRenderer(ModEntities.TRIDENT_STRIKE.get(),
                com.ember.duality.trident.client.TridentStrikeRenderer::new);
        // Zero Sabers (Z / ZX): sculpted poly_mesh in isolated duality_saber namespace.
        BakedModelFactory.register(com.ember.duality.saber.client.SaberGeoModelFactory.NAMESPACE,
                new com.ember.duality.saber.client.SaberGeoModelFactory());
        // v4.0.0 sculpted poly_mesh models in isolated duality_v4 namespace.
        BakedModelFactory.register(com.ember.duality.client.v4.V4PolyMeshGeoModelFactory.NAMESPACE,
                new com.ember.duality.client.v4.V4PolyMeshGeoModelFactory());
        // The Arbiter's B2 proxy: no body to draw — name tag plus the handler's Light/Dark particle
        // column are its presence until the GeckoLib form exists (D3). Registered before the mod's
        // own log line below so renderer registration stays one block.
        event.registerEntityRenderer(ModEntities.ARBITER.get(),
                com.ember.duality.boss.client.ArbiterProxyRenderer::new);
        event.registerEntityRenderer(ModEntities.ECLIPSE_SWORD_QI.get(),
                com.ember.duality.eclipse.client.EclipseSwordQiRenderer::new);
        // v4.0.0 — Dawn & Equinox Expansion renderers
        event.registerBlockEntityRenderer(com.ember.duality.registry.ModBlockEntities.EQUINOX_FORGE.get(),
                com.ember.duality.forge.client.EquinoxForgeBlockEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.ELEMENTAL_WISP.get(),
                com.ember.duality.entity.mob.client.ElementalWispRenderer::new);
        event.registerEntityRenderer(ModEntities.UMBRAL_STALKER.get(),
                com.ember.duality.entity.mob.client.UmbralStalkerRenderer::new);
        event.registerEntityRenderer(ModEntities.SOLAR_SENTINEL.get(),
                com.ember.duality.entity.mob.client.SolarSentinelRenderer::new);
        event.registerEntityRenderer(ModEntities.ASTRAL_ACOLYTE.get(),
                com.ember.duality.entity.mob.client.AstralAcolyteRenderer::new);
        event.registerEntityRenderer(ModEntities.DAWN_SERAPH.get(),
                com.ember.duality.dawnseraph.client.DawnSeraphRenderer::new);
        event.registerEntityRenderer(ModEntities.SOLAR_PYLON.get(),
                com.ember.duality.dawnseraph.client.SolarPylonRenderer::new);
        event.registerEntityRenderer(ModEntities.SCULK_SONIC_RESONATOR.get(),
                com.ember.duality.wardendragon.client.SculkSonicResonatorRenderer::new);
        event.registerEntityRenderer(ModEntities.GLACIAL_SCULK_CRYSTAL.get(),
                com.ember.duality.wardendragon.client.GlacialSculkCrystalRenderer::new);
        Duality.LOGGER.info("Registered renderers for SkillProjectile and the reaction hazard entities (BloomCore, StormCell, MagmaPuddle, VaporCloud, FrostSpore, SporeBattery).");
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // Aethernox Bow Stage 1/2/3 visual evolution predicate (matches aethernox_bow.json overrides).
            ItemProperties.register(ModItems.AETHERNOX_BOW.get(),
                    new ResourceLocation(Duality.MOD_ID, "stage"),
                    (stack, level, entity, seed) -> (float) LegendaryStage.of(stack));
            // Stormchain overload state predicate (guarantees stormchain_overload sprite lights up at 100%).
            ItemProperties.register(ModItems.STORMCHAIN.get(),
                    new ResourceLocation(Duality.MOD_ID, "overload"),
                    (stack, level, entity, seed) -> StormchainItem.isOverloaded(stack) ? 1.0f : 0.0f);
            // Equinox Staff-Scythe stance predicate (0 = Staff, 1 = Scythe).
            ItemProperties.register(ModItems.EQUINOX_STAFF_SCYTHE.get(),
                    new ResourceLocation(Duality.MOD_ID, "form"),
                    (stack, level, entity, seed) -> com.ember.duality.staffscythe.EquinoxStaffScytheItem.isScythe(stack) ? 1.0f : 0.0f);
        });
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> renderer = event.getSkin(skin);
            if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer playerRenderer) {
                playerRenderer.addLayer(new com.ember.duality.armor.client.DualityArmor3DGlowLayer<>(playerRenderer));
            }
        }
        net.minecraft.client.renderer.entity.EntityRenderer<?> stand =
                event.getRenderer(net.minecraft.world.entity.EntityType.ARMOR_STAND);
        if (stand instanceof net.minecraft.client.renderer.entity.ArmorStandRenderer standRenderer) {
            standRenderer.addLayer(new com.ember.duality.armor.client.DualityArmor3DGlowLayer<>(standRenderer));
        }
    }

    @SubscribeEvent
    public static void onRegisterClientReloadListeners(
            RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(WeightedMeshReloadListener.INSTANCE);
        Duality.LOGGER.info("Registered Warden Dragon G1 weighted-mesh reload listener.");
    }
}
