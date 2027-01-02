package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.WardenDragonEntity;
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
        event.put(ModEntities.ARBITER.get(), com.ember.duality.boss.ArbiterProxyEntity.createAttributes().build());
        event.put(ModEntities.ELEMENTAL_WISP.get(), com.ember.duality.entity.mob.ElementalWispEntity.createAttributes().build());
        event.put(ModEntities.UMBRAL_STALKER.get(), com.ember.duality.entity.mob.UmbralStalkerEntity.createAttributes().build());
        event.put(ModEntities.SOLAR_SENTINEL.get(), com.ember.duality.entity.mob.SolarSentinelEntity.createAttributes().build());
        event.put(ModEntities.ASTRAL_ACOLYTE.get(), com.ember.duality.entity.mob.AstralAcolyteEntity.createAttributes().build());
        event.put(ModEntities.DAWN_SERAPH.get(), com.ember.duality.dawnseraph.DawnSeraphEntity.createAttributes().build());
        event.put(ModEntities.SOLAR_PYLON.get(), com.ember.duality.dawnseraph.SolarPylonEntity.createAttributes().build());
        event.put(ModEntities.SCULK_SONIC_RESONATOR.get(), com.ember.duality.wardendragon.SculkSonicResonatorEntity.createAttributes().build());
        event.put(ModEntities.GLACIAL_SCULK_CRYSTAL.get(), com.ember.duality.wardendragon.GlacialSculkCrystalEntity.createAttributes().build());
    }
}
