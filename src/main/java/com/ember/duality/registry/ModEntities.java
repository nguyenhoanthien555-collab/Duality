package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.SkillProjectile;
import com.ember.duality.element.reaction.entity.BloomCore;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for mod entity types, including the universal {@link SkillProjectile}
 * and the stationary {@link BloomCore} spawned by the Bloom reaction.
 */
public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Duality.MOD_ID);

    public static final RegistryObject<EntityType<SkillProjectile>> SKILL_PROJECTILE =
            ENTITY_TYPES.register("skill_projectile", () ->
                    EntityType.Builder.<SkillProjectile>of(SkillProjectile::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .build("skill_projectile")
            );

    /**
     * Bloom Core. Never moves, so the update interval only gates position packets - its synched
     * remaining-tick counter still propagates promptly.
     */
    public static final RegistryObject<EntityType<BloomCore>> BLOOM_CORE =
            ENTITY_TYPES.register("bloom_core", () ->
                    EntityType.Builder.<BloomCore>of(BloomCore::new, MobCategory.MISC)
                            .sized(0.4f, 0.4f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("bloom_core")
            );

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}
