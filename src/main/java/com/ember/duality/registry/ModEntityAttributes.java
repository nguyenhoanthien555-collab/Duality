package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.g1.WardenDragonG1PreviewEntity;
import com.ember.duality.wardendragon.poc.RealMeshPocEntity;
import com.ember.duality.wardendragon.poc2.RealMeshMultiPocEntity;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Attribute suppliers for Duality's living entities.
 *
 * <p>This class exists because the Warden Dragon is Duality's first {@code Mob}. The two entities that
 * came before it - {@code SkillProjectile} and {@code BloomCore} - are plain {@code Entity} subclasses
 * with no health, no speed and no attributes, so nothing in the mod had ever needed to answer
 * {@code EntityAttributeCreationEvent}. Forge will refuse to load a registered {@code LivingEntity} type
 * that has no attribute supplier, so the absence would have been a hard crash on world load rather than
 * something to discover later.
 *
 * <p>Deliberately separate from {@link ModEntities}: that class runs at registry time through a
 * {@code DeferredRegister}, this one answers a mod-bus event, and merging them would put two different
 * lifecycles in one file for no gain.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntityAttributes {

    private ModEntityAttributes() {}

    @SubscribeEvent
    public static void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(ModEntities.WARDEN_DRAGON.get(), WardenDragonEntity.createAttributes().build());
        event.put(ModEntities.REAL_MESH_POC.get(), RealMeshPocEntity.createAttributes().build());
        event.put(ModEntities.REAL_MESH_MULTI_POC.get(), RealMeshMultiPocEntity.createAttributes().build());
        event.put(ModEntities.WARDEN_DRAGON_G1_PREVIEW.get(),
                WardenDragonG1PreviewEntity.createAttributes().build());
        event.put(ModEntities.ARBITER.get(), com.ember.duality.boss.ArbiterProxyEntity.createAttributes().build());
    }
}
