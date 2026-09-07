package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.SkillProjectile;
import com.ember.duality.element.reaction.entity.BloomCore;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for mod entity types, including the universal {@link SkillProjectile},
 * the stationary {@link BloomCore} spawned by the Bloom reaction, and the
 * {@link WardenDragonEntity} boss.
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

    /**
     * The Warden Dragon. Registered as {@code duality:warden_dragon} and not {@code duality:warden},
     * which is already taken by the vanilla-Warden boss profile.
     *
     * <p>The dimensions are provisional and belong to Phase 7 to settle. They are a torso-sized
     * collision box, not the creature's visual size: the Blender source stands about 37.9 m tall and
     * runs about 75 m long, and a hitbox of that size would swallow an arena. Visual size is a separate
     * number that lives in the model, which does not exist yet.
     *
     * <p>Client tracking is wide because a boss has to remain visible from across its arena, and the
     * update interval is 1 because animation triggers and position have to arrive promptly during a
     * fight rather than three ticks after the impact they belong to.
     */
    public static final RegistryObject<EntityType<WardenDragonEntity>> WARDEN_DRAGON =
            ENTITY_TYPES.register("warden_dragon", () ->
                    EntityType.Builder.<WardenDragonEntity>of(WardenDragonEntity::new, MobCategory.MONSTER)
                            .sized(6.0f, 8.0f)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build("warden_dragon")
            );

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}
